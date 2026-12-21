package com.mmlab.supercontroller.core.data.monetization

import android.content.Context
import android.util.Base64
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.crypto.tink.subtle.Ed25519Verify
import com.mmlab.supercontroller.core.domain.automation.Clock
import com.mmlab.supercontroller.core.domain.monetization.Entitlement
import com.mmlab.supercontroller.core.domain.monetization.EntitlementRepository
import com.mmlab.supercontroller.core.domain.monetization.Lease
import com.mmlab.supercontroller.core.domain.monetization.LeaseLedger
import com.mmlab.supercontroller.core.domain.monetization.Spend
import com.mmlab.supercontroller.core.domain.monetization.SpendResult
import com.mmlab.supercontroller.core.domain.monetization.Tier
import com.mmlab.supercontroller.core.domain.monetization.TokenWallet
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** غلاف موقَّع من الخادم: الحمولة JSON بترميز base64url والتوقيع Ed25519 عليها كما هي. */
@Serializable
data class SignedEnvelope(val payload: String, val sig: String)

/** حمولة الاستحقاق كما يوقّعها الخادم. */
@Serializable
data class EntitlementPayload(
    val kind: String,
    val installId: String,
    val tier: String = "NONE",
    val expiresAt: Long = 0,
    val adFreeUntil: Long = 0,
    val extraSlots: Int = 0,
    val balance: Int = 0,
)

/** حمولة الإيجار كما يوقّعها الخادم. */
@Serializable
data class LeasePayload(
    val kind: String,
    val leaseId: String,
    val installId: String,
    val allowance: Int,
    val issuedAt: Long,
    val expiresAt: Long,
    val unlimited: Boolean = false,
    val dailyCap: Int = 0,
)

@Serializable
private data class SpendDto(val runId: String, val leaseId: String, val at: Long)

/**
 * التحقق من التوقيع بالمفتاح العام المضمَّن (ليس سرًا). مفتاح فارغ أو توقيع خاطئ ⇒ لا شيء يُقبل،
 * فيبقى التطبيق على المستوى المجاني بلا أي امتياز مزوَّر.
 */
