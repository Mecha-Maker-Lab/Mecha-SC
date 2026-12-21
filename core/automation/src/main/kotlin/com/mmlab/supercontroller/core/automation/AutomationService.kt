package com.mmlab.supercontroller.core.automation

import android.Manifest
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.os.BatteryManager
import android.os.Build
import android.telephony.TelephonyManager
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.mmlab.supercontroller.core.domain.automation.AutomationRepository
import com.mmlab.supercontroller.core.domain.automation.TriggerEvent
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

/**
 * خدمة المقدمة «الأتمتة تعمل»: تستمع لأحداث النظام التي لا تصل للتطبيقات المغلقة
 * (Bluetooth، الشحن، البطارية، الشاشة، Wi-Fi، المكالمات). لا تعمل إلا حين تحتاجها أتمتة مفعّلة.
 */
@AndroidEntryPoint
class AutomationService : LifecycleService() {
    @Inject lateinit var hub: AutomationHub

    @Inject lateinit var notifier: RunNotifier

    @Inject lateinit var repo: AutomationRepository

    private var lastBattery = -1
    private var lastSsid: String? = null

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val event = toEvent(intent) ?: return
            lifecycleScope.launch { hub.dispatch(event) }
        }
    }

    private val wifiCallback = object : ConnectivityManager.NetworkCallback(FLAG_INCLUDE_LOCATION_INFO) {
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            // اسم الشبكة يحتاج إذن الموقع الدقيق في Android 10+، وإلا يصل «<unknown ssid>» فلا يطابق
            val ssid = (caps.transportInfo as? WifiInfo)?.ssid?.removeSurrounding("\"")?.takeIf { it != UNKNOWN_SSID } ?: return
            if (ssid == lastSsid) return
            lastSsid = ssid
            lifecycleScope.launch { hub.dispatch(TriggerEvent.WifiChanged(ssid, joined = true)) }
        }

        override fun onLost(network: Network) {
            val ssid = lastSsid ?: return
            lastSsid = null
            lifecycleScope.launch { hub.dispatch(TriggerEvent.WifiChanged(ssid, joined = false)) }
        }
    }

    override fun onCreate() {
        super.onCreate()
        notifier.ensureChannels()
        ServiceCompat.startForeground(this, RunNotifier.SERVICE_ID, notifier.serviceNotification(0), FGS_TYPE)
        repo.automations.onEach { list ->
            val n = list.count { it.enabled }
            androidx.core.app.NotificationManagerCompat.from(this).runCatching { notify(RunNotifier.SERVICE_ID, notifier.serviceNotification(n)) }
        }.launchIn(lifecycleScope)
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(TelephonyManager.ACTION_PHONE_STATE_CHANGED)
        }
        ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        val request = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
        runCatching { getSystemService(ConnectivityManager::class.java).registerNetworkCallback(request, wifiCallback) }
    }

    /** مراقبة المنارات واسم Wi-Fi في الخلفية تحتاج نوع «موقع» للخدمة؛ يُضاف فقط مع إذن الموقع الدقيق، وإلا تبقى «استخدام خاص». */
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val wantsLocation = intent?.getBooleanExtra(EXTRA_LOCATION, false) == true &&
            checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (wantsLocation && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            // البدء بنوع الموقع من الخلفية ممنوع؛ حينها تعمل المراقبة ما دام التطبيق ظاهرًا وتعود عند فتحه
            runCatching {
                ServiceCompat.startForeground(
                    this,
                    RunNotifier.SERVICE_ID,
                    notifier.serviceNotification(0),
                    FGS_TYPE or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
                )
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    private fun toEvent(i: Intent): TriggerEvent? = when (i.action) {
        BluetoothDevice.ACTION_ACL_CONNECTED, BluetoothDevice.ACTION_ACL_DISCONNECTED ->
            IntentCompat.getParcelableExtra(i, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)?.let {
                TriggerEvent.BluetoothChanged(it.address, i.action == BluetoothDevice.ACTION_ACL_CONNECTED)
            }

        Intent.ACTION_POWER_CONNECTED -> TriggerEvent.ChargingChanged(true)

        Intent.ACTION_POWER_DISCONNECTED -> TriggerEvent.ChargingChanged(false)

        Intent.ACTION_BATTERY_CHANGED -> {
            val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            val pct = if (level >= 0 && scale > 0) level * PERCENT / scale else -1
            val prev = lastBattery
            lastBattery = pct
            if (prev >= 0 && pct >= 0 && pct != prev) TriggerEvent.BatteryChanged(prev, pct) else null
        }

        Intent.ACTION_SCREEN_ON -> TriggerEvent.ScreenChanged(true)

        Intent.ACTION_SCREEN_OFF -> TriggerEvent.ScreenChanged(false)

        TelephonyManager.ACTION_PHONE_STATE_CHANGED ->
            if (i.getStringExtra(TelephonyManager.EXTRA_STATE) == TelephonyManager.EXTRA_STATE_RINGING) TriggerEvent.CallRinging else null

        else -> null
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(receiver) }
        runCatching { getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(wifiCallback) }
        super.onDestroy()
    }

    companion object {
        private const val PERCENT = 100
        private const val UNKNOWN_SSID = "<unknown ssid>"
        private const val EXTRA_LOCATION = "location"
        private val FGS_TYPE = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0

        /** يشغّل الخدمة أو يوقفها حسب الحاجة. بدء خدمة مقدمة من الخلفية قد يُمنع؛ نعيد المحاولة عند فتح التطبيق. */
        fun sync(context: Context, needed: Boolean, beacons: Boolean = false) {
            val intent = Intent(context, AutomationService::class.java).putExtra(EXTRA_LOCATION, beacons)
            if (needed) runCatching { ContextCompat.startForegroundService(context, intent) } else context.stopService(intent)
        }
    }
}
