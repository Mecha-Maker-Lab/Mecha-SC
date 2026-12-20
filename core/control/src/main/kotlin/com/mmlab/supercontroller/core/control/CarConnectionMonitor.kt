package com.mmlab.supercontroller.core.control

import android.Manifest
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.mmlab.supercontroller.core.domain.repo.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** جهاز Bluetooth مقترن يظهر في قائمة اختيار السيارة. */
data class PairedDevice(val address: String, val name: String)

/**
 * يتابع اتصال سيارة المستخدم (الجهاز الذي اختاره فقط): عند الاتصال تبدأ خدمة الجلسة،
 * وعند الانفصال تتوقف دون فعل أي شيء في TikTok.
 */
@Singleton
class CarConnectionMonitor @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
    @ControlScope private val scope: CoroutineScope,
) {
    private val connected = MutableStateFlow(false)
    val carConnected: StateFlow<Boolean> = connected.asStateFlow()

    fun hasPermission(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    /** الأجهزة المقترنة مرتبة بالاسم. فارغة إن لم تُمنح الصلاحية أو كان Bluetooth غير متاح. */
    @Suppress("MissingPermission")
    fun pairedDevices(): List<PairedDevice> {
        if (!hasPermission()) return emptyList()
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return emptyList()
        return runCatching {
            adapter.bondedDevices.map { PairedDevice(it.address, it.name ?: it.address) }.sortedBy { it.name.lowercase() }
        }.getOrDefault(emptyList())
    }

    @Suppress("MissingPermission", "DEPRECATION")
    fun onAclBroadcast(intent: Intent) {
        val device: BluetoothDevice = (
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
            } else {
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
            }
            ) ?: return
        scope.launch {
            val s = settings.current()
            if (device.address != s.carDeviceAddress) return@launch
            when (intent.action) {
                BluetoothDevice.ACTION_ACL_CONNECTED -> setConnected(true)
                BluetoothDevice.ACTION_ACL_DISCONNECTED -> setConnected(false)
            }
        }
    }

    /** فحص الاتصال الحالي (عند تفعيل الخدمة أو بعد اختيار السيارة) عبر ملفي الصوت والمكالمات. */
    @Suppress("MissingPermission")
    fun checkCurrentConnection() {
        if (!hasPermission()) return
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return
        scope.launch {
            val address = settings.current().carDeviceAddress ?: return@launch setConnected(false)
            var found = false
            var pending = PROFILES.size
            PROFILES.forEach { profile ->
                val ok = adapter.getProfileProxy(
                    context,
                    object : BluetoothProfile.ServiceListener {
                        override fun onServiceConnected(p: Int, proxy: BluetoothProfile) {
                            if (runCatching { proxy.connectedDevices.any { it.address == address } }.getOrDefault(false)) found = true
                            adapter.closeProfileProxy(p, proxy)
                            if (--pending == 0) setConnected(found)
                        }

                        override fun onServiceDisconnected(p: Int) = Unit
                    },
                    profile,
                )
                if (!ok && --pending == 0) setConnected(found)
            }
        }
    }

    private fun setConnected(value: Boolean) {
        connected.value = value
        scope.launch {
            val enabled = settings.current().enabled
            if (value && enabled) ControlSessionService.start(context) else ControlSessionService.stop(context)
        }
    }

    /** وضع اختبار الأزرار من شاشة الإعدادات: نشغّل الجلسة حتى دون اتصال السيارة (التطبيق في المقدمة). */
    fun startButtonTest(bus: ControlBus) {
        bus.setButtonTestMode(true)
        ControlSessionService.start(context)
    }

    fun endButtonTest(bus: ControlBus) {
        bus.setButtonTestMode(false)
        if (!connected.value) ControlSessionService.stop(context)
    }

    companion object {
        private val PROFILES = listOf(BluetoothProfile.A2DP, BluetoothProfile.HEADSET)

        fun aclFilter() = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        }
    }
}