class SignatureVerifier(private val publicKey: ByteArray) {
    fun open(envelope: SignedEnvelope, expectedKind: String): String? {
        if (publicKey.size != KEY_SIZE) return null
        return runCatching {
            val payload = Base64.decode(envelope.payload, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
            val sig = Base64.decode(envelope.sig, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
            Ed25519Verify(publicKey).verify(sig, payload)
            String(payload).takeIf { json.parseToJsonElement(it).jsonObject["kind"]?.jsonPrimitive?.content == expectedKind }
        }.getOrNull()
    }

    companion object {
        const val KEY_SIZE = 32
        val json = Json { ignoreUnknownKeys = true }
    }
}

private val Context.entitlementStore by preferencesDataStore("entitlements")

/**
 * ذاكرة الاستحقاق والإيجار على الجهاز: تُخزَّن الأغلفة الموقَّعة نفسها ويُعاد التحقق منها عند كل قراءة،
 * فتعديل الملف يدويًا لا يمنح شيئًا. معرّف التثبيت عشوائي ومستبعد من النسخ الاحتياطي.
 */
@Singleton
class EntitlementStore @Inject constructor(
    @ApplicationContext private val context: Context,
    @Named("entitlementPublicKey") publicKey: ByteArray,
    private val clock: Clock,
) : TokenWallet,
    EntitlementRepository {
    private val verifier = SignatureVerifier(publicKey)
    private val json = SignatureVerifier.json
    private val lock = Mutex()

    private object Keys {
        val installId = stringPreferencesKey("install_id")
        val entitlement = stringPreferencesKey("entitlement")
        val lease = stringPreferencesKey("lease")
        val pending = stringPreferencesKey("pending_spends")
        val freeDay = longPreferencesKey("free_day")
        val freeUsed = intPreferencesKey("free_used")
    }

    /** معرّف التثبيت (يُنشأ مرة واحدة). */
    override suspend fun installId(): String {
        context.entitlementStore.data.first()[Keys.installId]?.let { return it }
        val id = UUID.randomUUID().toString()
        context.entitlementStore.edit { if (it[Keys.installId] == null) it[Keys.installId] = id }
        return context.entitlementStore.data.first()[Keys.installId] ?: id
    }

    /** الاستحقاق الموثوق الحالي (null إن لم يوجد أو فشل التحقق). */
    override val entitlement: Flow<Entitlement?> = context.entitlementStore.data.map { p -> p[Keys.entitlement]?.let(::parseEntitlement) }

    suspend fun current(): Entitlement? = entitlement.first()

    /** يقبل غلافًا جديدًا من الخادم بعد التحقق فقط؛ يُرجع false إن رُفض. */
    suspend fun acceptEntitlement(envelopeJson: String): Boolean {
        parseEntitlement(envelopeJson)?.takeIf { it.installId == installId() } ?: return false
        context.entitlementStore.edit { it[Keys.entitlement] = envelopeJson }
        return true
    }

    suspend fun acceptLease(envelopeJson: String): Boolean {
        parseLease(envelopeJson)?.takeIf { it.installId == installId() } ?: return false
        context.entitlementStore.edit { it[Keys.lease] = envelopeJson }
        return true
    }

    suspend fun lease(): Lease? = context.entitlementStore.data.first()[Keys.lease]?.let(::parseLease)

    override suspend fun leaseRemaining(): Int? {
        val l = lease()?.takeIf { LeaseLedger.usable(it, installId(), clock.nowUtcMs()) }
        if (l != null) return if (l.unlimited) null else LeaseLedger.remaining(l, pending())
        // بلا إيجار من الخادم: المنحة المجانية اليومية المحلية
        val p = context.entitlementStore.data.first()
        val used = if (p[Keys.freeDay] == dayStart(clock.nowUtcMs())) p[Keys.freeUsed] ?: 0 else 0
        return (FREE_DAILY - used).coerceAtLeast(0)
    }

    private fun dayStart(now: Long): Long =
        Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    suspend fun pending(): List<Spend> = readPending(context.entitlementStore.data.first()[Keys.pending])

    /** بعد تسوية ناجحة مع الخادم. */
    suspend fun reconciled(accepted: Set<String>) = lock.withLock {
        context.entitlementStore.edit { p ->
            p[Keys.pending] = writePending(LeaseLedger.afterReconcile(readPending(p[Keys.pending]), accepted))
        }
        Unit
    }

    /** الصرف يُحفظ قبل التنفيذ؛ نفس runId لا يُخصم مرتين. */
    override suspend fun spend(runId: String): SpendResult = lock.withLock {
        val now = clock.nowUtcMs()
        val dayStart = dayStart(now)
        val id = installId()
        var result = SpendResult.Empty
        context.entitlementStore.edit { p ->
            val lease = p[Keys.lease]?.let(::parseLease)
            val pending = readPending(p[Keys.pending])
            if (LeaseLedger.usable(lease, id, now) || pending.any { it.runId == runId }) {
                val (next, r) = LeaseLedger.spend(lease, id, pending, runId, now, dayStart)
                p[Keys.pending] = writePending(next)
                result = r
            } else {
                // المنحة المجانية (20 يوميًا) لا تحتاج الخادم: تُعدّ محليًا وتتجدد كل يوم
                val used = if (p[Keys.freeDay] == dayStart) p[Keys.freeUsed] ?: 0 else 0
                if (used < FREE_DAILY) {
                    p[Keys.freeDay] = dayStart
                    p[Keys.freeUsed] = used + 1
                    result = SpendResult.Spent
                }
            }
        }
        result
    }

    private fun parseEntitlement(envelopeJson: String): Entitlement? = runCatching {
        val text = verifier.open(json.decodeFromString(SignedEnvelope.serializer(), envelopeJson), "entitlement") ?: return null
        val p = json.decodeFromString(EntitlementPayload.serializer(), text)
        Entitlement(p.installId, runCatching { Tier.valueOf(p.tier) }.getOrDefault(Tier.NONE), p.expiresAt, p.adFreeUntil, p.extraSlots, p.balance)
    }.getOrNull()

    private fun parseLease(envelopeJson: String): Lease? = runCatching {
        val text = verifier.open(json.decodeFromString(SignedEnvelope.serializer(), envelopeJson), "lease") ?: return null
        val p = json.decodeFromString(LeasePayload.serializer(), text)
        Lease(p.leaseId, p.installId, p.allowance, p.issuedAt, p.expiresAt, p.unlimited, p.dailyCap)
    }.getOrNull()

    private fun readPending(raw: String?): List<Spend> = raw?.let {
        runCatching { json.decodeFromString(ListSerializer(SpendDto.serializer()), it).map { d -> Spend(d.runId, d.leaseId, d.at) } }.getOrNull()
    }.orEmpty()

    private fun writePending(list: List<Spend>): String =
        json.encodeToString(ListSerializer(SpendDto.serializer()), list.map { SpendDto(it.runId, it.leaseId, it.atUtcMs) })
}

/** المنحة المجانية اليومية بلا اشتراك. */
const val FREE_DAILY = 20
