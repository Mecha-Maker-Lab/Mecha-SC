package com.mmlab.supercontroller.links

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.net.toUri
import com.google.android.gms.oss.licenses.OssLicensesMenuActivity
import com.mmlab.supercontroller.BuildConfig
import com.mmlab.supercontroller.R
import com.mmlab.supercontroller.ads.AdsManager
import com.mmlab.supercontroller.core.automation.Speaker
import com.mmlab.supercontroller.core.control.ControlAccessibilityService
import com.mmlab.supercontroller.core.domain.repo.CrashLogRepository
import com.mmlab.supercontroller.core.sync.ConnectResult
import com.mmlab.supercontroller.core.sync.GoogleAuth
import com.mmlab.supercontroller.feature.settings.ConnectOutcome
import com.mmlab.supercontroller.feature.settings.SettingsActions

/** إجراءات الإعدادات التي تخرج من التطبيق: كلها نوايا صريحة أو عامة آمنة، بلا أذونات إضافية. */
class ActivitySettingsActions(
    private val activity: AppCompatActivity,
    private val ads: AdsManager,
    private val crashLog: CrashLogRepository,
    private val google: GoogleAuth,
    private val speaker: Speaker,
) : SettingsActions {
    override val versionName: String = BuildConfig.VERSION_NAME
    override val adPrivacyRequired: Boolean get() = ads.privacyOptionsRequired.value

    override fun contact(attachDeviceInfo: Boolean, attachCrashReport: Boolean) {
        // معلومات الجهاز اختيارية: يختارها المستخدم قبل الإرسال
        val info = if (attachDeviceInfo) {
            activity.getString(R.string.contact_body_info, BuildConfig.VERSION_NAME, Build.VERSION.RELEASE, "${Build.MANUFACTURER} ${Build.MODEL}")
        } else {
            ""
        }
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

    override fun rate() {
        // صفحة التطبيق في Play (نافذة التقييم الداخلية لها حصة ولا تظهر دائمًا عند الطلب)
        val market = Intent(Intent.ACTION_VIEW, "market://details?id=${activity.packageName}".toUri())
        if (runCatching { activity.startActivity(market) }.isFailure) open("https://play.google.com/store/apps/details?id=${activity.packageName}".toUri())
    }

    override fun notificationSettings() {
        start(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, activity.packageName))
    }

    override fun batteryOptimizationSettings() {
        start(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    }

    override fun bubbleReady(): Boolean = ControlAccessibilityService.isEnabled(activity) || Settings.canDrawOverlays(activity)

    override fun overlaySettings() {
        start(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, "package:${activity.packageName}".toUri()))
    }

    override fun assistantSettings() {
        // صفحة «التطبيق المساعد» مباشرة، وإلا صفحة التطبيقات الافتراضية
        if (runCatching { activity.startActivity(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)) }.isFailure) {
            start(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
        }
    }

    override suspend fun mikaVoices(): List<String> = speaker.voices()

    override suspend fun tryVoice() {
        speaker.speak(activity.getString(R.string.mika_voice_sample), "mika_voice_sample")
    }

    override fun voiceSettings() {
        start(Intent("com.android.settings.TTS_SETTINGS"))
    }

    override fun moreApps() = open(BuildConfig.MORE_APPS_URL.toUri())

    override fun licenses() {
        start(Intent(activity, OssLicensesMenuActivity::class.java))
    }

    override fun privacyPolicy() = open(BuildConfig.PRIVACY_URL.toUri())

    override fun adPrivacyChoices() = ads.showPrivacyOptions(activity)

    override suspend fun connectGoogle(): ConnectOutcome = when (val r = google.connect(activity)) {
        is ConnectResult.Connected -> if (r.linked) ConnectOutcome.LINKED else ConnectOutcome.CONNECTED
        ConnectResult.Cancelled -> ConnectOutcome.CANCELLED
        ConnectResult.Failed -> ConnectOutcome.FAILED
    }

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
