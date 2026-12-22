package com.mmlab.supercontroller.core.control

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.view.KeyEvent
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.mmlab.supercontroller.core.domain.control.ControlMethod
import com.mmlab.supercontroller.core.domain.control.KeyCodes
import com.mmlab.supercontroller.core.domain.control.SupportedApps
import com.mmlab.supercontroller.core.domain.monetization.AdsPolicy
import com.mmlab.supercontroller.core.domain.repo.AdBreakRepository
import com.mmlab.supercontroller.core.domain.repo.SettingsRepository
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

/**
 * خدمة التحكم (مقدمة، تبدأ يدويًا فقط). تملك جلسة الوسائط (MediaSession) التي تستقبل أزرار Bluetooth
 * (السماعات، الريموت، الخواتم، أزرار السيارة)، وتُنشَّط فقط والتطبيق الظاهر مدعوم.
 */
@AndroidEntryPoint
class ControlSessionService : LifecycleService() {
    @Inject lateinit var bus: ControlBus

    @Inject lateinit var dispatcher: ControlDispatcher

    @Inject lateinit var router: PressRouter

    @Inject lateinit var ads: AdsPolicy

    @Inject lateinit var settings: SettingsRepository

    @Inject lateinit var adBreaks: AdBreakRepository

    @Inject lateinit var links: AppLinks

    @Inject lateinit var motion: MotionSensor

    @Inject lateinit var headEye: HeadEyeTracker

    private lateinit var notification: Notification

    private lateinit var session: MediaSession
    private val silence = SilentAudio()

    override fun onCreate() {
        super.onCreate()
        startInForeground()
        session = MediaSession(this, "Super Controller").apply { setCallback(callback) }

        // نشّط الجلسة فقط والتطبيق الظاهر مدعوم وطريقة Bluetooth مفعّلة، أو في وضع الاختبار
        combine(
            bus.foregroundPackage,
            bus.buttonTestMode,
            settings.settings.map {
                it.enabled && ControlMethod.BLUETOOTH_MEDIA in it.enabledMethods
            },
        ) { pkg, test, enabled ->
            test || (enabled && SupportedApps.isSupported(pkg))
        }.distinctUntilChanged().onEach { setActive(it) }.launchIn(lifecycleScope)

        // حركات الهاتف: المستشعر يعمل فقط والطريقة مفعّلة والتطبيق الظاهر مدعوم، أو في وضع الاختبار
        combine(
            bus.foregroundPackage,
            bus.buttonTestMode,
            settings.settings.map { it.enabled && ControlMethod.MOTION in it.enabledMethods },
        ) { pkg, test, enabled ->
            test || (enabled && SupportedApps.isSupported(pkg))
        }.distinctUntilChanged().onEach { on ->
            if (on) motion.start { key -> router.single(ControlMethod.MOTION, key, dispatcher::onInput) } else motion.stop()
        }.launchIn(lifecycleScope)

        // الرأس والعين: الكاميرا الأمامية تعمل فقط بالشروط نفسها، ونوع الخدمة يضم الكاميرا ما دامت تعمل
        combine(
            bus.foregroundPackage,
            bus.buttonTestMode,
            settings.settings.map { it.enabled && ControlMethod.HEAD_EYE in it.enabledMethods },
        ) { pkg, test, enabled ->
            test || (enabled && SupportedApps.isSupported(pkg))
        }.distinctUntilChanged().onEach { on -> setCamera(on) }.launchIn(lifecycleScope)

        // المفتاح الرئيسي مطفأ (وليس وضع اختبار) ⇒ لا خدمة أصلًا
        combine(settings.settings.map { it.enabled }, bus.buttonTestMode) { enabled, test -> enabled || test }
            .distinctUntilChanged().onEach { if (!it) stopSelf() }.launchIn(lifecycleScope)

        // عنوان شاشة السيارة: الأوامر المتبقية قبل الاستراحة القادمة (لا عدّ حين تكون الإعلانات متوقفة)
        combine(adBreaks.untilBreak, settings.settings) { left, _ -> left }
            .distinctUntilChanged().onEach { left -> lifecycleScope.launch { updateTitle(left.takeIf { ads.adsActive() }) } }
            .launchIn(lifecycleScope)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        return START_STICKY
    }

