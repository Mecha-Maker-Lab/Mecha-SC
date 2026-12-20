package com.mmlab.supercontroller.core.domain.repo

import com.mmlab.supercontroller.core.domain.ads.ScrollResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** المظهر: يتبع النظام افتراضيًا. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** نمط الداكن: أسود خالص (افتراضي) أو أسود ناعم. */
enum class DarkStyle { PURE_BLACK, SOFT_BLACK }

/** إعدادات المستخدم المحفوظة على الجهاز. */
data class Settings(
    val enabled: Boolean = true,
    val carDeviceAddress: String? = null,
    val carDeviceName: String? = null,
    val reversed: Boolean = false,
    val safetyAccepted: Boolean = false,
    val onboardingDone: Boolean = false,
    val welcomeShown: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val darkStyle: DarkStyle = DarkStyle.PURE_BLACK,
    /** عدد مرات فتح التطبيق: لا إعلانات في الجلسة الأولى الكاملة. */
    val sessionCount: Int = 0,
)

interface SettingsRepository {
    val settings: Flow<Settings>
    suspend fun current(): Settings
    suspend fun setEnabled(value: Boolean)
    suspend fun setCarDevice(address: String, name: String)
    suspend fun setReversed(value: Boolean)
    suspend fun setSafetyAccepted()
    suspend fun setOnboardingDone()
    suspend fun setWelcomeShown()
    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setDarkStyle(style: DarkStyle)
    suspend fun incrementSession()

    /** مسح بيانات هذا الهاتف (الإعدادات والاختيارات). */
    suspend fun clear()
}

/**
 * عدّاد الاستراحات الإعلانية: في الذاكرة للاستجابة الفورية، ومحفوظ على الجهاز كي لا يُصفَّر بإغلاق التطبيق.
 */
interface AdBreakRepository {
    /** التمريرات المتبقية قبل الإعلان القادم (0 ⇒ الإعلان مستحق الآن). */
    val untilBreak: StateFlow<Int>

    /** تسجيل تمريرة (فورًا في الذاكرة، ثم حفظ في الخلفية). */
    suspend fun onScroll(): ScrollResult

    /** انتهت الاستراحة الإعلانية (عُرض الإعلان أو تعذّر): يبدأ العد للفترة التالية. */
    suspend fun complete()
}

/** حالة الإعلان الإجباري في شاشة الاستراحة. */
enum class InterstitialState { LOADING, READY, SHOWING, DONE, UNAVAILABLE }

/**
 * الإعلان الإجباري (بيني) لشاشة الاستراحة: يُحمَّل عند فتح الشاشة، ويُعرض بعد نقرة المستخدم على "متابعة"
 * داخل تطبيقنا، فلا يظهر فوق TikTok مباشرة.
 */
interface InterstitialAds {
    val state: StateFlow<InterstitialState>
    fun load()
    fun show()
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
