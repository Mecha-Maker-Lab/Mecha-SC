package com.mmlab.supercontroller.mika

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import com.mmlab.supercontroller.MainActivity
import com.mmlab.supercontroller.R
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach

/**
 * فقاعة ميكا العائمة: وجهه فقط كهولوغرام. لمسة تُظهر ثلاثة أزرار (تكلّم، الإعدادات، إلغاء)، والسحب إلى أسفل الشاشة يخفيها.
 * تلتصق بالحافة وتشفّ بعد ثوانٍ. تُرسم بنافذة Accessibility إن كانت الخدمة متصلة، وإلا بإذن الرسم فوق التطبيقات
 * إن منحه المستخدم، وإلا لا تظهر. لا تقرأ شيئًا من الشاشة.
 */
@Singleton
class MikaBubble @Inject constructor(
    @ApplicationContext private val app: Context,
    private val settings: SettingsRepository,
    private val overlay: OverlayHost,
    private val inbox: MikaInbox,
    @AppScope private val scope: CoroutineScope,
) {
    private class Shown(val wm: WindowManager, val face: View, val params: WindowManager.LayoutParams, val type: Int)

    private var shown: Shown? = null
    private var menu: View? = null
    private var lastX = 0
    private var lastY = START_Y

    /** أخفاها المستخدم بالإلغاء أو السحب للأسفل: تعود حين يفتح التطبيق. */
    private val dismissed = MutableStateFlow(false)

    fun start() {
        // نعيد الرسم عند تغيّر المفتاح أو الحجم أو اتصال الخدمة أو انقطاعها، على الخيط الرئيسي
        val wanted = settings.settings.map { if (it.mikaBubble) it.bubbleSize else 0 }.distinctUntilChanged()
        combine(wanted, overlay.accessibilityContext, dismissed) { size, a11y, gone -> (if (gone) 0 else size) to a11y }
            .onEach { (size, a11y) -> render(size, a11y) }
            .launchIn(CoroutineScope(scope.coroutineContext + Dispatchers.Main))
    }

    /** فُتح التطبيق: تعود الفقاعة إن كان المستخدم قد أخفاها. */
    fun appOpened() {
        dismissed.value = false
    }

    private fun render(sizeDp: Int, a11y: Context?) {
        hide()
        if (sizeDp == 0) return
        val (context, type) = when {
            a11y != null -> a11y to WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
            Settings.canDrawOverlays(app) -> app to WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else -> return
        }
        val wm = context.getSystemService(WindowManager::class.java) ?: return
        val size = context.dp(sizeDp)
        val params = overlayParams(size, size, type).apply {
            x = lastX
            y = lastY
        }
        val view = HoloFaceView(context).apply { contentDescription = context.getString(R.string.mika_bubble_open) }
        view.setOnTouchListener(DragListener(view, params, wm))
        view.setOnClickListener { toggleMenu() }
        hideInFullscreenVideo(view)
        runCatching { wm.addView(view, params) }.onSuccess {
            shown = Shown(wm, view, params, type)
            fadeLater(view)
        }
    }

    private fun overlayParams(w: Int, h: Int, type: Int) = WindowManager.LayoutParams(
        w,
        h,
        type,
        FLOATING,
        PixelFormat.TRANSLUCENT,
    ).apply { gravity = Gravity.TOP or Gravity.LEFT }

    /** فيديو بملء الشاشة أفقيًا (شريط الحالة مخفي): نختفي. لا نعتمد على الخبر إلا إن رأينا الشريط ظاهرًا مرة. */
    private fun hideInFullscreenVideo(view: View) {
        var sawBar = false
        view.setOnApplyWindowInsetsListener { v, insets ->
            val bar = insets.isBarVisible()
            sawBar = sawBar || bar
            val landscape = v.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            v.alpha = if (sawBar && !bar && landscape) 0f else FADED
            insets
        }
    }

    private fun WindowInsets.isBarVisible(): Boolean =
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) isVisible(WindowInsets.Type.statusBars()) else true

    /** تبقى واضحة لحظات بعد كل لمسة ثم تشفّ كي لا تزاحم ما خلفها. */
    private fun fadeLater(view: View) {
        view.animate().cancel()
        view.alpha = 1f
        view.animate().alpha(FADED).setStartDelay(FADE_AFTER_MS).setDuration(FADE_MS).start()
    }

    private fun hide() {
        closeMenu()
        shown?.let { s -> runCatching { s.wm.removeView(s.face) } }
        shown = null
    }

    private fun toggleMenu() {
        if (menu != null) return closeMenu()
        val s = shown ?: return
        val context = s.face.context
        val key = context.dp(KEY_DP)
        val gap = context.dp(GAP_DP)
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(key(context, DsR.drawable.ic_mic, R.string.mika_listen, key, gap) { talk() })
            addView(key(context, DsR.drawable.ic_settings, R.string.mika_settings, key, gap) { openSettings() })
            addView(key(context, DsR.drawable.ic_close, R.string.mika_hide, key, gap) { dismissed.value = true })
            setOnTouchListener { _, e -> if (e.actionMasked == MotionEvent.ACTION_OUTSIDE) closeMenu().let { true } else false }
        }
        val width = (key + gap) * KEYS + gap
        val screen = context.resources.displayMetrics
        val params = overlayParams(width, key + gap * 2, s.type).apply {
            x = (s.params.x + s.params.width / 2 - width / 2).coerceIn(0, (screen.widthPixels - width).coerceAtLeast(0))
            val above = s.params.y - height
            y = if (above > 0) above else s.params.y + s.params.height
        }
        runCatching { s.wm.addView(row, params) }.onSuccess {
            menu = row
            row.alpha = 0f
            row.animate().alpha(1f).setDuration(MENU_MS).start()
        }
        s.face.animate().cancel()
        s.face.alpha = 1f
    }

    private fun key(context: Context, icon: Int, label: Int, size: Int, gap: Int, onClick: () -> Unit) = ImageView(context).apply {
        setImageResource(icon)
        setColorFilter(ICON)
        setBackgroundResource(DsR.drawable.mika_key_bg)
        val pad = size / GLYPH_PAD
        setPadding(pad, pad, pad, pad)
        contentDescription = context.getString(label)
        layoutParams = LinearLayout.LayoutParams(size, size).apply { setMargins(gap, gap, 0, gap) }
        setOnClickListener {
            closeMenu()
            onClick()
        }
    }

    private fun closeMenu() {
        val m = menu ?: return
        menu = null
        shown?.let { s ->
            runCatching { s.wm.removeView(m) }
            fadeLater(s.face)
        }
    }

    private fun talk() {
        inbox.put(MikaEntry(autoListen = true, voiceOnly = true))
        MikaActivity.open(shown?.face?.context ?: app)
    }

    private fun openSettings() {
        runCatching { (shown?.face?.context ?: app).startActivity(MainActivity.intent(app, MainActivity.DESTINATION_MIKA_SETTINGS)) }
    }

    /** سحب الفقاعة؛ لمسة بلا حركة تُعدّ نقرة. عند الإفلات تلتصق بأقرب حافة، أو تختفي إن أُفلتت أسفل الشاشة. */
    private inner class DragListener(private val view: View, private val params: WindowManager.LayoutParams, private val wm: WindowManager) :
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
                    fadeLater(v)
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX
                    val dy = e.rawY - downY
                    if (!moved && (abs(dx) > SLOP || abs(dy) > SLOP)) {
                        moved = true
                        closeMenu()
                    }
                    if (moved) move(startX + dx.toInt(), startY + dy.toInt())
                }

                MotionEvent.ACTION_UP -> if (moved) drop() else v.performClick()
            }
            return true
        }

        private fun move(x: Int, y: Int) {
            params.x = x
            params.y = y
            runCatching { wm.updateViewLayout(view, params) }
        }

        private fun drop() {
            val screen = view.resources.displayMetrics
            if (params.y > screen.heightPixels - params.height) {
                dismissed.value = true
                return
            }
            val edge = if (params.x + params.width / 2 < screen.widthPixels / 2) 0 else screen.widthPixels - params.width
            lastX = edge
            lastY = params.y.coerceAtLeast(0)
            ValueAnimator.ofInt(params.x, edge).apply {
                duration = MENU_MS
                addUpdateListener { move(it.animatedValue as Int, lastY) }
                start()
            }
            fadeLater(view)
        }
    }

    private fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private companion object {
        const val ICON = 0xFFDDF4FF.toInt()
        const val START_Y = 420
        const val FLOATING = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        const val KEYS = 3
        const val GLYPH_PAD = 4
        const val SLOP = 12f
        const val FADED = 0.55f
        const val FADE_AFTER_MS = 3_000L
        const val FADE_MS = 500L
        const val MENU_MS = 160L
        const val KEY_DP = 52
        const val GAP_DP = 6
    }
}
