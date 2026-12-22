package com.mmlab.mechasm.core.domain.repo

import com.mmlab.mechasm.core.domain.ads.SpendResult
import com.mmlab.mechasm.core.domain.control.ControlMethod
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** المظهر: داكن كحلي افتراضيًا. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** نمط الداكن: ليل كحلي (افتراضي) أو أسود خالص. */
enum class DarkStyle { NAVY_NIGHT, PURE_BLACK }

/** إعدادات المستخدم المحفوظة على الجهاز. */
data class Settings(
    /** المفتاح الرئيسي في الشاشة الرئيسية. */
    val enabled: Boolean = true,
    val onboardingDone: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val darkStyle: DarkStyle = DarkStyle.NAVY_NIGHT,
    /** تباين عالٍ (نص ≥ 7:1). */
    val highContrast: Boolean = false,
    /** عدد مرات فتح التطبيق: لطلب التقييم بعد الاستخدام فعلًا. */
    val sessionCount: Int = 0,
    val enabledMethods: Set<ControlMethod> = setOf(ControlMethod.VOLUME_BUTTONS),
    /** اهتزاز خفيف عند الضغط. */
    val haptics: Boolean = true,
    /** صوت النقرة الميكانيكية للأزرار: مطفأ افتراضيًا. */
    val uiSounds: Boolean = false,
    /** تقارير الأعطال وأسماء الشاشات عبر Firebase. */
    val diagnostics: Boolean = true,
    /** فاصل التمرير التلقائي بالثواني. */
    val autoScrollSeconds: Int = AUTO_SCROLL_DEFAULT,
) {
    companion object {
        const val AUTO_SCROLL_DEFAULT = 15
        const val AUTO_SCROLL_MIN = 3
        const val AUTO_SCROLL_MAX = 120
    }
}

/** تغيير واحد في الإعدادات: دالة واحدة بدل دالة لكل مفتاح. */
sealed interface SettingsChange {
    data class Enabled(val on: Boolean) : SettingsChange
    data object OnboardingDone : SettingsChange
    data class Theme(val mode: ThemeMode) : SettingsChange
    data class Dark(val style: DarkStyle) : SettingsChange
    data class HighContrast(val on: Boolean) : SettingsChange
    data class Haptics(val on: Boolean) : SettingsChange
    data class Diagnostics(val on: Boolean) : SettingsChange
    data class UiSounds(val on: Boolean) : SettingsChange
    data class Method(val method: ControlMethod, val on: Boolean) : SettingsChange
    data class AutoScroll(val seconds: Int) : SettingsChange

    /** فُتح التطبيق مرة أخرى. */
    data object NewSession : SettingsChange
}

interface SettingsRepository {
    val settings: Flow<Settings>
    suspend fun current(): Settings
    suspend fun apply(change: SettingsChange)

    /** مسح بيانات هذا الهاتف (الإعدادات والاختيارات). */
    suspend fun clear()
}

/** رصيد الأوامر: في الذاكرة للاستجابة الفورية، ومحفوظ على الجهاز كي لا يضيع بإغلاق التطبيق. */
interface BalanceRepository {
    val balance: StateFlow<Int>

    /** يخصم أمرًا واحدًا فورًا في الذاكرة ثم يحفظ في الخلفية. */
    suspend fun spend(): SpendResult

    /** يعيد أمرًا خُصم ولم ينفَّذ. */
    suspend fun refund()

    /** انتهت الاستراحة الإعلانية (عُرض الإعلان أو تعذّر). */
    suspend fun refill()

    /** أكمل المستخدم إعلان المكافأة الذي طلبه. */
    suspend fun reward()
}

/** حالة إعلان شاشة الاستراحة. */
enum class InterstitialState { LOADING, READY, SHOWING, DONE, UNAVAILABLE }

/**
 * إعلان شاشة الاستراحة: يُحمَّل عند فتح الشاشة، ويُعرض بعد نقرة المستخدم
 * داخل تطبيقنا، فلا يظهر فوق أي تطبيق آخر.
 */
interface InterstitialAds {
    val state: StateFlow<InterstitialState>
    fun load()
    fun show()
}

/** نتيجة إعلان المكافأة الاختياري. */
enum class RewardOutcome { EARNED, SKIPPED, UNAVAILABLE }

/** إعلان يشاهده المستخدم باختياره ليزيد رصيده. */
fun interface RewardedAds {
    suspend fun show(): RewardOutcome
}

/** سجل الأعطال المحلي: بيانات تقنية فقط (لا نصوص المستخدم)، آخر 5 أعطال. */
interface CrashLogRepository {
    fun record(error: Throwable, lastScreens: List<String>)

    /** نص تقني جاهز للإرفاق برسالة "تواصل معنا"، أو null إن لم توجد أعطال. */
    fun report(): String?
    fun hasUnreadCrash(): Boolean
    fun markRead()
    fun clear()
}
