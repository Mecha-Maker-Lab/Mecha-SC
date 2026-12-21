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
}
