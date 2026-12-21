package com.mmlab.supercontroller.core.data.automation

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mmlab.supercontroller.core.data.db.AppDatabase
import com.mmlab.supercontroller.core.data.db.AutomationEntity
import com.mmlab.supercontroller.core.data.db.RunEntity
import com.mmlab.supercontroller.core.domain.automation.Action
import com.mmlab.supercontroller.core.domain.automation.Automation
import com.mmlab.supercontroller.core.domain.automation.AutomationCodec
import com.mmlab.supercontroller.core.domain.automation.AutomationRepository
import com.mmlab.supercontroller.core.domain.automation.Clock
import com.mmlab.supercontroller.core.domain.automation.PauseState
import com.mmlab.supercontroller.core.domain.automation.RunHistoryRepository
import com.mmlab.supercontroller.core.domain.automation.RunOutcome
import com.mmlab.supercontroller.core.domain.automation.RunReason
import com.mmlab.supercontroller.core.domain.automation.RunRecord
import com.mmlab.supercontroller.core.domain.repo.CommandStatsRepository
import com.mmlab.supercontroller.core.domain.repo.CredentialRepository
import com.mmlab.supercontroller.core.domain.repo.DailyStats
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer

/**
 * الأتمتة في Room (مصدر الحقيقة). ترويسات Webhook تُفصل عن JSON وتُحفظ مشفّرة في مخزن بيانات الاعتماد،
 * فلا تصل أبدًا إلى قاعدة البيانات أو النسخ الاحتياطي أو المزامنة أو ملف المشاركة.
 */
@Singleton
class RoomAutomationRepository @Inject constructor(
    private val db: AppDatabase,
    private val credentials: CredentialRepository,
    private val clock: Clock,
) : AutomationRepository {
    private val dao get() = db.automations()
    private val headersSerializer = MapSerializer(String.serializer(), String.serializer())

    override val automations: Flow<List<Automation>> = dao.observe().map { list -> list.mapNotNull { AutomationCodec.decode(it.json) } }

    override suspend fun all(): List<Automation> = dao.all().mapNotNull { load(it) }

    override suspend fun get(id: String): Automation? = dao.get(id)?.takeIf { it.deletedAt == null }?.let { load(it) }

    override suspend fun save(automation: Automation) {
        val now = clock.nowUtcMs()
        val existing = dao.get(automation.id)
        // الأسرار أولًا (مشفّرة)، ثم النموذج بلا أسرار
        credentials.removePrefix(secretPrefix(automation.id))
        automation.actions.forEachIndexed { i, step ->
            val act = step.action
            if (act is Action.Webhook && act.headers.isNotEmpty()) {
                credentials.put(secretKey(automation.id, i), AutomationCodec.json.encodeToString(headersSerializer, act.headers))
            }
        }
        val stored = AutomationCodec.stripSecrets(automation).copy(createdAt = existing?.createdAt ?: now, updatedAt = now)
        dao.upsert(AutomationEntity(automation.id, AutomationCodec.encode(stored), now, existing?.createdAt ?: now))
    }

    override suspend fun delete(id: String) = dao.softDelete(id, clock.nowUtcMs())

    override suspend fun restore(id: String) = dao.restore(id, clock.nowUtcMs())

    /** تنظيف المحذوفات الأقدم من 30 يومًا (مع أسرارها). */
    suspend fun purgeDeleted(before: Long) = dao.purgeDeleted(before)

    /** يعيد تركيب الأتمتة مع ترويساتها المشفّرة للتنفيذ على الجهاز. */
    private suspend fun load(e: AutomationEntity): Automation? {
        val a = AutomationCodec.decode(e.json) ?: return null
        return a.copy(
            actions = a.actions.mapIndexed { i, step ->
                val act = step.action
                if (act !is Action.Webhook) return@mapIndexed step
                val headers = credentials.get(secretKey(a.id, i))
                    ?.let { runCatching { AutomationCodec.json.decodeFromString(headersSerializer, it) }.getOrNull() }
                    .orEmpty()
                step.copy(action = act.copy(headers = headers))
            },
        )
    }

    private fun secretPrefix(id: String) = "webhook:$id:"
    private fun secretKey(id: String, index: Int) = "webhook:$id:$index"
}

private val Context.automationState by preferencesDataStore("automation_state")

/** سجل التشغيل في Room، والإيقاف العام في DataStore. */
@Singleton
class RoomRunHistoryRepository @Inject constructor(
    private val db: AppDatabase,
    @ApplicationContext private val context: Context,
) : RunHistoryRepository {
    private object Keys {
        val pauseUntil = longPreferencesKey("pause_until")
        val pauseIndefinite = booleanPreferencesKey("pause_indefinite")
    }

    override fun history(automationId: String?): Flow<List<RunRecord>> = db.runs().observe(automationId).map { l ->
        l.map { RunRecord(it.id, it.automationId, it.at, enumOr(it.outcome, RunOutcome.FAILED), enumOr(it.reason, RunReason.UNKNOWN)) }
    }

    override suspend fun record(record: RunRecord) =
        db.runs().insert(RunEntity(record.id, record.automationId, record.at, record.outcome.name, record.reason.name))

    override suspend fun lastSuccessAt(automationId: String): Long? = db.runs().lastSuccess(automationId)

    override suspend fun purgeOlderThan(utcMs: Long) = db.runs().purge(utcMs)

    override suspend fun pause(): PauseState {
        val p = context.automationState.data.first()
        return PauseState(untilUtcMs = p[Keys.pauseUntil], indefinite = p[Keys.pauseIndefinite] ?: false)
    }

    /** يُراقَب لتحديث المربع السريع والإشعار. */
    val pauseFlow: Flow<PauseState> = context.automationState.data.map { PauseState(it[Keys.pauseUntil], it[Keys.pauseIndefinite] ?: false) }

    override suspend fun setPause(state: PauseState) {
        context.automationState.edit {
            val until = state.untilUtcMs
            if (until == null) it.remove(Keys.pauseUntil) else it[Keys.pauseUntil] = until
            it[Keys.pauseIndefinite] = state.indefinite
        }
    }

    private inline fun <reified E : Enum<E>> enumOr(name: String, fallback: E): E = runCatching { enumValueOf<E>(name) }.getOrDefault(fallback)
}

/** الإحصاءات المحلية بالأيام (المنطقة الزمنية الحالية للجهاز). */
@Singleton
class RoomCommandStatsRepository @Inject constructor(private val db: AppDatabase) : CommandStatsRepository {
    override suspend fun record(method: String, app: String, atUtcMs: Long) =
        db.stats().increment(dayOf(atUtcMs), app, method)

    override fun lastDays(days: Int): Flow<List<DailyStats>> {
        val from = LocalDate.now().minusDays((days - 1).toLong()).toString()
        return db.stats().since(from).map { rows ->
            rows.groupBy { it.day }.map { (day, r) ->
                DailyStats(
                    day = day,
                    total = r.sumOf { it.count },
                    byApp = r.groupBy { it.app }.mapValues { e -> e.value.sumOf { it.count } },
                    byMethod = r.groupBy { it.method }.mapValues { e -> e.value.sumOf { it.count } },
                )
            }
        }
    }

    override suspend fun clear() = db.stats().clear()

    private fun dayOf(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate().toString()
}
