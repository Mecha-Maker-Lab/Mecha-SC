package com.mmlab.supercontroller.core.control

import com.mmlab.supercontroller.core.domain.control.ControlAction
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/** ما وصل في وضع "اختبار الأزرار": الزر ورمزه والإجراء المقابل (null = زر غير مستخدم). */
data class ButtonTestEvent(val keyCode: Int, val keyName: String, val action: ControlAction?)

/**
 * حالة مشتركة بين الخدمتين والواجهة داخل العملية نفسها:
 * التطبيق الظاهر الآن، وهل خدمة Accessibility مفعّلة، ووضع اختبار الأزرار وأحداثه.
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
}
