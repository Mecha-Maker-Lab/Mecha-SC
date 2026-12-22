package com.mmlab.supercontroller.core.devices.hid

import android.annotation.SuppressLint
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.pm.PackageManager
import com.mmlab.supercontroller.core.devices.ble.BlePermissions
import com.mmlab.supercontroller.core.domain.di.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.Executors
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** حالة الهاتف كلوحة مفاتيح وفأرة. */
sealed interface HidState {
    /** الهاتف لا يدعم دور جهاز HID، أو Bluetooth مغلق. */
    data object Unavailable : HidState

    /** ينقصه إذن الأجهزة القريبة. */
    data object NeedsPermission : HidState
    data object Starting : HidState

    /** مسجَّل وينتظر اتصال الكمبيوتر. */
    data object Ready : HidState
    data class Connecting(val address: String) : HidState
    data class Connected(val address: String) : HidState
}

/** كمبيوتر مقترن بالهاتف في إعدادات Bluetooth. */
data class BondedComputer(val address: String, val name: String, val isComputer: Boolean)

/** الاتصال بالكمبيوتر (واجهة لتُستبدل في الاختبار). */
interface HidLink {
    val state: StateFlow<HidState>

    /** يسجّل الهاتف ويتصل بـ[address]؛ true إن اتصل خلال المهلة. */
    suspend fun ensure(address: String): Boolean
    fun disconnect()
    fun send(command: PcCommand): Boolean

    /** تقارير جاهزة من يد الألعاب. */
    fun send(reports: List<HidReport>): Boolean = false
}

/**
 * الهاتف لوحة مفاتيح وفأرة وريموت وسائط للكمبيوتر عبر BluetoothHidDevice، بلا تطبيق على الكمبيوتر.
 * التقارير تمر بقناة واحدة بالترتيب (الإفلات لا يسبق الضغط).
 */
@SuppressLint("MissingPermission")
@Singleton
class HidHost @Inject constructor(@ApplicationContext private val context: Context, @IoDispatcher io: CoroutineDispatcher) : HidLink {
    private val scope = CoroutineScope(SupervisorJob() + io)
    private val queue = Channel<HidReport>(Channel.UNLIMITED)
    private val mutable = MutableStateFlow<HidState>(HidState.Unavailable)
    override val state: StateFlow<HidState> = mutable.asStateFlow()

    @Volatile private var proxy: BluetoothHidDevice? = null

    @Volatile private var host: BluetoothDevice? = null

    val supported: Boolean get() = context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH)

    init {
        scope.launch {
            for (r in queue) {
                val p = proxy
                val h = host
                if (p != null && h != null) runCatching { p.sendReport(h, r.id, r.data) }
            }
        }
    }

    private val callback = object : BluetoothHidDevice.Callback() {
        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
            mutable.value = if (registered) HidState.Ready else HidState.Unavailable
            // الكمبيوتر المتصل سابقًا قد يعود وحده
            if (registered && pluggedDevice != null) proxy?.connect(pluggedDevice)
        }

        override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
            when (state) {
                BluetoothProfile.STATE_CONNECTED -> {
                    host = device
                    mutable.value = HidState.Connected(device.address)
                }

                BluetoothProfile.STATE_CONNECTING -> mutable.value = HidState.Connecting(device.address)

                BluetoothProfile.STATE_DISCONNECTED -> if (host?.address == device.address || host == null) {
                    host = null
                    if (proxy != null) mutable.value = HidState.Ready
                }

                else -> Unit
            }
        }
    }

    /** يطلب خدمة HID من النظام ويسجّل التطبيق (مرة واحدة). */
    fun start() {
        if (!BlePermissions.granted(context, BlePermissions.CONNECT)) {
            mutable.value = HidState.NeedsPermission
            return
        }
        if (proxy != null || mutable.value == HidState.Starting) return
        val adapter = BlePermissions.adapter(context)?.takeIf { it.isEnabled } ?: return run { mutable.value = HidState.Unavailable }
        mutable.value = HidState.Starting
        val listener = object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, p: BluetoothProfile) {
                val hid = p as BluetoothHidDevice
                proxy = hid
                val sdp = BluetoothHidDeviceAppSdpSettings(NAME, NAME, NAME, BluetoothHidDevice.SUBCLASS1_COMBO, Hid.DESCRIPTOR)
                val ok = runCatching { hid.registerApp(sdp, null, null, Executors.newSingleThreadExecutor(), callback) }.getOrDefault(false)
                if (!ok) mutable.value = HidState.Unavailable
            }

            override fun onServiceDisconnected(profile: Int) {
                proxy = null
                host = null
                mutable.value = HidState.Unavailable
            }
        }
        if (!adapter.getProfileProxy(context, listener, BluetoothProfile.HID_DEVICE)) mutable.value = HidState.Unavailable
    }

    /** الأجهزة المقترنة، الكمبيوترات أولًا. */
    fun bonded(): List<BondedComputer> {
        if (!BlePermissions.granted(context, BlePermissions.CONNECT)) return emptyList()
        val devices = BlePermissions.adapter(context)?.bondedDevices.orEmpty()
        return devices.map {
            BondedComputer(it.address, it.name ?: it.address, it.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.COMPUTER)
        }.sortedWith(compareBy({ !it.isComputer }, { it.name }))
    }

    override suspend fun ensure(address: String): Boolean {
        if (state.value == HidState.Connected(address)) return true
        start()
        // انتظار التسجيل ثم الاتصال
        val registered = withTimeoutOrNull(START_MS) { state.first { it == HidState.Ready || it is HidState.Connected } }
        return when {
            registered == null -> false
            registered == HidState.Connected(address) -> true
            !requestConnect(address) -> false
            else -> withTimeoutOrNull(CONNECT_MS) { state.first { it == HidState.Connected(address) } } != null
        }
    }

    private fun requestConnect(address: String): Boolean {
        val p = proxy
        val adapter = BlePermissions.adapter(context)
        return p != null && adapter != null && runCatching { p.connect(adapter.getRemoteDevice(address)) }.getOrDefault(false)
    }

    override fun disconnect() {
        val p = proxy ?: return
        host?.let { runCatching { p.disconnect(it) } }
    }

    override fun send(command: PcCommand): Boolean = send(Hid.reports(command))

    override fun send(reports: List<HidReport>): Boolean {
        if (state.value !is HidState.Connected) return false
        reports.forEach { queue.trySend(it) }
        return true
    }

    private companion object {
        const val NAME = "Mecha 0"
        const val START_MS = 5_000L
        const val CONNECT_MS = 10_000L
    }
}
