package com.mmlab.mechasm.feature.settings

/** إجراءات تخرج من التطبيق أو تحتاج :app (روابط، بريد، مشاركة، تراخيص، موافقة الإعلانات، التقييم). */
interface SettingsActions {
    val versionName: String
    val adPrivacyRequired: Boolean
    fun contact(attachDeviceInfo: Boolean, attachCrashReport: Boolean)
    fun share()
    fun rate()
    fun moreApps()
    fun licenses()
    fun privacyPolicy()
    fun adPrivacyChoices()
    fun batteryOptimizationSettings()
}
