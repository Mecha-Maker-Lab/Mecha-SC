package com.mmlab.supercontroller.core.control.wake

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.BatteryManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.mmlab.supercontroller.core.control.AppLinks
import com.mmlab.supercontroller.core.control.CarConnectionMonitor
import com.mmlab.supercontroller.core.control.ControlBus
import com.mmlab.supercontroller.core.control.ControlRequest
import com.mmlab.supercontroller.core.control.R
import com.mmlab.supercontroller.core.domain.di.DefaultDispatcher
import com.mmlab.supercontroller.core.domain.repo.SettingsRepository
import com.mmlab.supercontroller.core.domain.repo.WakeWordMode
import com.mmlab.supercontroller.core.domain.wake.Mfcc
import com.mmlab.supercontroller.core.domain.wake.SpeechSegmenter
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch

/**
 * الاستماع لكلمة التنبيه «ميكا» على الهاتف فقط. الخدمة تبقى جاهزة، لكن الميكروفون لا يُفتح إلا
 * والشرط الذي اختاره المستخدم متحقق (دائمًا / أثناء الشحن / عند اتصال السيارة)، وليس أثناء التسجيل أو ولوحة ميكا ظاهرة.
 * الصوت لا يُحفظ ولا يُرسل؛ نقارن كل مقطع قصير بالتسجيلات الشخصية ثم نتركه.
 */
@AndroidEntryPoint
class WakeWordService : LifecycleService() {
    @Inject lateinit var settings: SettingsRepository

    @Inject lateinit var store: WakeWordStore

    @Inject lateinit var bus: ControlBus

    @Inject lateinit var car: CarConnectionMonitor

    @Inject lateinit var links: AppLinks

    @Inject lateinit var mic: MicSource

    @Inject @DefaultDispatcher
    lateinit var compute: CoroutineDispatcher

    private val charging = MutableStateFlow(false)
    private val battery = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            charging.value = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun onCreate() {
        super.onCreate()
        if (!startInForeground()) {
            stopSelf()
            return
        }
        // البث «اللاصق» يعطي حالة الشحن الحالية فورًا
        ContextCompat.registerReceiver(this, battery, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)

        val mode = settings.settings.map { it.wakeWord }.distinctUntilChanged()
        lifecycleScope.launch {
            mode.collectLatest { if (it == WakeWordMode.OFF || store.matcher() == null) stopSelf() }
        }
        lifecycleScope.launch {
            combine(mode, charging, car.carConnected, bus.wakeEnrolling, bus.mikaVisible) { m, plugged, inCar, enrolling, mika ->
                !enrolling && !mika && when (m) {
                    WakeWordMode.OFF -> false
                    WakeWordMode.ALWAYS -> true
                    WakeWordMode.CHARGING -> plugged
                    WakeWordMode.CAR -> inCar
                }
            }.distinctUntilChanged().collectLatest { listen -> if (listen) listen() }
        }
    }

    // يُلغى تلقائيًا (ويُغلق الميكروفون) حين يتغير الشرط
    private suspend fun listen() {
        val matcher = store.matcher() ?: return
        val segmenter = SpeechSegmenter()
        mic.frames().mapNotNull(segmenter::onFrame)
            .map { matcher.matches(Mfcc.of(it)) }
            .flowOn(compute)
            .collect { heard ->
                if (heard) {
                    bus.request(ControlRequest.StartMika)
                    // مهلة قصيرة حتى تظهر اللوحة وتأخذ الميكروفون
                    delay(PAUSE_MS)
                    segmenter.reset()
                }
            }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(battery) }
        super.onDestroy()
    }

    private fun startInForeground(): Boolean {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.wake_channel_name), NotificationManager.IMPORTANCE_MIN))
        val open = PendingIntent.getActivity(this, 0, links.homeIntent(), PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_mecha_notification)
            .setContentTitle(getString(R.string.wake_notification_title))
            .setContentText(getString(R.string.wake_notification_text))
            .setContentIntent(open)
            .setOngoing(true)
            .setSilent(true)
            .build()
        // Android 14+ لا يسمح ببدء خدمة ميكروفون من الخلفية: نبدأها فقط والتطبيق ظاهر
        return runCatching {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        }.isSuccess
    }

    companion object {
        private const val CHANNEL = "wake_word"
        private const val NOTIFICATION_ID = 9
        private const val PAUSE_MS = 2_000L

        fun start(context: Context) {
            runCatching { ContextCompat.startForegroundService(context, Intent(context, WakeWordService::class.java)) }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, WakeWordService::class.java))
        }
    }
}
