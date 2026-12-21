// قيم وحدود واضحة في سياقها
@file:Suppress("ComplexCondition")

package com.mmlab.supercontroller.core.control

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.provider.Settings
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import com.mmlab.supercontroller.core.domain.control.ControlMethod
import com.mmlab.supercontroller.core.domain.control.SupportedApps
import com.mmlab.supercontroller.core.domain.repo.SettingsRepository
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

/**
 * خدمة Accessibility: تعرف التطبيق الظاهر (اسم الحزمة فقط)، وتنفذ الإيماءات، وتلتقط أزرار
 * لوحات المفاتيح وأذرع الألعاب وأزرار الصوت حين تُفعَّل تلك الطرق والشاشة مضاءة والتطبيق الظاهر مدعوم.
 * هي ليست أداة إتاحة (isAccessibilityTool=false): تطبيق تحكم مع إفصاح واضح.
 */
@AndroidEntryPoint
class ControlAccessibilityService : AccessibilityService() {
    @Inject lateinit var bus: ControlBus

    @Inject lateinit var performer: GesturePerformer

    @Inject lateinit var car: CarConnectionMonitor

    @Inject lateinit var router: PressRouter

    @Inject lateinit var dispatcher: ControlDispatcher

    @Inject lateinit var settings: SettingsRepository

    @Inject lateinit var overlay: OverlayHost

    @Inject @ControlScope
    lateinit var scope: CoroutineScope

    /** نسخة فورية من الطرق المفعّلة (onKeyEvent متزامن ولا ينتظر القرص). */
    @Volatile private var methods: Set<ControlMethod> = emptySet()

    @Volatile private var enabled = false

    private val btReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = car.onAclBroadcast(intent)
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        performer.attach(this)
        bus.onAccessibilityConnected(true)
        overlay.attach(this)
        registerReceiver(btReceiver, CarConnectionMonitor.aclFilter())
        settings.settings.onEach {
            methods = it.enabledMethods
            enabled = it.enabled
        }.launchIn(scope)
        // إن كان جهاز Bluetooth متصلًا أصلًا عند تفعيل الخدمة أو إعادة تشغيل الهاتف
        car.checkCurrentConnection()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        // نقرأ اسم الحزمة فقط من النافذة النشطة، لا أي محتوى
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || event.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED) {
            val pkg = runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull() ?: event.packageName?.toString()
            if (pkg != null) bus.onForegroundChanged(pkg)
        }
    }

    /**
     * مرشّح الأزرار: نستهلك الزر فقط إن كانت طريقته مفعّلة والشاشة مضاءة والتطبيق الظاهر مدعوم
     * (أو في وضع الاختبار). غير ذلك يمر الزر لسلوكه المعتاد (الصوت يغيّر الصوت).
     */
    override fun onKeyEvent(event: KeyEvent): Boolean {
        val method = methodFor(event) ?: return false
        val testing = bus.buttonTestMode.value
        if (!testing && (!enabled || method !in methods || !screenOn() || !SupportedApps.isSupported(bus.foregroundPackage.value))) return false
        val key = event.keyCode.toString()
        when {
            event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 -> router.down(method, key, dispatcher::onInput)
            event.action == KeyEvent.ACTION_UP -> router.up(method, key, dispatcher::onInput)
        }
        return true
    }

    /** أزرار الصوت ← طريقة أزرار الصوت؛ لوحات المفاتيح وأذرع الألعاب الخارجية ← طريقة المفاتيح. */
    private fun methodFor(e: KeyEvent): ControlMethod? = when {
        e.keyCode == KeyEvent.KEYCODE_VOLUME_UP || e.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN -> ControlMethod.VOLUME_BUTTONS
        e.device?.isExternal == true || KeyEvent.isGamepadButton(e.keyCode) -> ControlMethod.BLUETOOTH_KEYS
        else -> null
    }

    private fun screenOn(): Boolean = getSystemService(PowerManager::class.java)?.isInteractive == true

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        runCatching { unregisterReceiver(btReceiver) }
        performer.detach()
        overlay.detach()
        bus.onAccessibilityConnected(false)
        bus.onForegroundChanged(null)
        super.onDestroy()
    }

    companion object {
        /** هل فعّل المستخدم الخدمة في إعدادات النظام؟ (لا يعتمد على أن العملية تعمل الآن) */
        fun isEnabled(context: Context): Boolean {
            val list = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            val me = ComponentName(context, ControlAccessibilityService::class.java).flattenToString()
            return list.split(':').any { it.equals(me, ignoreCase = true) }
        }

        /**
         * رابط عميق إلى صفحة الخدمة نفسها حيث يتاح (Android 11+ يدعم تمييز العنصر)، وإلا قائمة Accessibility.
         * Android لا يسمح بمنح الخدمة من حوار داخل التطبيق.
         */
        fun settingsIntent(context: Context): Intent {
            val component = ComponentName(context, ControlAccessibilityService::class.java).flattenToString()
            val extras = android.os.Bundle().apply { putString(":settings:fragment_args_key", component) }
            return Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                .putExtra(":settings:fragment_args_key", component)
                .putExtra(":settings:show_fragment_args", extras)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}
