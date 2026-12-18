package com.mmlab.oztok.feature.settings

/** إجراءات تخرج من التطبيق أو تحتاج :app (روابط، بريد، مشاركة، تراخيص، موافقة الإعلانات). */
interface SettingsActions {
    val versionName: String
    fun manageSubscription()
    fun contact(attachCrashReport: Boolean)
    fun share()
    fun moreApps()
    fun licenses()
    fun privacyPolicy()
    fun adPrivacyChoices()
    val adPrivacyRequired: Boolean
}
