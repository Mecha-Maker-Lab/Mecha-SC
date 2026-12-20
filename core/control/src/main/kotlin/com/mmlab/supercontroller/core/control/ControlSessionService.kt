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
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.mmlab.supercontroller.core.domain.ads.AdBreakSchedule
import com.mmlab.supercontroller.core.domain.control.ControlEngine
import com.mmlab.supercontroller.core.domain.control.Decision
import com.mmlab.supercontroller.core.domain.control.GestureSpec
import com.mmlab.supercontroller.core.domain.control.KeyMapper
import com.mmlab.supercontroller.core.domain.control.MediaKeyCodes
import com.mmlab.supercontroller.core.domain.control.SupportedApps
import com.mmlab.supercontroller.core.domain.repo.AdBreakRepository
import com.mmlab.supercontroller.core.domain.repo.SettingsRepository
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

/**
 * خدمة المقدمة أثناء اتصال السيارة. تملك جلسة الوسائط (MediaSession) التي تستقبل أزرار السيارة
 * (المقود وأزرار الشاشة وأزرار شاشة الموسيقى في الشاشة)، وتُنشَّط فقط وTikTok في المقدمة.
 */
@AndroidEntryPoint
class ControlSessionService : LifecycleService() {
    @Inject lateinit var bus: ControlBus

    @Inject lateinit var performer: GesturePerformer

    @Inject lateinit var engine: ControlEngine

    @Inject lateinit var settings: SettingsRepository

    @Inject lateinit var adBreaks: AdBreakRepository

    @Inject lateinit var links: AppLinks

    @Inject @ControlScope
    lateinit var controlScope: CoroutineScope

    private lateinit var session: MediaSession
    private val silence = SilentAudio()

    override fun onCreate() {
        super.onCreate()
        startInForeground()
        session = MediaSession(this, "Super Controller").apply { setCallback(callback) }

        // نشّط الجلسة فقط عندما يكون TikTok ظاهرًا والمفتاح الرئيسي مفعّلًا، أو في وضع اختبار الأزرار
        combine(bus.foregroundPackage, bus.buttonTestMode, settings.settings.map { it.enabled }) { pkg, test, enabled ->
            test || (enabled && SupportedApps.isSupported(pkg))
        }.distinctUntilChanged().onEach { setActive(it) }.launchIn(lifecycleScope)

        // المفتاح الرئيسي مطفأ (وليس وضع اختبار) ⇒ لا خدمة أصلًا
        combine(settings.settings.map { it.enabled }, bus.buttonTestMode) { enabled, test -> enabled || test }
            .distinctUntilChanged().onEach { if (!it) stopSelf() }.launchIn(lifecycleScope)

        // عنوان شاشة السيارة: التمريرات المتبقية قبل الإعلان القادم (لا عدّ في الجلسة الأولى)
        combine(adBreaks.untilBreak, settings.settings.map { AdBreakSchedule.adsAllowed(it.sessionCount) }) { left, ads -> left.takeIf { ads } }
            .distinctUntilChanged().onEach { updateTitle(it) }.launchIn(lifecycleScope)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        return START_STICKY
    }

    override fun onDestroy() {
        setActive(false)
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
        val title = if (untilBreak == null) "Super Controller" else resources.latinQuantity(R.plurals.head_unit_until_ad, untilBreak)
        session.setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, title).build())
    }

    private val callback = object : MediaSession.Callback() {
        override fun onMediaButtonEvent(mediaButtonIntent: Intent): Boolean {
            @Suppress("DEPRECATION")
            val event = mediaButtonIntent.getParcelableExtra<KeyEvent>(Intent.EXTRA_KEY_EVENT) ?: return false
            // كل ضغطة = فيديو واحد: نأخذ لحظة النزول الأولى فقط، والضغط الطويل يساوي ضغطة قصيرة
            if (KeyMapper.isPress(event.action == KeyEvent.ACTION_DOWN, event.repeatCount)) handle(event.keyCode, event.eventTime)
            return true
        }

        // بعض الشاشات ترسل أوامر AVRCP كأوامر نقل مباشرة بدل أحداث أزرار
        override fun onSkipToNext() = handle(MediaKeyCodes.NEXT, SystemClock.uptimeMillis())
        override fun onSkipToPrevious() = handle(MediaKeyCodes.PREVIOUS, SystemClock.uptimeMillis())
        override fun onPlay() = handle(MediaKeyCodes.PLAY, SystemClock.uptimeMillis())
        override fun onPause() = handle(MediaKeyCodes.PAUSE, SystemClock.uptimeMillis())
    }

    /**
     * معالجة الضغطة على الخيط الرئيسي فورًا (UNDISPATCHED): الإعدادات والعدّاد في الذاكرة،
     * فتبدأ الإيماءة في نفس دورة الحدث. نسجل زمن الاستجابة من لحظة الحدث حتى إرسال الإيماءة.
     */
    private fun handle(keyCode: Int, eventTime: Long) {
        controlScope.launch(start = CoroutineStart.UNDISPATCHED) {
            // وضع اختبار الأزرار: نعرض الزر والإجراء المقابل فقط، بلا إيماءة ولا عدّ
            if (bus.buttonTestMode.value) {
                val action = KeyMapper.map(keyCode, settings.current().reversed)
                bus.emitTest(ButtonTestEvent(keyCode, KeyEvent.keyCodeToString(keyCode), action))
                return@launch
            }
            when (val d = engine.onKey(keyCode, performer)) {
                is Decision.Perform -> {
                    performer.perform(d.action)
                    val latency = SystemClock.uptimeMillis() - eventTime
                    Log.i(LATENCY_TAG, "action=${d.action} latencyMs=$latency target=${GestureSpec.LATENCY_TARGET_MS}")
                    if (d.counted) updateTitle(d.untilBreak)
                }

                // حان الإعلان: تُفتح شاشة الاستراحة في تطبيقنا، والإعلان يبدأ بعد نقرة المستخدم هناك
                Decision.AdBreak -> performer.startActivity(links.adBreakIntent())

                Decision.Ignore -> Unit
            }
        }
    }

    private fun startInForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.session_channel_name), NotificationManager.IMPORTANCE_MIN))
        val open = PendingIntent.getActivity(this, 0, links.homeIntent(), PendingIntent.FLAG_IMMUTABLE)
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification_car)
            .setContentTitle(getString(R.string.session_notification_title))
            .setContentText(getString(R.string.session_notification_text))
            .setContentIntent(open)
            .setOngoing(true)
            .setSilent(true)
            .build()
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
    }

    companion object {
        const val LATENCY_TAG = "ControlLatency"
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
