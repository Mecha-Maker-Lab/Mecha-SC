package com.mmlab.oztok.links

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.core.net.toUri
import com.google.android.gms.oss.licenses.OssLicensesMenuActivity
import com.mmlab.oztok.BuildConfig
import com.mmlab.oztok.R
import com.mmlab.oztok.ads.AdsManager
import com.mmlab.oztok.core.domain.repo.CrashLogRepository
import com.mmlab.oztok.feature.settings.SettingsActions

/** إجراءات الإعدادات التي تخرج من التطبيق: كلها نوايا صريحة أو عامة آمنة، بلا أذونات إضافية. */
class ActivitySettingsActions(private val activity: Activity, private val ads: AdsManager, private val crashLog: CrashLogRepository) : SettingsActions {
    override val versionName: String = BuildConfig.VERSION_NAME
    override val adPrivacyRequired: Boolean get() = ads.privacyOptionsRequired.value

    override fun manageSubscription() = open(
        "https://play.google.com/store/account/subscriptions?package=${activity.packageName}".toUri(),
    )

    override fun contact(attachCrashReport: Boolean) {
        val info = activity.getString(R.string.contact_body_info, BuildConfig.VERSION_NAME, Build.VERSION.RELEASE, "${Build.MANUFACTURER} ${Build.MODEL}")
        val report = if (attachCrashReport) crashLog.report()?.let { "\n\n$it" }.orEmpty() else ""
        val intent = Intent(Intent.ACTION_SENDTO, "mailto:".toUri())
            .putExtra(Intent.EXTRA_EMAIL, arrayOf(BuildConfig.CONTACT_EMAIL))
            .putExtra(Intent.EXTRA_SUBJECT, activity.getString(R.string.contact_subject))
            .putExtra(Intent.EXTRA_TEXT, info + report)
        if (start(intent) && attachCrashReport) crashLog.markRead()
    }

    override fun share() {
        val text = activity.getString(R.string.share_text) + "\nhttps://play.google.com/store/apps/details?id=${activity.packageName}"
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        start(Intent.createChooser(send, activity.getString(R.string.share_title)))
    }

    override fun moreApps() = open(BuildConfig.MORE_APPS_URL.toUri())

    override fun licenses() {
        start(Intent(activity, OssLicensesMenuActivity::class.java))
    }

    override fun privacyPolicy() = open(BuildConfig.PRIVACY_URL.toUri())

    override fun adPrivacyChoices() = ads.showPrivacyOptions(activity)

    private fun open(uri: Uri) {
        start(Intent(Intent.ACTION_VIEW, uri))
    }

    private fun start(intent: Intent): Boolean = try {
        activity.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(activity, R.string.no_app_to_open, Toast.LENGTH_LONG).show()
        false
    }
}
