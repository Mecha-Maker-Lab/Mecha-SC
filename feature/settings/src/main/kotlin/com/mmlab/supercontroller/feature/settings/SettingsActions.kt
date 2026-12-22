package com.mmlab.supercontroller.feature.settings

/** إجراءات تخرج من التطبيق أو تحتاج :app (روابط، بريد، مشاركة، تراخيص، موافقة الإعلانات، التقييم). */
interface SettingsActions {
    val versionName: String
    fun contact(attachDeviceInfo: Boolean, attachCrashReport: Boolean)
    fun share()
    fun rate()
    fun moreApps()
    fun licenses()
    fun privacyPolicy()
    fun adPrivacyChoices()
    val adPrivacyRequired: Boolean
    fun notificationSettings()
    fun batteryOptimizationSettings()

    /** هل يمكن رسم فقاعة ميكا الآن؟ (خدمة Accessibility مفعّلة أو إذن الرسم فوق التطبيقات ممنوح) */
    fun bubbleReady(): Boolean = true

    /** صفحة إذن الرسم فوق التطبيقات لهذا التطبيق. */
    fun overlaySettings() = Unit

    /** صفحة المساعد الرقمي الافتراضي في النظام (يختار المستخدم ميكا بنفسه). */
    fun assistantSettings() = Unit

    /** أصوات الهاتف للغة التطبيق (الرجالية أولًا). فارغة ⇒ لا صوت مثبتًا. */
    suspend fun mikaVoices(): List<String> = emptyList()

    /** يسمع المستخدم جملة قصيرة بصوت ميكا الحالي. */
    suspend fun tryVoice() = Unit

    /** إعدادات تحويل النص إلى كلام في الهاتف (تنزيل الأصوات). */
    fun voiceSettings() = Unit

    /** ربط حساب Google (اختيار الحساب وموافقة Drive، وربط الرصيد في نسخة المتجر). */
    suspend fun connectGoogle(): ConnectOutcome
}

/** نتيجة ربط الحساب كما تعرضها الإعدادات. */
enum class ConnectOutcome { CONNECTED, LINKED, CANCELLED, FAILED }
