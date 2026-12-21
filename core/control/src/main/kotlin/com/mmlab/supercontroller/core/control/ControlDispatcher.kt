package com.mmlab.supercontroller.core.control

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import com.mmlab.supercontroller.core.domain.control.Assignment
import com.mmlab.supercontroller.core.domain.control.BindingKey
import com.mmlab.supercontroller.core.domain.control.BindingSource
import com.mmlab.supercontroller.core.domain.control.Command
import com.mmlab.supercontroller.core.domain.control.ControlEngine
import com.mmlab.supercontroller.core.domain.control.ControlInput
import com.mmlab.supercontroller.core.domain.control.Decision
import com.mmlab.supercontroller.core.domain.control.GestureSpec
import com.mmlab.supercontroller.core.domain.repo.CommandStatsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

/**
 * نقطة الدخول الوحيدة لكل طرق التحكم: المُدخل ← المحرك ← إيماءة أو استراحة إعلانية أو إجراء مربوط.
 * يعمل على الخيط الرئيسي فورًا (UNDISPATCHED) لتبدأ الإيماءة في نفس دورة الحدث.
 */
@Singleton
class ControlDispatcher @Inject constructor(
    @ApplicationContext private val context: Context,
    private val engine: ControlEngine,
    private val performer: GesturePerformer,
    private val bindings: BindingSource,
    private val bus: ControlBus,
    private val links: AppLinks,
    private val stats: CommandStatsRepository,
    @ControlScope private val scope: CoroutineScope,
) {
    /** مُدخل من زر أو حركة. [eventTime] لقياس زمن الاستجابة. */
    fun onInput(input: ControlInput, eventTime: Long = SystemClock.uptimeMillis()) {
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            // وضع الاختبار/التعلّم: نعرض المُدخل وربطه فقط، بلا تنفيذ ولا عدّ
            if (bus.buttonTestMode.value) {
                bus.emitTest(ButtonTestEvent(input, readable(input), bindings.bindings()[BindingKey(input.method, input.key, input.press)]))
                return@launch
            }
            handle(engine.onInput(input, performer), input, eventTime)
        }
    }

    /** أمر مباشر من ميكا أو التمرير التلقائي (يُحتسب نحو الاستراحة كذلك). */
    fun onCommand(command: Command, method: com.mmlab.supercontroller.core.domain.control.ControlMethod) {
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            handle(engine.onCommand(command, performer), ControlInput(method, command.name), SystemClock.uptimeMillis())
        }
    }

    private suspend fun handle(d: Decision, input: ControlInput, eventTime: Long) {
        when (d) {
            is Decision.Perform -> {
                if (performer.perform(d.gesture)) {
                    Log.i(LATENCY_TAG, "cmd=${d.command} latencyMs=${SystemClock.uptimeMillis() - eventTime} target=${GestureSpec.LATENCY_TARGET_MS}")
                    bus.emitFeedback(CommandFeedback(d.command.name, d.untilBreak))
                    stats.record(input.method.name, performer.packageName().orEmpty(), System.currentTimeMillis())
                }
            }
            // حان الإعلان: تأتي شاشة الاستراحة في تطبيقنا إلى المقدمة، ثم تعود للتطبيق المتحكَّم به
            Decision.AdBreak -> performer.startActivity(links.adBreakIntent()) || startFromApp(links.adBreakIntent())
            is Decision.Assigned -> assigned(d.assignment)
            Decision.Ignore -> Unit
        }
    }

    private fun assigned(a: Assignment) {
        when (a) {
            is Assignment.OpenApp -> context.packageManager.getLaunchIntentForPackage(a.packageName)?.let { startFromApp(it) }
            Assignment.StartMika -> bus.request(ControlRequest.StartMika)
            is Assignment.System -> performer.global(a.action)
            // الرسالة تترك الهاتف: ميكا يسأل «أكيد؟» قبل الإرسال
            is Assignment.QuickMessage -> bus.request(ControlRequest.ConfirmQuickMessage(a))
            is Assignment.RunAutomation -> bus.request(ControlRequest.RunAutomation(a.automationId))
            is Assignment.Control -> Unit
        }
    }

    private fun startFromApp(intent: Intent): Boolean =
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess

    /** اسم مقروء للمُدخل في منطقة الاختبار. */
    private fun readable(input: ControlInput): String =
        input.key.toIntOrNull()?.let { KeyEvent.keyCodeToString(it).removePrefix("KEYCODE_") } ?: input.key

    companion object {
        const val LATENCY_TAG = "ControlLatency"
    }
}
