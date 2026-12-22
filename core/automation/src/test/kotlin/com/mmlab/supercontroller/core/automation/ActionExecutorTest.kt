package com.mmlab.supercontroller.core.automation

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.ClipboardManager
import android.media.AudioManager
import android.os.Looper
import android.speech.tts.TextToSpeech
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.mmlab.supercontroller.core.control.AutoScroller
import com.mmlab.supercontroller.core.control.ControlBus
import com.mmlab.supercontroller.core.control.ControlDispatcher
import com.mmlab.supercontroller.core.control.ControlSessionService
import com.mmlab.supercontroller.core.control.GesturePerformer
import com.mmlab.supercontroller.core.domain.automation.Action
import com.mmlab.supercontroller.core.domain.automation.ActionResult
import com.mmlab.supercontroller.core.domain.automation.HttpMethod
import com.mmlab.supercontroller.core.domain.automation.RunReason
import com.mmlab.supercontroller.core.domain.automation.VolumeStream
import com.mmlab.supercontroller.core.domain.control.ControlEngine
import com.mmlab.supercontroller.core.domain.control.ControlMethod
import com.mmlab.supercontroller.core.domain.devices.DeviceHub
import com.mmlab.supercontroller.core.domain.repo.QuickMode
import com.mmlab.supercontroller.core.domain.repo.SettingsChange
import java.io.File
import java.time.Duration
import java.util.Locale
import java.util.Optional
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.ShadowTextToSpeech

