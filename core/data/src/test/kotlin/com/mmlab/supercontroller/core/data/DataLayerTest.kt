package com.mmlab.supercontroller.core.data

import android.app.Application
import android.util.Base64
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.google.crypto.tink.subtle.Ed25519Sign
import com.mmlab.supercontroller.core.data.automation.RoomAutomationRepository
import com.mmlab.supercontroller.core.data.automation.RoomCommandStatsRepository
import com.mmlab.supercontroller.core.data.automation.RoomRunHistoryRepository
import com.mmlab.supercontroller.core.data.control.DataStoreBindingRepository
import com.mmlab.supercontroller.core.data.db.AppDatabase
import com.mmlab.supercontroller.core.data.monetization.DefaultAdsPolicy
import com.mmlab.supercontroller.core.data.monetization.EntitlementStore
import com.mmlab.supercontroller.core.data.monetization.FREE_DAILY
import com.mmlab.supercontroller.core.data.monetization.SignatureVerifier
import com.mmlab.supercontroller.core.data.monetization.SignedEnvelope
import com.mmlab.supercontroller.core.data.settings.DataStoreSettingsRepository
import com.mmlab.supercontroller.core.domain.automation.Action
import com.mmlab.supercontroller.core.domain.automation.ActionStep
import com.mmlab.supercontroller.core.domain.automation.Automation
import com.mmlab.supercontroller.core.domain.automation.Clock
import com.mmlab.supercontroller.core.domain.automation.HttpMethod
import com.mmlab.supercontroller.core.domain.automation.PauseState
import com.mmlab.supercontroller.core.domain.automation.RunOutcome
import com.mmlab.supercontroller.core.domain.automation.RunReason
import com.mmlab.supercontroller.core.domain.automation.RunRecord
import com.mmlab.supercontroller.core.domain.automation.Trigger
import com.mmlab.supercontroller.core.domain.control.Assignment
import com.mmlab.supercontroller.core.domain.control.BindingKey
import com.mmlab.supercontroller.core.domain.control.ControlMethod
import com.mmlab.supercontroller.core.domain.control.DefaultBindings
import com.mmlab.supercontroller.core.domain.control.PressType
import com.mmlab.supercontroller.core.domain.edition.Edition
import com.mmlab.supercontroller.core.domain.monetization.SpendResult
import com.mmlab.supercontroller.core.domain.repo.CredentialRepository
import com.mmlab.supercontroller.core.domain.repo.Settings
import com.mmlab.supercontroller.core.domain.repo.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** مخزن اعتماد وهمي (Keystore غير متاح في Robolectric)؛ التشفير الحقيقي يُختبر على الجهاز. */
private class MemoryCredentials : CredentialRepository {
    val map = mutableMapOf<String, String>()
    override suspend fun put(key: String, secret: String) {
        map[key] = secret
    }
    override suspend fun get(key: String) = map[key]
    override suspend fun remove(key: String) {
        map.remove(key)
    }
    override suspend fun removePrefix(prefix: String) {
        map.keys.removeAll { it.startsWith(prefix) }
    }
    override suspend fun clear() = map.clear()
}

