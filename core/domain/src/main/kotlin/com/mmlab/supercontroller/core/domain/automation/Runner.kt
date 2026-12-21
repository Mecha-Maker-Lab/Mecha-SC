package com.mmlab.supercontroller.core.domain.automation

import com.mmlab.supercontroller.core.domain.monetization.SpendResult
import com.mmlab.supercontroller.core.domain.monetization.TokenWallet
import kotlinx.coroutines.flow.Flow

/** مخزن الأتمتات (Room هو مصدر الحقيقة). */
interface AutomationRepository {
    val automations: Flow<List<Automation>>
    suspend fun all(): List<Automation>
    suspend fun get(id: String): Automation?
    suspend fun save(automation: Automation)

    /** حذف ناعم (للتراجع خلال 5 ثوانٍ وللمزامنة). */
    suspend fun delete(id: String)
    suspend fun restore(id: String)
}

/** سجل التشغيل والإيقاف العام. */
interface RunHistoryRepository {
    fun history(automationId: String?): Flow<List<RunRecord>>
    suspend fun record(record: RunRecord)
    suspend fun lastSuccessAt(automationId: String): Long?
    suspend fun purgeOlderThan(utcMs: Long)
    suspend fun pause(): PauseState
    suspend fun setPause(state: PauseState)
}

/** نتيجة إجراء واحد. */
sealed interface ActionResult {
    data object Done : ActionResult
    data class Failed(val reason: RunReason) : ActionResult
}

/** منفّذ الإجراءات (طبقة Android). */
fun interface ActionExecutor {
    suspend fun execute(action: Action): ActionResult
}

/** انتظار قابل للحقن (اختبارات بلا وقت حقيقي). */
fun interface Delayer {
    suspend fun delaySeconds(seconds: Int)
}

/** ساعة UTC قابلة للحقن. */
fun interface Clock {
    fun nowUtcMs(): Long
}

/** مولّد معرّفات UUID قابل للحقن. */
fun interface IdGenerator {
    fun newId(): String
}

/** ما حدث في تشغيل واحد، لإشعار المستخدم. */
data class RunReport(val automation: Automation, val record: RunRecord, val tokensEmpty: Boolean = false)

/**
 * حالة الاستخدام: حدث ← تقييم كل الأتمتات ← خصم رمز ← تنفيذ الإجراءات بالترتيب ← سجل.
 * فشل أي إجراء يوقف ما بعده ويُسجَّل بسببه (والفشل يُشعَر به دائمًا).
 */
class AutomationRunner(
    private val repo: AutomationRepository,
    private val history: RunHistoryRepository,
    private val wallet: TokenWallet,
    private val executor: ActionExecutor,
    private val delayer: Delayer,
    private val clock: Clock,
    private val ids: IdGenerator,
) {
    suspend fun onEvent(event: TriggerEvent, context: PhoneContext): List<RunReport> {
        val pause = history.pause()
        return repo.all().mapNotNull { a ->
            when (val v = AutomationRules.evaluate(a, event, context, pause, history.lastSuccessAt(a.id))) {
                Verdict.NoMatch -> null
                is Verdict.Skip -> report(a, RunOutcome.SKIPPED, v.reason)
                Verdict.Run -> run(a)
            }
        }
    }

    /** «شغّل الآن»: يتجاوز المُشغِّل والشروط والتبريد، لكنه يحترم الرصيد. */
    suspend fun runNow(id: String): RunReport? = repo.get(id)?.let { run(it) }

    private suspend fun run(a: Automation): RunReport {
        val runId = ids.newId()
        when (wallet.spend(runId)) {
            SpendResult.Empty -> return report(a, RunOutcome.SKIPPED, RunReason.NO_TOKENS, runId).copy(tokensEmpty = true)
            SpendResult.Spent, SpendResult.Unlimited -> Unit
        }
        for (step in a.actions) {
            if (step.delaySeconds > 0) delayer.delaySeconds(step.delaySeconds)
            val r = executor.execute(step.action)
            if (r is ActionResult.Failed) return report(a, RunOutcome.FAILED, r.reason, runId)
        }
        return report(a, RunOutcome.SUCCESS, RunReason.NONE, runId)
    }

    private suspend fun report(a: Automation, outcome: RunOutcome, reason: RunReason, runId: String = ids.newId()): RunReport {
        val rec = RunRecord(runId, a.id, clock.nowUtcMs(), outcome, reason)
        history.record(rec)
        return RunReport(a, rec)
    }
}

/** تشغيل أتمتة الآن من الواجهة أو ميكا أو زر تحكم (التنفيذ في طبقة التشغيل). */
fun interface AutomationLauncher {
    suspend fun runNow(id: String): RunReport?
}

/** أسطح النظام للأتمتة: الويدجت ومربع الإعدادات السريعة والاختصار المثبّت على الشاشة الرئيسية. */
interface AutomationSurfaces {
    /** تحديث الويدجت والمربع بعد تغيّر الأتمتات أو الإيقاف المؤقت. */
    fun refresh()

    /** هل يدعم المشغّل تثبيت اختصار؟ */
    fun canPin(): Boolean

    /** يطلب من المشغّل تثبيت اختصار يشغّل الأتمتة بلمسة. */
    fun pin(id: String, name: String): Boolean
}
