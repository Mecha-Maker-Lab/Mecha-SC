package com.mmlab.mechasm.core.control

import com.mmlab.mechasm.core.domain.control.Command
import com.mmlab.mechasm.core.domain.control.ControlInput
import com.mmlab.mechasm.core.domain.control.ControlMethod
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/** ما وصل أثناء التجربة: الزر (null إن جاء الأمر بالصوت) والأمر المربوط به (null = بلا عمل). */
data class TryEvent(val input: ControlInput?, val command: Command?)

/**
 * حالة مشتركة بين الخدمات والواجهة داخل العملية نفسها:
 * التطبيق الظاهر الآن، وحالة خدمة Accessibility، ووضع التجربة وأحداثه، والأوامر المنفَّذة.
 */
@Singleton
class ControlBus @Inject constructor() {
    private val foreground = MutableStateFlow<String?>(null)
    val foregroundPackage: StateFlow<String?> = foreground.asStateFlow()

    private val accessibility = MutableStateFlow(false)
    val accessibilityConnected: StateFlow<Boolean> = accessibility.asStateFlow()

    private val tryFlow = MutableStateFlow<ControlMethod?>(null)

    /** الطريقة التي تُجرَّب الآن داخل تطبيقنا: ضغطاتها تصل إلى الشاشة بدل التطبيقات، بلا خصم من الرصيد. null = لا تجربة. */
    val trying: StateFlow<ControlMethod?> = tryFlow.asStateFlow()

    private val tries = MutableSharedFlow<TryEvent>(extraBufferCapacity = 16)
    val tryEvents: SharedFlow<TryEvent> = tries.asSharedFlow()

    private val recordingFlow = MutableStateFlow(false)

    /** تسجيل كلمة جارٍ: الاستماع للأوامر يترك الميكروفون. */
    val recording: StateFlow<Boolean> = recordingFlow.asStateFlow()

    private val doneFlow = MutableSharedFlow<Command>(extraBufferCapacity = 8)

    /** أوامر نُفّذت فعلًا. */
    val done: SharedFlow<Command> = doneFlow.asSharedFlow()

    fun onForegroundChanged(packageName: String?) {
        foreground.value = packageName
    }

    fun onAccessibilityConnected(connected: Boolean) {
        accessibility.value = connected
    }

    fun setTrying(method: ControlMethod?) {
        tryFlow.value = method
    }

    fun emitTry(event: TryEvent) {
        tries.tryEmit(event)
    }

    fun setRecording(on: Boolean) {
        recordingFlow.value = on
    }

    fun emitDone(command: Command) {
        doneFlow.tryEmit(command)
    }
}