/** طبقة البيانات الحقيقية: Room في الذاكرة وDataStore والتوقيعات. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class DataLayerTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
    private var now = 1_000_000L
    private val clock = Clock { now }

    @After
    fun tearDown() {
        db.close()
        scope.cancel()
    }

    private fun webhookAutomation() = Automation(
        id = "a1",
        name = "Hook",
        trigger = Trigger.TimeOfDay(7, 0),
        actions = listOf(ActionStep(Action.Webhook(HttpMethod.POST, "https://example.com/x", mapOf("Authorization" to "Bearer secret-value")))),
    )

    @Test(timeout = 30_000)
    fun webhookHeadersNeverReachTheDatabase() = runBlocking<Unit> {
        val creds = MemoryCredentials()
        val repo = RoomAutomationRepository(db, creds, clock)
        repo.save(webhookAutomation())

        // السر خارج قاعدة البيانات، ومخزّن في مخزن الاعتماد فقط
        assertThat(db.automations().get("a1")!!.json).doesNotContain("secret-value")
        assertThat(creds.map.values.single()).contains("secret-value")
        // عند التحميل للتنفيذ تعود الترويسات
        val loaded = repo.get("a1")!!.actions.single().action as Action.Webhook
        assertThat(loaded.headers).containsEntry("Authorization", "Bearer secret-value")
        assertThat(repo.all()).hasSize(1)
        assertThat(repo.automations.first().single().createdAt).isEqualTo(now)

        // الحذف ناعم ثم التراجع
        repo.delete("a1")
        assertThat(repo.get("a1")).isNull()
        repo.restore("a1")
        assertThat(repo.get("a1")).isNotNull()

        // حفظ بلا ترويسات يحذف السر القديم
        repo.save(webhookAutomation().copy(actions = listOf(ActionStep(Action.Webhook(HttpMethod.GET, "https://example.com/x")))))
        assertThat(creds.map).isEmpty()
        repo.delete("a1")
        repo.purgeDeleted(now + 1)
        assertThat(db.automations().get("a1")).isNull()
    }

    @Test(timeout = 30_000)
    fun historyAndPause() = runBlocking<Unit> {
        val repo = RoomRunHistoryRepository(db, context)
        repo.record(RunRecord("r1", "a1", 100, RunOutcome.SUCCESS, RunReason.NONE))
        repo.record(RunRecord("r2", "a1", 200, RunOutcome.FAILED, RunReason.NONE))
        repo.record(RunRecord("r3", "a2", 300, RunOutcome.SUCCESS, RunReason.NONE))
        assertThat(repo.lastSuccessAt("a1")).isEqualTo(100)
        assertThat(repo.history("a1").first().map { it.id }).containsExactly("r2", "r1").inOrder()
        assertThat(repo.history(null).first()).hasSize(3)
        repo.purgeOlderThan(250)
        assertThat(repo.history(null).first().map { it.id }).containsExactly("r3")

        repo.setPause(PauseState.forOneHour(now))
        assertThat(repo.pause().isPaused(now + 1)).isTrue()
        assertThat(repo.pauseFlow.first().untilUtcMs).isEqualTo(now + PauseState.ONE_HOUR_MS)
        repo.setPause(PauseState.None)
        assertThat(repo.pause()).isEqualTo(PauseState.None)
    }

    @Test(timeout = 30_000)
    fun statsAggregateByDay() = runBlocking<Unit> {
        val repo = RoomCommandStatsRepository(db)
        val t = System.currentTimeMillis()
        repo.record("VOLUME_BUTTONS", "com.app", t)
        repo.record("VOLUME_BUTTONS", "com.app", t)
        repo.record("VOICE", "com.other", t)
        val today = repo.lastDays(7).first().single()
        assertThat(today.total).isEqualTo(3)
        assertThat(today.byApp).containsExactly("com.app", 2, "com.other", 1)
        assertThat(today.byMethod).containsExactly("VOLUME_BUTTONS", 2, "VOICE", 1)
        repo.clear()
        assertThat(repo.lastDays(7).first()).isEmpty()
    }

    @Test(timeout = 30_000)
    fun bindingOverridesMergeAndReset() = runBlocking<Unit> {
        val repo = DataStoreBindingRepository(context, scope)
        val key = BindingKey(ControlMethod.VOLUME_BUTTONS, "24", PressType.TRIPLE)
        repo.set(key, Assignment.StartMika)
        // النسخة المدمجة في الذاكرة تتحدّث بعد الكتابة بلحظة: ننتظرها
        withTimeout(5_000) { while (repo.bindings()[key] != Assignment.StartMika) delay(10) }
        repo.reset()
        withTimeout(5_000) { while (repo.bindings() != DefaultBindings.all) delay(10) }
        assertThat(repo.overrides.first()).isEmpty()
    }

    private val keys = Ed25519Sign.KeyPair.newKeyPair()

    private fun sign(payload: String, key: ByteArray = keys.privateKey): String {
        val bytes = payload.toByteArray()
        val enc = { b: ByteArray -> Base64.encodeToString(b, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING) }
        return SignatureVerifier.json.encodeToString(SignedEnvelope.serializer(), SignedEnvelope(enc(bytes), enc(Ed25519Sign(key).sign(bytes))))
    }

    @Test
    fun serverEnvelopeVectorVerifies() {
        // المتجه نفسه مُثبت في server/functions/test/unit/envelope.test.ts: يضمن تطابق صيغة الخادم والتطبيق
        val pub = Base64.decode("YYtoIcs5WECnPT+dhBLFOEvwXHkUCRKhfXag9ZEX98U=", Base64.DEFAULT)
        val env = SignedEnvelope(
            payload = "eyJraW5kIjoiZW50aXRsZW1lbnQiLCJpbnN0YWxsSWQiOiJ2ZWN0b3IiLCJ0aWVyIjoiUFJPIiwiZXhwaXJlc0F0IjoxLCJh" +
                "ZEZyZWVVbnRpbCI6MCwiZXh0cmFTbG90cyI6MCwiYmFsYW5jZSI6N30",
            sig = "8qEiAxYCeM04llA1jP_C_syln4d4N8K0oObvbDNBz8ArDq0GeNMvysLJAOQ6TA2lSTbluka8qF7fs2ECmE0ABA",
        )
        assertThat(SignatureVerifier(pub).open(env, "entitlement")).contains("\"balance\":7")
        assertThat(SignatureVerifier(pub).open(env.copy(sig = env.sig.reversed()), "entitlement")).isNull()
    }

    @Test(timeout = 30_000)
    fun entitlementsAcceptOnlyValidSignatures() = runBlocking<Unit> {
        val store = EntitlementStore(context, keys.publicKey, clock)
        val id = store.installId()
        assertThat(store.installId()).isEqualTo(id)

        val good = """{"kind":"entitlement","installId":"$id","tier":"BASIC","expiresAt":${now + 10_000}}"""
        // توقيع بمفتاح آخر، أو حمولة لتثبيت آخر، أو نوع خاطئ ⇒ رفض
        assertThat(store.acceptEntitlement(sign(good, Ed25519Sign.KeyPair.newKeyPair().privateKey))).isFalse()
        assertThat(store.acceptEntitlement(sign(good.replace(id, "other")))).isFalse()
        assertThat(store.acceptEntitlement(sign(good.replace("\"entitlement\"", "\"lease\"")))).isFalse()
        assertThat(store.acceptEntitlement("not json")).isFalse()
        assertThat(store.current()).isNull()

        assertThat(store.acceptEntitlement(sign(good))).isTrue()
        assertThat(store.current()!!.tier.name).isEqualTo("BASIC")

        // مفتاح عام مفقود ⇒ لا يُقبل أي شيء
        assertThat(
            SignatureVerifier(ByteArray(0)).open(SignatureVerifier.json.decodeFromString(SignedEnvelope.serializer(), sign(good)), "entitlement"),
        ).isNull()
    }

    @Test(timeout = 30_000)
    fun leaseSpendIsIdempotentAndReconciles() = runBlocking<Unit> {
        val store = EntitlementStore(context, keys.publicKey, clock)
        val id = store.installId()
        // بلا إيجار: المنحة المجانية اليومية (20) تُصرف محليًا ثم تنفد
        repeat(FREE_DAILY) { assertThat(store.spend("free-$it")).isEqualTo(SpendResult.Spent) }
        assertThat(store.spend("free-extra")).isEqualTo(SpendResult.Empty)
        assertThat(store.leaseRemaining()).isEqualTo(0)

        val lease = """{"kind":"lease","leaseId":"L1","installId":"$id","allowance":2,"issuedAt":$now,"expiresAt":${now + 60_000}}"""
        assertThat(store.acceptLease(sign(lease))).isTrue()
        assertThat(store.lease()!!.allowance).isEqualTo(2)
        assertThat(store.spend("run-1")).isEqualTo(SpendResult.Spent)
        assertThat(store.spend("run-1")).isEqualTo(SpendResult.Spent)
        assertThat(store.spend("run-2")).isEqualTo(SpendResult.Spent)
        assertThat(store.spend("run-3")).isEqualTo(SpendResult.Empty)
        assertThat(store.pending().map { it.runId }).containsExactly("run-1", "run-2")
        store.reconciled(setOf("run-1"))
        assertThat(store.pending().map { it.runId }).containsExactly("run-2")
    }

    @Test(timeout = 30_000)
    fun adsPolicyHonoursOwnerSessionAndSubscription() = runBlocking<Unit> {
        // جلسة ثالثة ثابتة (ملفات DataStore مشتركة بين الاختبارات فلا نعتمد على عدّادها)
        val real = DataStoreSettingsRepository(context, scope)
        val settings = object : SettingsRepository by real {
            override val settings = flowOf(Settings(sessionCount = 3))
        }
        val store = EntitlementStore(context, keys.publicKey, clock)
        val owner = DefaultAdsPolicy(
            context,
            object : Edition {
                override val ownerUnlocked = true
            },
            settings,
            store,
            clock,
        )
        val play = DefaultAdsPolicy(
            context,
            object : Edition {
                override val ownerUnlocked = false
            },
            settings,
            store,
            clock,
        )
        assertThat(owner.adsActive()).isFalse()
        // نتجاوز صلاحية أي استحقاق محفوظ من اختبار سابق بتقديم الساعة
        now += 1_000_000
        assertThat(play.adsActive()).isTrue()
        val id = store.installId()
        store.acceptEntitlement(sign("""{"kind":"entitlement","installId":"$id","tier":"PRO","expiresAt":${now + 10_000}}"""))
        assertThat(play.adsActive()).isFalse()
    }
}
