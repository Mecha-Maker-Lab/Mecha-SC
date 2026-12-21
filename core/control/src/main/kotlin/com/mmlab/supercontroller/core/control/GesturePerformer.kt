// قيم وحدود واضحة في سياقها
@file:Suppress("MagicNumber")

package com.mmlab.supercontroller.core.control

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowManager
import com.mmlab.supercontroller.core.domain.control.ForegroundApp
import com.mmlab.supercontroller.core.domain.control.Gesture
import com.mmlab.supercontroller.core.domain.control.GestureSpec
import com.mmlab.supercontroller.core.domain.control.GlobalAction
import java.lang.ref.WeakReference
import javax.inject.Inject
import javax.inject.Singleton

/**
 * يربط الخدمات بخدمة Accessibility (يسجلها النظام عند تفعيلها). كل الإيماءات وإجراءات النظام تمر من هنا.
 * بلا الخدمة: التحكم في التطبيقات وحده يتوقف، وبقية التطبيق (المنزل، الأتمتة، ميكا، التلفاز) يعمل.
 */
@Singleton
class GesturePerformer @Inject constructor() : ForegroundApp {
    private var service: WeakReference<AccessibilityService>? = null

    fun attach(s: AccessibilityService) {
        service = WeakReference(s)
    }
    fun detach() {
        service = null
    }

    val isAvailable: Boolean get() = service?.get() != null

    /** تحقق مباشر قبل كل إجراء: اسم حزمة النافذة النشطة فقط، لا أي محتوى. */
    override fun packageName(): String? {
        val s = service?.get() ?: return null
        return runCatching { s.rootInActiveWindow?.packageName?.toString() }.getOrNull()
    }

    /** تنفيذ الإيماءة فورًا. يُرجع false إن لم تكن الخدمة متاحة أو رفض النظام الإيماءة. */
    fun perform(gesture: Gesture): Boolean {
        val s = service?.get() ?: return false
        return when (gesture) {
            is Gesture.Global -> global(s, gesture.action)

            is Gesture.Swipe -> {
                val (w, h) = screenSize(s)
                val path = Path().apply {
                    moveTo(gesture.fromX * w, gesture.fromY * h)
                    lineTo(gesture.toX * w, gesture.toY * h)
                }
                dispatch(s, GestureDescription.StrokeDescription(path, 0L, gesture.durationMs))
            }

            is Gesture.Tap -> {
                val (w, h) = screenSize(s)
                // النقر المتعدد: ضربات متتالية في وصف واحد بفاصل قصير (أقل من مهلة النقر المزدوج)
                val builder = GestureDescription.Builder()
                repeat(gesture.count.coerceIn(1, 3)) { i ->
                    val path = Path().apply { moveTo(gesture.x * w, gesture.y * h) }
                    builder.addStroke(GestureDescription.StrokeDescription(path, i * (TAP_MS + GestureSpec.MULTI_TAP_GAP_MS), TAP_MS))
                }
                s.dispatchGesture(builder.build(), null, null)
            }
        }
    }

    /** إجراء نظام: رجوع، الرئيسية، التطبيقات الأخيرة. */
    fun global(action: GlobalAction): Boolean = service?.get()?.let { global(it, action) } ?: false

    private fun global(s: AccessibilityService, action: GlobalAction): Boolean = s.performGlobalAction(
        when (action) {
            GlobalAction.BACK -> AccessibilityService.GLOBAL_ACTION_BACK
            GlobalAction.HOME -> AccessibilityService.GLOBAL_ACTION_HOME
            GlobalAction.RECENTS -> AccessibilityService.GLOBAL_ACTION_RECENTS
        },
    )

    private fun dispatch(s: AccessibilityService, stroke: GestureDescription.StrokeDescription): Boolean =
        s.dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)

    /** حجم الشاشة الكامل (Android 11+ من WindowMetrics، وAndroid 10 من مقاييس العرض الحقيقية). */
    private fun screenSize(s: AccessibilityService): Pair<Int, Int> {
        val wm = s.getSystemService(WindowManager::class.java)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val b = wm.currentWindowMetrics.bounds
            b.width() to b.height()
        } else {
            val m = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(m)
            m.widthPixels to m.heightPixels
        }
    }

    /** يفتح شاشة داخل Super Controller من سياق خدمة Accessibility (مسموح للخدمات التي يربطها النظام). */
    fun startActivity(intent: Intent): Boolean {
        val s = service?.get() ?: return false
        return runCatching { s.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    }

    private companion object {
        const val TAP_MS = 40L
    }
}
