package com.mmlab.supercontroller.core.devices.ble

import android.annotation.SuppressLint
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.ParcelUuid
import com.mmlab.supercontroller.core.domain.automation.TriggerEvent
import com.mmlab.supercontroller.core.domain.devices.BeaconSighting
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.merge

/** إعلان Bluetooth واحد بعد تحليله. */
private data class Advert(val id: String, val name: String, val rssi: Int)

/**
 * البحث عن المنارات: قصير وسريع لاختيار منارة، وطويل بطاقة منخفضة ومرشحات للمراقبة.
 * لا يعمل إلا إن مُنح إذن البحث والموقع مسبقًا (لا يطلبه من هنا).
 */
@Singleton
class BleScanner @Inject constructor(@ApplicationContext private val context: Context) {
    /** للهاتف Bluetooth LE ونافذة اختيار الأجهزة المرافقة؟ (وإلا يُخفى الخيار) */
    val supported: Boolean
        get() = context.packageManager.run {
            hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE) && hasSystemFeature(PackageManager.FEATURE_COMPANION_DEVICE_SETUP)
        }

    val permitted: Boolean get() = BlePermissions.granted(context, BlePermissions.SCAN)

    /** المنارات القريبة الآن (لشاشة الاختيار). */
    fun nearby(): Flow<BeaconSighting> = scan(emptyList(), ScanSettings.SCAN_MODE_LOW_LATENCY) { BeaconSighting(it.id, it.name, it.rssi) }

    /** أحداث اقتراب/ابتعاد [ids]؛ الغياب الطويل يُعدّ ابتعادًا. */
    fun proximity(ids: Set<String>): Flow<TriggerEvent> {
        val filters = ids.mapNotNull { filterFor(it) }
        if (filters.isEmpty()) return emptyFlow()
        val tracker = ProximityTracker()
        val seen = scan(filters, ScanSettings.SCAN_MODE_LOW_POWER) { a ->
            if (a.id !in
                ids
            ) {
                null
            } else {
                synchronized(tracker) { tracker.update(a.id, a.rssi, System.currentTimeMillis()) }?.let { TriggerEvent.BeaconChanged(a.id, it) }
            }
        }
        val lost = flow {
            while (true) {
                delay(TICK_MS)
                synchronized(tracker) { tracker.tick(System.currentTimeMillis()) }.forEach { emit(TriggerEvent.BeaconChanged(it, false)) }
            }
        }
        return merge(seen, lost)
    }

    @SuppressLint("MissingPermission")
    private fun <T : Any> scan(filters: List<ScanFilter>, mode: Int, map: (Advert) -> T?): Flow<T> = callbackFlow {
        val scanner = BlePermissions.adapter(context)?.takeIf { it.isEnabled }?.bluetoothLeScanner
        if (!permitted || scanner == null) {
            close()
            return@callbackFlow
        }
        val cb = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                map(advert(result))?.let { trySend(it) }
            }

            override fun onScanFailed(errorCode: Int) {
                close()
            }
        }
        val settings = ScanSettings.Builder().setScanMode(mode).build()
        runCatching { scanner.startScan(filters.ifEmpty { null }, settings, cb) }.onFailure { close() }
        awaitClose { runCatching { scanner.stopScan(cb) } }
    }

    @SuppressLint("MissingPermission")
    private fun advert(r: ScanResult): Advert {
        val record = r.scanRecord
        val id = BleParse.beaconId(record?.getManufacturerSpecificData(BleParse.APPLE), record?.getServiceData(ParcelUuid(Gatt.EDDYSTONE)), r.device.address)
        val name = record?.deviceName ?: runCatching { r.device.name }.getOrNull() ?: id.substringAfter(':').take(NAME_LENGTH)
        return Advert(id, name, r.rssi)
    }

    private fun filterFor(id: String): ScanFilter? {
        val b = ScanFilter.Builder()
        BleParse.macOf(id)?.let { return b.setDeviceAddress(it).build() }
        BleParse.iBeaconFilter(id)?.let { (d, m) -> return b.setManufacturerData(BleParse.APPLE, d, m).build() }
        BleParse.eddystoneFilter(id)?.let { (d, m) -> return b.setServiceData(ParcelUuid(Gatt.EDDYSTONE), d, m).build() }
        return null
    }

    private companion object {
        const val TICK_MS = 15_000L
        const val NAME_LENGTH = 17
    }
}