/** كل نوع إجراء يُنفَّذ أو يفشل بسبب واضح، دون Accessibility ولا Shizuku. */
@RunWith(RobolectricTestRunner::class)
@OptIn(ExperimentalCoroutinesApi::class)
class ActionExecutorTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val settings = FakeSettings()
    private val hub = FakeHub()
    private val nm = app.getSystemService(NotificationManager::class.java)

    private fun executor(devices: DeviceHub? = hub): ActionExecutorImpl {
        val scope = CoroutineScope(Dispatchers.Unconfined)
        val performer = GesturePerformer()
        val bus = ControlBus()
        val engine = ControlEngine(settings, FakeAdBreaks(), { false }, { emptyMap() })
        val dispatcher = ControlDispatcher(app, engine, performer, { emptyMap() }, bus, FakeLinks(), FakeStats(), scope)
        return ActionExecutorImpl(
            app, settings, performer, AutoScroller(app, dispatcher, bus, settings, scope), RunNotifier(app).also { it.ensureChannels() },
            Speaker(app, settings, Dispatchers.Unconfined),
            WebhookClient(Dispatchers.Unconfined) {
                true
            },
            ShizukuBridge(settings, Dispatchers.Unconfined), Optional.ofNullable(devices),
        )
    }

    /** التنفيذ على الخيط الرئيسي مع تشغيل حلقة Robolectric حتى ينتهي. */
    private fun run(a: Action, ex: ActionExecutorImpl = executor(), whileWaiting: () -> Unit = {}): ActionResult {
        val d = CoroutineScope(Dispatchers.Main).async { ex.execute(a) }
        val looper = shadowOf(Looper.getMainLooper())
        repeat(MAX_SPINS) {
            looper.idle()
            whileWaiting()
            if (d.isCompleted) return d.getCompleted()
        }
        error("لم ينتهِ الإجراء $a")
    }

    @Before fun grant() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    @Test fun openUrlRespectsPolicyAndFallsBackToTapNotification() {
        assertThat(run(Action.OpenUrl("https://example.com"))).isEqualTo(ActionResult.Done)
        assertThat(shadowOf(nm).allNotifications).isNotEmpty()
        assertThat(run(Action.OpenUrl("http://example.com"))).isEqualTo(ActionResult.Failed(RunReason.URL_NOT_ALLOWED))
        assertThat(run(Action.OpenUrl("javascript:alert(1)"))).isEqualTo(ActionResult.Failed(RunReason.URL_NOT_ALLOWED))
    }

    @Test fun openUnknownAppFails() {
        assertThat(run(Action.OpenApp("no.such.app"))).isInstanceOf(ActionResult.Failed::class.java)
    }

    @Test fun notificationNeedsPermission() {
        assertThat(run(Action.ShowNotification("t", "x"))).isEqualTo(ActionResult.Done)
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertThat(run(Action.ShowNotification("t", "x"))).isEqualTo(ActionResult.Failed(RunReason.PERMISSION_MISSING))
    }

    /** محرّك نطق وهمي: يعرف [known]، ويكتب ملفًا فارغًا إن طُلب ([writes]) ثم يقول «تم». */
    private fun speak(known: Locale?, writes: Boolean = true): ActionResult {
        ShadowMediaPlayer.setMediaInfoProvider { ShadowMediaPlayer.MediaInfo(LINE_MS, 0) }
        ShadowTextToSpeech.reset()
        known?.let { ShadowTextToSpeech.addLanguageAvailability(it) }
        var initialised = false
        return run(Action.Speak("مرحبا")) {
            val tts = ShadowTextToSpeech.getLastTextToSpeechInstance() ?: return@run
            val shadow = shadowOf(tts)
            if (!initialised) {
                initialised = true
                shadow.onInitListener.onInit(TextToSpeech.SUCCESS)
            } else if (shadow.lastSynthesizeToFileText != null) {
                val line = File(app.cacheDir, "mika_line.wav")
                if (writes) line.writeBytes(ByteArray(1)) else line.delete()
                shadow.utteranceProgressListener?.onDone("mika")
            }
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(LINE_MS.toLong()))
        }
    }

    @Test fun speakPlaysTheLineTheEngineRendered() {
        assertThat(speak(Locale.getDefault())).isEqualTo(ActionResult.Done)
    }

    @Test fun speakFailsWhenTheLanguageIsMissingOrNothingWasRendered() {
        assertThat(speak(null)).isInstanceOf(ActionResult.Failed::class.java)
        assertThat(speak(Locale.getDefault(), writes = false)).isInstanceOf(ActionResult.Failed::class.java)
    }

    @Test fun volumeIsSetAsPercent() {
        val am = app.getSystemService(AudioManager::class.java)
        assertThat(run(Action.SetVolume(VolumeStream.MEDIA, 100))).isEqualTo(ActionResult.Done)
        assertThat(am.getStreamVolume(AudioManager.STREAM_MUSIC)).isEqualTo(am.getStreamMaxVolume(AudioManager.STREAM_MUSIC))
        assertThat(run(Action.SetVolume(VolumeStream.MEDIA, 0))).isEqualTo(ActionResult.Done)
        assertThat(am.getStreamVolume(AudioManager.STREAM_MUSIC)).isEqualTo(0)
    }

    @Test fun doNotDisturbNeedsPolicyAccess() {
        assertThat(run(Action.DoNotDisturb(true))).isEqualTo(ActionResult.Failed(RunReason.PERMISSION_MISSING))
        shadowOf(nm).setNotificationPolicyAccessGranted(true)
        assertThat(run(Action.DoNotDisturb(true))).isEqualTo(ActionResult.Done)
        assertThat(nm.currentInterruptionFilter).isEqualTo(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
    }

    @Test fun copyAndVibrate() {
        assertThat(run(Action.CopyText("نص"))).isEqualTo(ActionResult.Done)
        assertThat(app.getSystemService(ClipboardManager::class.java).primaryClip!!.getItemAt(0).text.toString()).isEqualTo("نص")
        assertThat(run(Action.Vibrate(200))).isEqualTo(ActionResult.Done)
    }

    @Test fun controlServiceStarts() {
        assertThat(run(Action.ControlService(true))).isEqualTo(ActionResult.Done)
        assertThat(shadowOf(app).nextStartedService.component!!.className).isEqualTo(ControlSessionService::class.java.name)
        assertThat(run(Action.ControlService(false))).isEqualTo(ActionResult.Done)
    }

    @Test fun profileAndMethodSwitches() {
        assertThat(run(Action.SwitchProfile("SLEEP"))).isEqualTo(ActionResult.Done)
        assertThat(settings.changes).contains(SettingsChange.Mode(QuickMode.SLEEP))
        assertThat(run(Action.EnableMethod(ControlMethod.VOICE, true))).isEqualTo(ActionResult.Done)
        assertThat(settings.s.enabledMethods).contains(ControlMethod.VOICE)
    }

    @Test fun autoScrollNeedsAccessibilityToStart() {
        assertThat(run(Action.AutoScroll(true))).isEqualTo(ActionResult.Failed(RunReason.PERMISSION_MISSING))
        assertThat(run(Action.AutoScroll(false))).isEqualTo(ActionResult.Done)
    }

    @Test fun deviceActionsGoThroughTheHub() {
        assertThat(run(Action.DevicePower("lamp", true))).isEqualTo(ActionResult.Done)
        assertThat(run(Action.RunScene("night"))).isEqualTo(ActionResult.Done)
        assertThat(run(Action.SetDeviceValue("lamp", "brightness", "40"))).isEqualTo(ActionResult.Done)
        assertThat(hub.calls).containsExactly("power:lamp:true", "scene:night", "set:lamp:brightness=40").inOrder()
        val noHub = executor(devices = null)
        assertThat(run(Action.DevicePower("lamp", true), noHub)).isEqualTo(ActionResult.Failed(RunReason.DEVICE_UNREACHABLE))
    }

    @Test fun webhookToPublicHttpIsRefused() {
        assertThat(run(Action.Webhook(HttpMethod.GET, "http://8.8.8.8/"))).isEqualTo(ActionResult.Failed(RunReason.URL_NOT_ALLOWED))
    }

    @Test fun wifiAndBluetoothNeedShizuku() {
        assertThat(run(Action.ToggleWifi(false))).isEqualTo(ActionResult.Failed(RunReason.SHIZUKU_REQUIRED))
        assertThat(run(Action.ToggleBluetooth(true))).isEqualTo(ActionResult.Failed(RunReason.SHIZUKU_REQUIRED))
    }

    private companion object {
        const val MAX_SPINS = 200
        const val LINE_MS = 40
    }
}