    override fun onDestroy() {
        setActive(false)
        motion.stop()
        headEye.stop()
        session.release()
        super.onDestroy()
    }

    /** تفعيل الجلسة بحالة "تشغيل" مع صوت صامت بلا Audio Focus، أو إطفاؤها لتعود الأزرار لسلوكها المعتاد. */
    private fun setActive(active: Boolean) {
        if (active) {
            silence.start()
            session.setPlaybackState(playingState(PlaybackState.STATE_PLAYING))
            session.isActive = true
        } else {
            session.setPlaybackState(playingState(PlaybackState.STATE_STOPPED))
            session.isActive = false
            silence.stop()
        }
    }

    private fun playingState(state: Int) = PlaybackState.Builder()
        .setActions(
            PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or
                PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE,
        )
        .setState(state, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f)
        .build()

    private fun updateTitle(untilBreak: Int?) {
        val title = if (untilBreak == null) getString(R.string.session_title_plain) else resources.latinQuantity(R.plurals.head_unit_until_ad, untilBreak)
        session.setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, title).build())
    }

    private val callback = object : MediaSession.Callback() {
        override fun onMediaButtonEvent(mediaButtonIntent: Intent): Boolean {
            @Suppress("DEPRECATION")
            val event = mediaButtonIntent.getParcelableExtra<KeyEvent>(Intent.EXTRA_KEY_EVENT) ?: return false
            val key = event.keyCode.toString()
            // النزول الأول فقط (التكرار التلقائي يُتجاهل)، والرفع يكمل الضغطة: مفرد/مزدوج/ثلاثي/طويل
            when {
                event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 -> router.down(ControlMethod.BLUETOOTH_MEDIA, key, dispatcher::onInput)
                event.action == KeyEvent.ACTION_UP -> router.up(ControlMethod.BLUETOOTH_MEDIA, key, dispatcher::onInput)
            }
            return true
        }

        // بعض الأجهزة ترسل أوامر AVRCP كأوامر نقل مباشرة بدل أحداث أزرار
        override fun onSkipToNext() = router.single(ControlMethod.BLUETOOTH_MEDIA, KeyCodes.MEDIA_NEXT.toString(), dispatcher::onInput)
        override fun onSkipToPrevious() = router.single(ControlMethod.BLUETOOTH_MEDIA, KeyCodes.MEDIA_PREVIOUS.toString(), dispatcher::onInput)
        override fun onPlay() = router.single(ControlMethod.BLUETOOTH_MEDIA, KeyCodes.MEDIA_PLAY.toString(), dispatcher::onInput)
        override fun onPause() = router.single(ControlMethod.BLUETOOTH_MEDIA, KeyCodes.MEDIA_PAUSE.toString(), dispatcher::onInput)
    }

    private fun startInForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.session_channel_name), NotificationManager.IMPORTANCE_MIN))
        val open = PendingIntent.getActivity(this, 0, links.homeIntent(), PendingIntent.FLAG_IMMUTABLE)
        notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_mecha_notification)
            .setContentTitle(getString(R.string.session_notification_title))
            .setContentText(getString(R.string.session_notification_text))
            .setContentIntent(open)
            .setOngoing(true)
            .setSilent(true)
            .build()
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
    }

    /**
     * Android 14+ يشترط نوع camera لخدمة المقدمة التي تستخدم الكاميرا، ولا يسمح به إلا والتطبيق ظاهر أو مستثنى؛
     * إن رُفض نترك الكاميرا مطفأة بصمت (فحص الجاهزية يشرح السبب).
     */
    private fun setCamera(on: Boolean) {
        if (!on) {
            headEye.stop()
            runCatching { ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE) }
            return
        }
        if (!headEye.installed() || !headEye.cameraGranted()) return
        val types = ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
        if (runCatching { ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, types) }.isFailure) return
        headEye.start(this, this) { key -> router.single(ControlMethod.HEAD_EYE, key, dispatcher::onInput) }
    }

    companion object {
        private const val CHANNEL = "car_session"
        private const val NOTIFICATION_ID = 7

        fun start(context: Context) {
            runCatching { ContextCompat.startForegroundService(context, Intent(context, ControlSessionService::class.java)) }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, ControlSessionService::class.java))
        }
    }
}
