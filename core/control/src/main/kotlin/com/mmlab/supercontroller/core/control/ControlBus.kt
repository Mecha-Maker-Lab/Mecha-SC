package com.mmlab.supercontroller.core.control

import com.mmlab.supercontroller.core.domain.control.Assignment
import com.mmlab.supercontroller.core.domain.control.ControlInput
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/** ما وصل في منطقة الاختبار/وضع التعلّم: المُدخل واسمه المقروء والربط الحالي (null = غير مربوط). */
data class ButtonTestEvent(val input: ControlInput, val keyName: String, val assignment: Assignment?)

/** طلب للواجهة من خارجها (الخدمات): تشغيل ميكا، تأكيد رسالة سريعة، تشغيل أتمتة. */
sealed interface ControlRequest {
    data object StartMika : ControlRequest
    data class ConfirmQuickMessage(val message: Assignment.QuickMessage) : ControlRequest
    data class RunAutomation(val automationId: String) : ControlRequest
}

/** مؤشر الأمر على الشاشة (مع الصوت القصير). */
data class CommandFeedback(val commandName: String, val untilBreak: Int?)

/**
 * حالة مشتركة بين الخدمات والواجهة داخل العملية نفسها:
 * التطبيق الظاهر الآن، وحالة خدمة Accessibility، ووضع الاختبار وأحداثه، وطلبات الواجهة.
 */
@Singleton
class ControlBus @Inject constructor() {
    private val foreground = MutableStateFlow<String?>(null)
    val foregroundPackage: StateFlow<String?> = foreground.asStateFlow()

    private val accessibility = MutableStateFlow(false)
    val accessibilityConnected: StateFlow<Boolean> = accessibility.asStateFlow()

    private val testMode = MutableStateFlow(false)
    val buttonTestMode: StateFlow<Boolean> = testMode.asStateFlow()

    private val testEvents = MutableSharedFlow<ButtonTestEvent>(extraBufferCapacity = 16)
    val buttonTestEvents: SharedFlow<ButtonTestEvent> = testEvents.asSharedFlow()

    private val requestsFlow = MutableSharedFlow<ControlRequest>(extraBufferCapacity = 8)
    val requests: SharedFlow<ControlRequest> = requestsFlow.asSharedFlow()

    private val enrolling = MutableStateFlow(false)

    /** تسجيل كلمة التنبيه جارٍ: خدمة الاستماع تترك الميكروفون. */
    val wakeEnrolling: StateFlow<Boolean> = enrolling.asStateFlow()

    private val mika = MutableStateFlow(false)

    /** لوحة ميكا ظاهرة: تستعمل الميكروفون للتعرّف على الكلام. */
    val mikaVisible: StateFlow<Boolean> = mika.asStateFlow()

    private val feedbackFlow = MutableSharedFlow<CommandFeedback>(extraBufferCapacity = 8)
    val feedback: SharedFlow<CommandFeedback> = feedbackFlow.asSharedFlow()

    fun onForegroundChanged(packageName: String?) {
        foreground.value = packageName
    }
    fun onAccessibilityConnected(connected: Boolean) {
        accessibility.value = connected
    }
    fun setButtonTestMode(enabled: Boolean) {
        testMode.value = enabled
    }
    fun emitTest(event: ButtonTestEvent) {
        testEvents.tryEmit(event)
    }
    fun request(r: ControlRequest) {
        requestsFlow.tryEmit(r)
    }
    fun setWakeEnrolling(on: Boolean) {
        enrolling.value = on
    }
    fun setMikaVisible(on: Boolean) {
        mika.value = on
    }
    fun emitFeedback(f: CommandFeedback) {
        feedbackFlow.tryEmit(f)
    }
}
