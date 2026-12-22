package com.mmlab.mechasm.core.control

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
import android.os.PowerManager
import android.view.KeyEvent
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.mmlab.mechasm.core.control.voice.VoiceListener
import com.mmlab.mechasm.core.domain.control.Command
import com.mmlab.mechasm.core.domain.control.ControlMethod
import com.mmlab.mechasm.core.domain.control.KeyCodes
import com.mmlab.mechasm.core.domain.control.SupportedApps
import com.mmlab.mechasm.core.domain.edition.Edition
import com.mmlab.mechasm.core.domain.repo.BalanceRepository
import com.mmlab.mechasm.core.domain.repo.SettingsRepository
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * خدمة التحكم (مقدمة): أزرار Bluetooth عبر جلسة وسائط، والتمرير التلقائي، والأوامر الصوتية.
 * كل واحدة تعمل فقط وطريقتها مفعّلة وتطبيق مدعوم ظاهر، وتتوقف الخدمة وحدها بعد ترك التطبيقات بمدة.
 * أزرار صوت الهاتف لا تحتاجها: خدمة Accessibility وحدها تكفيها.
 */
@AndroidEntryPoint
class ControlSessionService : LifecycleService() {
    @Inject lateinit var bus: ControlBus

    @Inject lateinit var dispatcher: ControlDispatcher

    @Inject lateinit var router: PressRouter

    @Inject lateinit var settings: SettingsRepository

    @Inject lateinit var balance: BalanceRepository

    @Inject lateinit var edition: Edition

    @Inject lateinit var links: AppLinks

    @Inject lateinit var voice: VoiceListener

    private lateinit var session: MediaSession
    private val silence = SilentAudio()
    private var types = 0

    override fun onCreate() {
        super.onCreate()
        enterForeground()
        session = MediaSession(this, "Mecha SM").apply { setCallback(callback) }
        val inApp = combine(settings.settings, bus.foregroundPackage) { s, pkg -> s.enabled && SupportedApps.isSupported(pkg) }.distinctUntilChanged()
        val listening = combine(inApp, bus.trying) { on, trying -> on || trying != null }

        // الجلسة تستقبل الأزرار فقط وقت الحاجة، وإلا تعود الأزرار لسلوكها المعتاد
        whenUsing(ControlMethod.BLUETOOTH, listening).onEach(::setActive).launchIn(lifecycleScope)

        val scroll = combine(whenUsing(ControlMethod.AUTO_SCROLL, inApp), settings.settings.map { it.autoScrollSeconds }) { on, s -> s.takeIf { on } }
        lifecycleScope.launch { scroll.distinctUntilChanged().collectLatest { seconds -> seconds?.let { autoScroll(it) } } }

        val speak = combine(whenUsing(ControlMethod.VOICE, listening), bus.recording) { on, recording -> on && !recording }
        lifecycleScope.launch { speak.distinctUntilChanged().collectLatest { if (it) voice.listen(dispatcher::onCommand) } }

        lifecycleScope.launch {
            combine(settings.settings.map { it.enabled }, bus.trying) { on, trying -> on || trying != null }
                .distinctUntilChanged().collectLatest { if (!it) stopSelf() }
        }
        lifecycleScope.launch {
            listening.distinctUntilChanged().collectLatest {
                if (!it) {
                    delay(IDLE_STOP_MS)
                    stopSelf()
                }
            }
        }
        balance.balance.onEach(::updateTitle).launchIn(lifecycleScope)
    }

