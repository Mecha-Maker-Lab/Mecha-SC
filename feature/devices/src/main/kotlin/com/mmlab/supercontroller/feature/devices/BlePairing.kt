package com.mmlab.supercontroller.feature.devices

import android.bluetooth.le.ScanResult
import android.companion.AssociationInfo
import android.companion.AssociationRequest
import android.companion.BluetoothLeDeviceFilter
import android.companion.CompanionDeviceManager
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.IntentCompat

/** الجهاز الذي اختاره المستخدم في نافذة النظام. */
data class BleChoice(val address: String, val name: String)

/**
 * اختيار جهاز Bluetooth LE عبر نافذة النظام (CompanionDeviceManager): المستخدم يرى الأجهزة القريبة ويختار واحدًا،
 * فلا يحتاج التطبيق إذن البحث ولا الموقع.
 */
object BlePairing {
    fun associate(context: Context, onChooser: (IntentSender) -> Unit, onFailure: () -> Unit) {
        val cdm = context.getSystemService(CompanionDeviceManager::class.java) ?: return onFailure()
        val request = AssociationRequest.Builder().addDeviceFilter(BluetoothLeDeviceFilter.Builder().build()).setSingleDevice(false).build()
        val callback = object : CompanionDeviceManager.Callback() {
            override fun onAssociationPending(intentSender: IntentSender) = onChooser(intentSender)

            @Deprecated("Android 12 وأقدم")
            override fun onDeviceFound(intentSender: IntentSender) = onChooser(intentSender)

            override fun onFailure(error: CharSequence?) = onFailure()
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                cdm.associate(request, context.mainExecutor, callback)
            } else {
                @Suppress("DEPRECATION")
                cdm.associate(request, callback, Handler(Looper.getMainLooper()))
            }
        }.onFailure { onFailure() }
    }

    /** يستخرج العنوان والاسم من نتيجة النافذة (يختلف شكلها قبل Android 13 وبعده). */
    fun chosen(data: Intent?): BleChoice? {
        if (data == null) return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            IntentCompat.getParcelableExtra(data, CompanionDeviceManager.EXTRA_ASSOCIATION, AssociationInfo::class.java)?.let { a ->
                val mac = a.deviceMacAddress?.toString()?.uppercase() ?: return null
                return BleChoice(mac, a.displayName?.toString().orEmpty())
            }
        }
        @Suppress("DEPRECATION")
        val r = IntentCompat.getParcelableExtra(data, CompanionDeviceManager.EXTRA_DEVICE, ScanResult::class.java) ?: return null
        return BleChoice(r.device.address.uppercase(), r.scanRecord?.deviceName.orEmpty())
    }
}
