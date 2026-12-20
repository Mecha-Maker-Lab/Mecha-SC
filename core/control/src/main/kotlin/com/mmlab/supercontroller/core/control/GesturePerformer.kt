package com.mmlab.supercontroller.core.control

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import com.mmlab.supercontroller.core.domain.control.ControlAction
import com.mmlab.supercontroller.core.domain.control.ForegroundCheck
import com.mmlab.supercontroller.core.domain.control.GestureSpec
import com.mmlab.supercontroller.core.domain.control.SupportedApps
import java.lang.ref.WeakReference
import javax.inject.Inject
import javax.inject.Singleton

/**
 * يربط خدمة الجلسة بخدمة Accessibility (يسجلها النظام عند تفعيلها). كل الإيماءات تمر من هنا.
 */
@Singleton
class GesturePerformer @Inject constructor() : ForegroundCheck {
    private var service: WeakReference<AccessibilityService>? = null

    fun attach(s: AccessibilityService) {
        service = WeakReference(s)
    }
    fun detach() {
        service = null
    }

    val isAvailable: Boolean get() = service?.get() != null

    /** تحقق مباشر قبل كل إجراء: هل النافذة النشطة الآن تابعة لتطبيق TikTok مدعوم؟ */
    override fun isTikTokInForeground(): Boolean {
        val s = service?.get() ?: return false
        val root = runCatching { s.rootInActiveWindow }.getOrNull() ?: return false
        return SupportedApps.isSupported(root.packageName)
    }

    /** تنفيذ الإيماءة فورًا. يُرجع false إن لم تكن الخدمة متاحة أو رفض النظام الإيماءة. */
    fun perform(action: ControlAction): Boolean {
        val s = service?.get() ?: return false
        val (width, height) = screenSize(s)
        val stroke = GestureSpec.strokeFor(action, width, height)
        val path = Path().apply {
            moveTo(stroke.fromX, stroke.fromY)
            lineTo(stroke.toX, stroke.toY)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, stroke.durationMs))
            .build()
        return s.dispatchGesture(gesture, null, null)
    }

    /** حجم الشاشة الكامل (Android 11+ من WindowMetrics، وAndroid 10 من مقاييس العرض الحقيقية). */
    private fun screenSize(s: AccessibilityService): Pair<Int, Int> {
        val wm = s.getSystemService(android.view.WindowManager::class.java)
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            val b = wm.currentWindowMetrics.bounds
            b.width() to b.height()
        } else {
            val m = android.util.DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(m)
            m.widthPixels to m.heightPixels
        }
    }

    /** يفتح شاشة داخل Super Controller من سياق خدمة Accessibility (مسموح للخدمات التي يربطها النظام). */
    fun startActivity(intent: android.content.Intent): Boolean {
        val s = service?.get() ?: return false
        return runCatching { s.startActivity(intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    }
}
