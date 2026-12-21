package com.mmlab.supercontroller.mika

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import com.mmlab.supercontroller.R
import com.mmlab.supercontroller.core.control.ControlBus
import com.mmlab.supercontroller.core.control.ControlRequest
import com.mmlab.supercontroller.core.control.OverlayHost
import com.mmlab.supercontroller.core.data.AppScope
import com.mmlab.supercontroller.core.domain.repo.SettingsRepository
import com.mmlab.supercontroller.designsystem.R as DsR
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach

/**
 * فقاعة ميكا العائمة: صورة صغيرة تُسحب بالإصبع وتفتح لوحة ميكا بلمسة.
 * تُرسم بنافذة Accessibility إن كانت الخدمة متصلة، وإلا بإذن الرسم فوق التطبيقات إن منحه المستخدم،
 * وإلا لا تظهر. لا تقرأ شيئًا من الشاشة.
 */
@Singleton
class MikaBubble @Inject constructor(
    @ApplicationContext private val app: Context,
    private val settings: SettingsRepository,
    private val overlay: OverlayHost,
    private val bus: ControlBus,
    @AppScope private val scope: CoroutineScope,
) {
    private var shown: Pair<WindowManager, View>? = null
    private var lastX = 0
    private var lastY = SIZE_DP * 3

    fun start() {
        // نعيد الرسم عند تغيّر المفتاح أو اتصال الخدمة أو انقطاعها، على الخيط الرئيسي
        combine(settings.settings.map { it.mikaBubble }.distinctUntilChanged(), overlay.accessibilityContext) { on, a11y -> on to a11y }
            .onEach { (on, a11y) -> render(on, a11y) }
            .launchIn(CoroutineScope(scope.coroutineContext + Dispatchers.Main))
    }

    private fun render(on: Boolean, a11y: Context?) {
        hide()
        if (!on) return
        val (context, type) = when {
            a11y != null -> a11y to WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
            Settings.canDrawOverlays(app) -> app to WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else -> return
        }
        val wm = context.getSystemService(WindowManager::class.java) ?: return
        val size = (SIZE_DP * context.resources.displayMetrics.density).toInt()
        val params = WindowManager.LayoutParams(
            size,
            size,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = lastX
            y = lastY
        }
        val view = ImageView(context).apply {
            setImageResource(DsR.drawable.mika_face)
            contentDescription = context.getString(R.string.mika_listen)
            clipToOutline = true
            setBackgroundResource(DsR.drawable.mika_bubble_bg)
        }
        view.setOnTouchListener(DragListener(wm, params) { bus.request(ControlRequest.StartMika) })
        runCatching { wm.addView(view, params) }.onSuccess { shown = wm to view }
    }

    private fun hide() {
        shown?.let { (wm, view) -> runCatching { wm.removeView(view) } }
        shown = null
    }

    /** سحب الفقاعة؛ لمسة بلا حركة تُعدّ نقرة. */
    private inner class DragListener(private val wm: WindowManager, private val params: WindowManager.LayoutParams, private val onTap: () -> Unit) :
        View.OnTouchListener {
        private var downX = 0f
        private var downY = 0f
        private var startX = 0
        private var startY = 0
        private var moved = false

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouch(v: View, e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX
                    downY = e.rawY
                    startX = params.x
                    startY = params.y
                    moved = false
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX
                    val dy = e.rawY - downY
                    if (abs(dx) > SLOP || abs(dy) > SLOP) moved = true
                    if (moved) {
                        params.x = startX + dx.toInt()
                        params.y = startY + dy.toInt()
                        lastX = params.x
                        lastY = params.y
                        runCatching { wm.updateViewLayout(v, params) }
                    }
                }

                MotionEvent.ACTION_UP -> if (!moved) {
                    v.performClick()
                    onTap()
                }
            }
            return true
        }
    }

    private companion object {
        const val SIZE_DP = 56
        const val SLOP = 12f
    }
}
