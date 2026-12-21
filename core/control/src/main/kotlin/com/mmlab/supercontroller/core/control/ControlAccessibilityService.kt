package com.mmlab.supercontroller.core.control

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * خدمة Accessibility: تعرف التطبيق الظاهر، وتنفذ الإيماءات، وتراقب اتصال سيارة المستخدم عبر Bluetooth
 * (هي تعمل دائمًا ما دام المستخدم فعّلها، لذلك لا نحتاج مستقبل بث مُصدَّرًا في البيان).
 */
@AndroidEntryPoint
class TikTokAccessibilityService : AccessibilityService() {
    @Inject lateinit var bus: ControlBus

    @Inject lateinit var performer: GesturePerformer

    @Inject lateinit var car: CarConnectionMonitor

    private val btReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = car.onAclBroadcast(intent)
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        performer.attach(this)
        bus.onAccessibilityConnected(true)
        registerReceiver(btReceiver, CarConnectionMonitor.aclFilter())
        // إن كانت السيارة متصلة أصلًا عند تفعيل الخدمة أو إعادة تشغيل الهاتف
        car.checkCurrentConnection()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        // نقرأ اسم الحزمة فقط من النافذة النشطة، لا أي محتوى
        val pkg = runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull() ?: event.packageName?.toString()
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || event.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED) {
            if (pkg != null) bus.onForegroundChanged(pkg)
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        runCatching { unregisterReceiver(btReceiver) }
        performer.detach()
        bus.onAccessibilityConnected(false)
        bus.onForegroundChanged(null)
        super.onDestroy()
    }

    companion object {
        /** هل فعّل المستخدم الخدمة في إعدادات النظام؟ (لا يعتمد على أن العملية تعمل الآن) */
        fun isEnabled(context: Context): Boolean {
            val enabled = android.provider.Settings.Secure.getString(
                context.contentResolver,
                android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ).orEmpty()
            val me = android.content.ComponentName(context, TikTokAccessibilityService::class.java).flattenToString()
            return enabled.split(':').any { it.equals(me, ignoreCase = true) }
        }

        fun settingsIntent(): Intent = Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)
    }
}
