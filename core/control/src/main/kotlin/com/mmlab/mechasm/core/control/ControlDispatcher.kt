package com.mmlab.mechasm.core.control

import android.os.SystemClock
import android.util.Log
import com.mmlab.mechasm.core.domain.control.BindingKey
import com.mmlab.mechasm.core.domain.control.BindingSource
import com.mmlab.mechasm.core.domain.control.Command
import com.mmlab.mechasm.core.domain.control.ControlEngine
import com.mmlab.mechasm.core.domain.control.ControlInput
import com.mmlab.mechasm.core.domain.control.Decision
import com.mmlab.mechasm.core.domain.control.GestureSpec
import com.mmlab.mechasm.core.domain.edition.Edition
import com.mmlab.mechasm.core.domain.repo.BalanceRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

/**
 * نقطة الدخول الوحيدة لكل طرق التحكم: المُدخل ← المحرك ← إيماءة أو استراحة إعلانية.
 * يعمل على الخيط الرئيسي فورًا (UNDISPATCHED) لتبدأ الإيماءة في نفس دورة الحدث.
 */
@Singleton
class ControlDispatcher @Inject constructor(
    private val engine: ControlEngine,
    private val performer: GesturePerformer,
    private val bindings: BindingSource,
    private val balance: BalanceRepository,
    private val edition: Edition,
    private val bus: ControlBus,
    private val links: AppLinks,
    @ControlScope private val scope: CoroutineScope,
) {
    /** ضغطة زر مكتملة. */
    fun onInput(input: ControlInput) = run(
        trying = { TryEvent(input, bindings.bindings()[BindingKey(input.method, input.key, input.press)]) },
        decide = { engine.onInput(input, performer) },
    )

    /** أمر مباشر من الصوت أو التمرير التلقائي. */
    fun onCommand(command: Command) = run(trying = { TryEvent(null, command) }, decide = { engine.onCommand(command, performer) })

    private fun run(trying: suspend () -> TryEvent, decide: suspend () -> Decision) {
        val at = SystemClock.uptimeMillis()
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            // وضع التجربة: نعرض ما وصل فقط، بلا تنفيذ ولا خصم
            if (bus.trying.value != null) bus.emitTry(trying()) else handle(decide(), at)
        }
    }

    private suspend fun handle(d: Decision, at: Long) {
        when (d) {
            is Decision.Perform -> if (performer.perform(d.gesture)) {
                Log.i(LATENCY_TAG, "cmd=${d.command} latencyMs=${SystemClock.uptimeMillis() - at} target=${GestureSpec.LATENCY_TARGET_MS}")
                bus.emitDone(d.command)
            } else if (!edition.ownerUnlocked) {
                // لم تُنفَّذ (الزر غير ظاهر مثلًا): لا نأخذ من رصيد المستخدم
                balance.refund()
            }

            // انتهى الرصيد: تأتي شاشة الاستراحة في تطبيقنا إلى المقدمة، ثم تعود للتطبيق المتحكَّم به
            Decision.AdBreak -> performer.startActivity(links.adBreakIntent())

            Decision.Ignore -> Unit
        }
    }

    private companion object {
        const val LATENCY_TAG = "ControlLatency"
    }
}
