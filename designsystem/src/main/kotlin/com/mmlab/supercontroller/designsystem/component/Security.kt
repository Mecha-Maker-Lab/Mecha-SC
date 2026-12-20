package com.mmlab.supercontroller.designsystem.component

import android.view.MotionEvent
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInteropFilter

/**
 * حماية من النقر الخادع (tapjacking): نتجاهل اللمسات التي تمر عبر نافذة أخرى تغطي التطبيق،
 * على أزرار الشراء ومسح البيانات.
 */
@OptIn(ExperimentalComposeUiApi::class)
fun Modifier.filterTouchesWhenObscured(): Modifier = pointerInteropFilter { event ->
    val obscured = event.flags and (MotionEvent.FLAG_WINDOW_IS_OBSCURED or MotionEvent.FLAG_WINDOW_IS_PARTIALLY_OBSCURED) != 0
    obscured
}
