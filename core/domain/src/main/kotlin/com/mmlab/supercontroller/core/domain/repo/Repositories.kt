package com.mmlab.supercontroller.core.domain.repo

import com.mmlab.supercontroller.core.domain.ads.CommandResult
import com.mmlab.supercontroller.core.domain.control.ControlMethod
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** المظهر: داكن كحلي افتراضيًا. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** نمط الداكن: ليل كحلي (افتراضي) أو أسود خالص. */
enum class DarkStyle { NAVY_NIGHT, PURE_BLACK }

/** هدف المستخدم من سؤال البداية الوحيد: «وش تبي تتحكم فيه؟». */
enum class ControlGoal { CAR, HOME, APPS }

/** الأوضاع السريعة في شاشة التحكم (كل وضع حزمة إعدادات وأتمتة يعدّلها المستخدم). */
enum class QuickMode { CAR, HOME, SLEEP, READING }

/** متى تستمع كلمة التنبيه «ميكا»: مطفأة افتراضيًا. */
enum class WakeWordMode { OFF, ALWAYS, CHARGING, CAR }

/** إعدادات المستخدم المحفوظة على الجهاز. */
data class Settings(
    val enabled: Boolean = true,
    val carDeviceAddress: String? = null,
    val carDeviceName: String? = null,
    val reversed: Boolean = false,
    val safetyAccepted: Boolean = false,
    val onboardingDone: Boolean = false,
    val welcomeShown: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val darkStyle: DarkStyle = DarkStyle.NAVY_NIGHT,
    /** تباين عالٍ (نص ≥ 7:1). */
    val highContrast: Boolean = false,
    /** عدد مرات فتح التطبيق: لا إعلانات في الجلسة الأولى الكاملة. */
    val sessionCount: Int = 0,
    /** طرق التحكم التي فعّلها المستخدم (كل طريقة لها شاشة إعداد). */
    val enabledMethods: Set<ControlMethod> = setOf(ControlMethod.BLUETOOTH_MEDIA),
    /** اهتزاز خفيف عند الضغط (مفتاح في الإعدادات). */
    val haptics: Boolean = true,
    /** صوت قصير عند تنفيذ أمر (مفتاح في الإعدادات). */
    val commandSound: Boolean = true,
    /** تقارير الأعطال والتحليلات (يمكن إيقافها من الإعدادات). */
    val diagnostics: Boolean = true,
    val goal: ControlGoal? = null,
    val quickMode: QuickMode? = null,
    /** التطبيق المفضّل الذي يُفتح عند بدء التحكم (اختياري). */
    val preferredApp: String? = null,
    /** التلميحات التي ظهرت مرة (لا تظهر مجددًا). */
    val seenTips: Set<String> = emptySet(),
    /** تشغيل الأتمتة عبر Shizuku (متقدم، اختياري). */
    val shizuku: Boolean = false,
    /** التمرير التلقائي: بعد انتهاء الفيديو (إن أمكن) أو بمؤقت، والفاصل بالثواني. */
    val autoScrollAfterEnd: Boolean = true,
    val autoScrollSeconds: Int = 15,
    /** فقاعة ميكا العائمة فوق التطبيقات. */
    val mikaBubble: Boolean = false,
    /** قطر الفقاعة بوحدة dp (يغيّره المستخدم). */
    val bubbleSize: Int = BUBBLE_DEFAULT,
    val wakeWord: WakeWordMode = WakeWordMode.OFF,
    /** صوت النقرة الميكانيكية للأزرار: مطفأ افتراضيًا. */
    val uiSounds: Boolean = false,
    /** وضع المحترف: يُظهر الخيارات المتقدمة. الافتراضي وضع المبتدئ. */
    val proMode: Boolean = false,
    /** ترتيب بطاقات التحكم كما رتّبها المستخدم، والمثبّت منها في الأعلى (مفاتيح ثابتة). */
    val cardOrder: List<String> = emptyList(),
    val pinnedCards: Set<String> = emptySet(),
    /** الاسم الذي يناديه به ميكا (اختياري، على الهاتف فقط). */
    val userName: String = "",
    /** صوت ميكا من أصوات الهاتف (null ⇒ أفضل صوت رجالي متاح). */
    val mikaVoice: String? = null,
    /** آخر عمليات البحث، الأحدث أولًا (على الهاتف فقط). */
    val recentSearches: List<String> = emptyList(),
) {
    companion object {
        const val BUBBLE_MIN = 56
        const val BUBBLE_DEFAULT = 76
        const val BUBBLE_MAX = 112
        const val RECENT_MAX = 8
    }
}

