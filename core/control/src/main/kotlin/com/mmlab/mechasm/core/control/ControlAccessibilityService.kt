// شروط الزر كلها في مكان واحد
@file:Suppress("ComplexCondition")

package com.mmlab.mechasm.core.control

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.provider.Settings
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import com.mmlab.mechasm.core.domain.control.BindingRepository
import com.mmlab.mechasm.core.domain.control.Bindings
import com.mmlab.mechasm.core.domain.control.ControlMethod
import com.mmlab.mechasm.core.domain.control.DefaultBindings
import com.mmlab.mechasm.core.domain.control.SupportedApps
import com.mmlab.mechasm.core.domain.repo.SettingsRepository
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

/**
 * خدمة Accessibility: تعرف التطبيق الظاهر (اسم الحزمة فقط)، وتنفذ الإيماءات، وتلتقط أزرار الصوت
 * وأزرار الريموت حين تُفعَّل طريقتها والشاشة مضاءة والتطبيق الظاهر مدعوم.
 * هي ليست أداة إتاحة (isAccessibilityTool=false): تطبيق تحكم مع إفصاح واضح.
 */
@AndroidEntryPoint
class ControlAccessibilityService : AccessibilityService() {
    @Inject lateinit var bus: ControlBus

    @Inject lateinit var performer: GesturePerformer

    @Inject lateinit var router: PressRouter

    @Inject lateinit var dispatcher: ControlDispatcher

    @Inject lateinit var settings: SettingsRepository

    @Inject lateinit var bindings: BindingRepository

    @Inject @ControlScope
    lateinit var scope: CoroutineScope

    /** نسخة فورية: onKeyEvent متزامن ولا ينتظر القرص. */
    @Volatile private var methods: Set<ControlMethod> = emptySet()

    @Volatile private var bound: Set<Pair<ControlMethod, String>> = emptySet()
    private val jobs = mutableListOf<Job>()

    override fun onServiceConnected() {
        super.onServiceConnected()
        performer.attach(this)
        bus.onAccessibilityConnected(true)
        jobs += settings.settings.onEach { methods = if (it.enabled) it.enabledMethods else emptySet() }.launchIn(scope)
        jobs += bindings.overrides.onEach { o -> bound = Bindings.merge(DefaultBindings.all, o).keys.map { it.method to it.key }.toSet() }.launchIn(scope)
        // من فتح TikTok بنفسه (دون زر «تشغيل») تعمل معه السماعة والتمرير التلقائي أيضًا
        jobs += combine(settings.settings, bus.foregroundPackage) { s, pkg ->
            s.enabled && SupportedApps.isSupported(pkg) && s.enabledMethods.any { it in ControlSessionService.METHODS }
        }.distinctUntilChanged().onEach { if (it) ControlSessionService.start(this) }.launchIn(scope)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        // نقرأ اسم الحزمة فقط من النافذة النشطة، لا أي محتوى
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || event.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED) {
            val pkg = runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull() ?: event.packageName?.toString()
            if (pkg != null) bus.onForegroundChanged(pkg)
        }
    }

    /**
     * مرشّح الأزرار: نستهلك الزر فقط إن كانت طريقته مفعّلة وله عمل والشاشة مضاءة والتطبيق الظاهر مدعوم
     * (أو في وضع التجربة). غير ذلك يمر الزر لسلوكه المعتاد (الصوت يغيّر الصوت، ولوحة المفاتيح تكتب).
     */
    override fun onKeyEvent(event: KeyEvent): Boolean {
        val method = controlMethodOf(event) ?: return false
        val key = event.keyCode.toString()
        val controlling = method in methods && (method to key) in bound && screenOn() && SupportedApps.isSupported(bus.foregroundPackage.value)
        if (method != bus.trying.value && !controlling) return false
        router.onKey(method, event, dispatcher::onInput)
        return true
    }

    private fun screenOn(): Boolean = getSystemService(PowerManager::class.java)?.isInteractive == true

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        jobs.forEach { it.cancel() }
        performer.detach()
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
