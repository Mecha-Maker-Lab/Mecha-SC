package com.mmlab.supercontroller.core.control

import android.content.Context
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * سياق خدمة Accessibility وهي متصلة: به تُرسم النوافذ العائمة بنوع TYPE_ACCESSIBILITY_OVERLAY
 * بلا إذن الرسم فوق التطبيقات. يُفرَّغ عند توقف الخدمة كي لا يُحتفظ بها.
 */
@Singleton
class OverlayHost @Inject constructor() {
    private val service = MutableStateFlow<Context?>(null)
    val accessibilityContext: StateFlow<Context?> = service.asStateFlow()

    fun attach(context: Context) {
        service.value = context
    }

    fun detach() {
        service.value = null
    }
}
