package com.mmlab.supercontroller.core.automation

import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.VibrationEffect
import android.os.VibratorManager
import androidx.core.net.toUri
import com.mmlab.supercontroller.core.control.AutoScroller
import com.mmlab.supercontroller.core.control.ControlSessionService
import com.mmlab.supercontroller.core.control.GesturePerformer
import com.mmlab.supercontroller.core.domain.automation.Action
import com.mmlab.supercontroller.core.domain.automation.ActionExecutor
import com.mmlab.supercontroller.core.domain.automation.ActionResult
import com.mmlab.supercontroller.core.domain.automation.RunReason
import com.mmlab.supercontroller.core.domain.automation.UrlPolicy
import com.mmlab.supercontroller.core.domain.automation.VolumeStream
import com.mmlab.supercontroller.core.domain.devices.DeviceHub
import com.mmlab.supercontroller.core.domain.repo.QuickMode
import com.mmlab.supercontroller.core.domain.repo.SettingsChange
import com.mmlab.supercontroller.core.domain.repo.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Optional
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.jvm.optionals.getOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** منفّذ الإجراءات على Android. كل فشل يعود بسبب واضح يظهر في السجل والإشعار. */
@Singleton
class ActionExecutorImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
    private val performer: GesturePerformer,
    private val scroller: AutoScroller,
    private val notifier: RunNotifier,
    private val speaker: Speaker,
    private val webhook: WebhookClient,
    private val shizuku: ShizukuBridge,
    private val hub: Optional<DeviceHub>,
) : ActionExecutor {
    override suspend fun execute(action: Action): ActionResult = runCatching { run(action) }
        .getOrElse { if (it is SecurityException) failed(RunReason.PERMISSION_MISSING) else failed(RunReason.UNKNOWN) }

    @Suppress("CyclomaticComplexMethod")
    private suspend fun run(a: Action): ActionResult = when (a) {
        is Action.OpenApp -> context.packageManager.getLaunchIntentForPackage(a.packageName)
            ?.let { open(it, a.packageName) } ?: failed(RunReason.UNKNOWN)

        is Action.OpenUrl -> when (UrlPolicy.check(a.url)) {
            UrlPolicy.Result.Allowed -> open(Intent(Intent.ACTION_VIEW, a.url.toUri()), a.url)
            is UrlPolicy.Result.Rejected -> failed(RunReason.URL_NOT_ALLOWED)
        }

        is Action.ShowNotification -> if (notifier.custom(a.title, a.text)) ActionResult.Done else failed(RunReason.PERMISSION_MISSING)

        is Action.Speak -> if (speaker.speak(a.text) == SpeakResult.DONE) ActionResult.Done else failed(RunReason.UNKNOWN)

        is Action.SetVolume -> volume(a.stream, a.percent)

        is Action.DoNotDisturb -> dnd(a.on)

        is Action.CopyText -> withContext(Dispatchers.Main) {
            context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("", a.text))
            ActionResult.Done
        }

        is Action.Vibrate -> {
            val v = context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            v?.vibrate(VibrationEffect.createOneShot(a.millis.coerceIn(MIN_VIBRATE, MAX_VIBRATE).toLong(), VibrationEffect.DEFAULT_AMPLITUDE))
            ActionResult.Done
        }

        is Action.ControlService -> {
            if (a.start) ControlSessionService.start(context) else ControlSessionService.stop(context)
            ActionResult.Done
        }

        is Action.SwitchProfile -> {
            settings.apply(SettingsChange.Mode(QuickMode.entries.firstOrNull { it.name == a.profileId }))
            ActionResult.Done
        }

        is Action.AutoScroll -> when {
            !a.start -> ActionResult.Done.also { scroller.stop() }
            !performer.isAvailable -> failed(RunReason.PERMISSION_MISSING)
            else -> ActionResult.Done.also { scroller.start() }
        }

        is Action.EnableMethod -> {
            settings.setMethodEnabled(a.method, a.enabled)
            ActionResult.Done
        }

        is Action.DevicePower -> hub.getOrNull()?.power(a.deviceId, a.on) ?: failed(RunReason.DEVICE_UNREACHABLE)

        is Action.RunScene -> hub.getOrNull()?.runScene(a.sceneId) ?: failed(RunReason.DEVICE_UNREACHABLE)

        is Action.SetDeviceValue -> hub.getOrNull()?.setValue(a.deviceId, a.attribute, a.value) ?: failed(RunReason.DEVICE_UNREACHABLE)

        is Action.Webhook -> webhook.send(a)

        is Action.ToggleWifi -> shizuku.run("svc wifi ${if (a.on) "enable" else "disable"}")

        is Action.ToggleBluetooth -> shizuku.run("svc bluetooth ${if (a.on) "enable" else "disable"}")
    }

    /**
     * فتح نشاط من الخلفية: Android 10+ يمنعه، إلا من خدمة Accessibility.
     * إن لم تكن مفعّلة نضع إشعارًا يفتحه بلمسة بدل الفشل الصامت.
     */
    private fun open(intent: Intent, label: String): ActionResult {
        val i = intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (performer.startActivity(i)) return ActionResult.Done
        return if (notifier.tapToOpen(i, label)) ActionResult.Done else failed(RunReason.BACKGROUND_START_BLOCKED)
    }

    private fun volume(stream: VolumeStream, percent: Int): ActionResult {
        val am = context.getSystemService(AudioManager::class.java) ?: return failed(RunReason.UNKNOWN)
        val s = when (stream) {
            VolumeStream.MEDIA -> AudioManager.STREAM_MUSIC
            VolumeStream.RING -> AudioManager.STREAM_RING
            VolumeStream.ALARM -> AudioManager.STREAM_ALARM
            VolumeStream.NOTIFICATION -> AudioManager.STREAM_NOTIFICATION
        }
        val nm = context.getSystemService(NotificationManager::class.java)
        // تغيير صوت الرنين في وضع عدم الإزعاج يحتاج إذن سياسة الإشعارات
        if (stream != VolumeStream.MEDIA && nm?.isNotificationPolicyAccessGranted == false &&
            nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
        ) {
            return failed(RunReason.PERMISSION_MISSING)
        }
        val max = am.getStreamMaxVolume(s)
        am.setStreamVolume(s, (max * percent.coerceIn(0, PERCENT) + PERCENT / 2) / PERCENT, 0)
        return ActionResult.Done
    }

    private fun dnd(on: Boolean): ActionResult {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return failed(RunReason.UNKNOWN)
        if (!nm.isNotificationPolicyAccessGranted) return failed(RunReason.PERMISSION_MISSING)
        nm.setInterruptionFilter(if (on) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL)
        return ActionResult.Done
    }

    private fun failed(r: RunReason) = ActionResult.Failed(r)

    private companion object {
        const val PERCENT = 100
        const val MIN_VIBRATE = 50
        const val MAX_VIBRATE = 5_000
    }
}
