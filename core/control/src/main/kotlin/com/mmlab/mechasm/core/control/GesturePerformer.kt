// قيم وحدود واضحة في سياقها
@file:Suppress("MagicNumber")

package com.mmlab.mechasm.core.control

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import com.mmlab.mechasm.core.domain.control.ForegroundApp
import com.mmlab.mechasm.core.domain.control.Gesture
import com.mmlab.mechasm.core.domain.control.GestureSpec
import java.lang.ref.WeakReference
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

/**
 * يربط الخدمات بخدمة Accessibility (يسجلها النظام عند تفعيلها). كل الإيماءات وإجراءات النظام تمر من هنا.
 * بلا الخدمة لا يعمل التحكم، ويبقى التطبيق يعمل ويشرح كيف تُفعَّل.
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
            is Gesture.Click -> click(s, gesture.viewId)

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

    /**
     * يضغط زرًا بمعرّفه البرمجي. في صفحة المنشورات يتكرر الزر لكل منشور، فنأخذ الأقرب إلى منتصف الشاشة.
     * لا نقرأ نصًا ولا محتوى: المعرّف وموضع الزر فقط.
     */
    private fun click(s: AccessibilityService, viewId: String): Boolean {
        val middle = screenSize(s).second / 2
        val nodes = runCatching { s.rootInActiveWindow?.findAccessibilityNodeInfosByViewId(viewId) }.getOrNull().orEmpty()
        val box = Rect()
        val target = nodes.filter { it.isVisibleToUser }.minByOrNull {
            it.getBoundsInScreen(box)
            abs(box.centerY() - middle)
        }
        return generateSequence(target) { it.parent }.take(MAX_PARENTS).firstOrNull { it.isClickable }
            ?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
    }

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

    /** يفتح شاشة داخل Mecha SM من سياق خدمة Accessibility (مسموح للخدمات التي يربطها النظام). */
    fun startActivity(intent: Intent): Boolean {
        val s = service?.get() ?: return false
        return runCatching { s.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    }

    private companion object {
        const val TAP_MS = 40L
        const val MAX_PARENTS = 4
    }
}