/** تغييرات الإعدادات الإضافية في دالة واحدة بدل دالة لكل مفتاح. */
sealed interface SettingsChange {
    data class HighContrast(val on: Boolean) : SettingsChange
    data class Diagnostics(val on: Boolean) : SettingsChange
    data class Goal(val goal: ControlGoal) : SettingsChange
    data class Mode(val mode: QuickMode?) : SettingsChange
    data class PreferredApp(val pkg: String?) : SettingsChange
    data class TipSeen(val tip: String) : SettingsChange
    data class Shizuku(val on: Boolean) : SettingsChange
    data class AutoScroll(val afterEnd: Boolean, val seconds: Int) : SettingsChange
    data class MikaBubble(val on: Boolean) : SettingsChange
    data class WakeWord(val mode: WakeWordMode) : SettingsChange
    data class BubbleSize(val dp: Int) : SettingsChange
    data class UiSounds(val on: Boolean) : SettingsChange
    data class ProMode(val on: Boolean) : SettingsChange
    data class CardOrder(val keys: List<String>) : SettingsChange
    data class PinCard(val key: String, val pinned: Boolean) : SettingsChange
    data class UserName(val name: String) : SettingsChange
    data class MikaVoice(val voice: String?) : SettingsChange

    /** يضيف بحثًا إلى السجل؛ null يمسح السجل كله. */
    data class RecentSearch(val query: String?) : SettingsChange
}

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
    suspend fun setMethodEnabled(method: ControlMethod, enabled: Boolean)
    suspend fun setHaptics(enabled: Boolean)
    suspend fun setCommandSound(enabled: Boolean)
    suspend fun apply(change: SettingsChange)

    /** مسح بيانات هذا الهاتف (الإعدادات والاختيارات). */
    suspend fun clear()
}

/**
 * عدّاد الاستراحات الإعلانية: في الذاكرة للاستجابة الفورية، ومحفوظ على الجهاز كي لا يُصفَّر بإغلاق التطبيق.
 */
interface AdBreakRepository {
    /** الأوامر المتبقية قبل الإعلان القادم (0 ⇒ الإعلان مستحق الآن). */
    val untilBreak: StateFlow<Int>

    /** تسجيل تمريرة (فورًا في الذاكرة، ثم حفظ في الخلفية). */
    suspend fun onCommand(): CommandResult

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

/** إحصاء يوم واحد: عدد الأوامر لكل تطبيق ولكل طريقة. */
data class DailyStats(val day: String, val total: Int, val byApp: Map<String, Int>, val byMethod: Map<String, Int>)

/** إحصاءات محلية تبقى على الهاتف فقط (لا تُرسل ولا تُزامَن). */
interface CommandStatsRepository {
    suspend fun record(method: String, app: String, atUtcMs: Long)
    fun lastDays(days: Int): Flow<List<DailyStats>>
    suspend fun clear()
}

/** بيانات اعتماد مشفّرة على الجهاز، لا تُنسخ احتياطيًا ولا تُزامَن ولا تُشارك. */
interface CredentialRepository {
    suspend fun put(key: String, secret: String)
    suspend fun get(key: String): String?
    suspend fun remove(key: String)
    suspend fun removePrefix(prefix: String)
    suspend fun clear()
}