    private fun whenUsing(method: ControlMethod, condition: Flow<Boolean>): Flow<Boolean> =
        combine(condition, settings.settings.map { method in it.enabledMethods }) { on, used -> on && used }.distinctUntilChanged()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        // قد تكون الأوامر الصوتية فُعّلت بعد بدء الخدمة: نضيف نوع الميكروفون
        enterForeground()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        setActive(false)
        session.release()
        super.onDestroy()
    }

    /** «التالي» كل مدة. أي أمر من المستخدم يبدأ العد من جديد، فلا ينتقل الفيديو بعد لمسته مباشرة. */
    private suspend fun autoScroll(seconds: Int) {
        val power = getSystemService(PowerManager::class.java)
        merge(flowOf(null), bus.done).collectLatest {
            while (lifecycleScope.isActive) {
                delay(seconds * MS)
                if (power.isInteractive) dispatcher.onCommand(Command.NEXT)
            }
        }
    }

    /** تفعيل الجلسة بحالة "تشغيل" مع صوت صامت بلا Audio Focus، أو إطفاؤها. */
    private fun setActive(active: Boolean) {
        if (active) silence.start() else silence.stop()
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or
                        PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE,
                )
                .setState(if (active) PlaybackState.STATE_PLAYING else PlaybackState.STATE_STOPPED, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f)
                .build(),
        )
        session.isActive = active
    }

    /** ما يظهر على شاشة السيارة أو السماعة: اسم التطبيق والرصيد. */
    private fun updateTitle(left: Int) {
        val title = if (edition.ownerUnlocked) getString(R.string.session_title_plain) else getString(R.string.session_title_balance, left.toString())
        session.setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, title).build())
    }

    private val callback = object : MediaSession.Callback() {
        override fun onMediaButtonEvent(mediaButtonIntent: Intent): Boolean {
            @Suppress("DEPRECATION")
            val event = mediaButtonIntent.getParcelableExtra<KeyEvent>(Intent.EXTRA_KEY_EVENT) ?: return false
            router.onKey(ControlMethod.BLUETOOTH, event, dispatcher::onInput)
            return true
        }

        // بعض الأجهزة ترسل أوامر AVRCP كأوامر نقل مباشرة بدل أحداث أزرار
        override fun onSkipToNext() = single(KeyCodes.MEDIA_NEXT)
        override fun onSkipToPrevious() = single(KeyCodes.MEDIA_PREVIOUS)
        override fun onPlay() = single(KeyCodes.MEDIA_PLAY)
        override fun onPause() = single(KeyCodes.MEDIA_PAUSE)

        private fun single(code: Int) = router.single(ControlMethod.BLUETOOTH, code.toString(), dispatcher::onInput)
    }

    /**
     * Android 14+ لا يسمح بنوع microphone إلا والتطبيق ظاهر وقت البدء (زر «تشغيل» في بطاقة التطبيق)؛
     * إن رُفض تكمل الخدمة بلا أوامر صوتية.
     */
    private fun enterForeground() {
        val base = ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
        val wanted = if (voice.available()) base or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else base
        if (wanted == types) return
        val n = notification()
        val started = listOf(wanted, base).firstOrNull { t ->
            (t != types) && runCatching { ServiceCompat.startForeground(this, NOTIFICATION_ID, n, t) }.isSuccess
        }
        if (started != null) types = started
        if (types == 0) stopSelf()
    }

    private fun notification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.session_channel_name), NotificationManager.IMPORTANCE_MIN))
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_mecha_notification)
            .setContentTitle(getString(R.string.session_notification_title))
            .setContentText(getString(R.string.session_notification_text))
            .setContentIntent(PendingIntent.getActivity(this, 0, links.homeIntent(), PendingIntent.FLAG_IMMUTABLE))
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    companion object {
        private const val CHANNEL = "control_session"
        private const val NOTIFICATION_ID = 7
        private const val MS = 1000L
        private const val IDLE_STOP_MS = 10 * 60 * MS

        /** الطرق التي تحتاج هذه الخدمة. */
        val METHODS = setOf(ControlMethod.BLUETOOTH, ControlMethod.AUTO_SCROLL, ControlMethod.VOICE)

        /** يبدأ الخدمة إن سمح النظام (من الخلفية قد يُرفض، فتبقى أزرار صوت الهاتف تعمل). */
        fun start(context: Context) {
            runCatching { ContextCompat.startForegroundService(context, Intent(context, ControlSessionService::class.java)) }
        }
    }
}
