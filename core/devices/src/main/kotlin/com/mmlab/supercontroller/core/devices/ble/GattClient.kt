package com.mmlab.supercontroller.core.devices.ble

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.io.Closeable
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout

/** أذونات Bluetooth حسب إصدار Android. */
object BlePermissions {
    /** الاتصال بجهاز مقترن (Android 12+ إذن وقت التشغيل؛ الأقدم إذن عادي). */
    val CONNECT: Array<String> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) arrayOf(Manifest.permission.BLUETOOTH_CONNECT) else emptyArray()

    /** البحث عن المنارات: البحث والموقع الدقيق (المنارات تكشف الموقع، لذا لا نعلن neverForLocation). */
    val SCAN: Array<String> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.ACCESS_FINE_LOCATION)
    } else {
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }

    fun granted(context: Context, permissions: Array<String>) = permissions.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    fun adapter(context: Context): BluetoothAdapter? = context.getSystemService(BluetoothManager::class.java)?.adapter
}

/** جلسة GATT مفتوحة (واجهة لتُستبدل في الاختبار). */
interface GattSession : Closeable {
    val services: List<UUID>
    suspend fun read(service: UUID, characteristic: UUID): ByteArray?
    suspend fun write(service: UUID, characteristic: UUID, value: ByteArray): Boolean
}

/** يفتح جلسة GATT مع عنوان؛ يرمي عند الفشل. */
fun interface GattOpener {
    suspend fun open(address: String): GattSession
}

/**
 * عميل GATT صغير بدوال suspend: اتصال، اكتشاف الخدمات، قراءة وكتابة خاصية. عملية واحدة في كل مرة
 * (Android لا يقبل عمليتين متزامنتين على الاتصال نفسه)، ولكل عملية مهلة.
 */
@SuppressLint("MissingPermission")
class GattClient private constructor(private val gatt: BluetoothGatt, private val callback: Callback) : GattSession {
    private val lock = Mutex()

    override val services: List<UUID> get() = gatt.services.map { it.uuid }

    private suspend fun discover() = op { gatt.discoverServices() }

    override suspend fun read(service: UUID, characteristic: UUID): ByteArray? {
        val c = gatt.getService(service)?.getCharacteristic(characteristic) ?: return null
        return op { gatt.readCharacteristic(c) } as? ByteArray
    }

    override suspend fun write(service: UUID, characteristic: UUID, value: ByteArray): Boolean {
        val c = gatt.getService(service)?.getCharacteristic(characteristic) ?: return false
        // Immediate Alert يُكتب بلا رد؛ لا ننتظر تأكيدًا حينها
        val noResponse = c.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0
        val type = if (noResponse) BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE else BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        return if (noResponse) {
            lock.withLock { writeNow(c, value, type) }
        } else {
            runCatching { op { writeNow(c, value, type) } }.isSuccess
        }
    }

    @Suppress("DEPRECATION")
    private fun writeNow(c: BluetoothGattCharacteristic, value: ByteArray, type: Int): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        gatt.writeCharacteristic(c, value, type) == BluetoothGatt.GATT_SUCCESS
    } else {
        c.writeType = type
        c.value = value
        gatt.writeCharacteristic(c)
    }

    private suspend fun op(start: () -> Boolean): Any? = lock.withLock {
        val d = CompletableDeferred<Any?>()
        callback.pending = d
        if (!start()) throw IOException("gatt busy")
        withTimeout(OP_TIMEOUT_MS) { d.await() }
    }

    override fun close() {
        runCatching { gatt.disconnect() }
        runCatching { gatt.close() }
    }

    private class Callback : BluetoothGattCallback() {
        val connected = CompletableDeferred<Unit>()

        @Volatile var pending: CompletableDeferred<Any?>? = null

        private fun finish(ok: Boolean, value: Any?) {
            pending?.let { if (ok) it.complete(value) else it.completeExceptionally(IOException("gatt failed")) }
        }

        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                connected.complete(Unit)
            } else {
                val e = IOException("disconnected")
                connected.completeExceptionally(e)
                pending?.completeExceptionally(e)
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) = finish(status == BluetoothGatt.GATT_SUCCESS, Unit)

        override fun onCharacteristicRead(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray, status: Int) =
            finish(status == BluetoothGatt.GATT_SUCCESS, value)

        @Deprecated("Android 12 وأقدم")
        @Suppress("DEPRECATION")
        override fun onCharacteristicRead(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) =
            finish(status == BluetoothGatt.GATT_SUCCESS, characteristic.value)

        override fun onCharacteristicWrite(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) =
            finish(status == BluetoothGatt.GATT_SUCCESS, Unit)
    }

    companion object {
        private const val OP_TIMEOUT_MS = 5_000L
        private const val CONNECT_TIMEOUT_MS = 10_000L

        /** يتصل بالجهاز [address] (BLE). يرمي عند الفشل أو انتهاء المهلة أو غياب الإذن. */
        suspend fun connect(context: Context, address: String): GattClient {
            if (!BlePermissions.granted(context, BlePermissions.CONNECT)) throw SecurityException("bluetooth connect")
            val adapter = BlePermissions.adapter(context)?.takeIf { it.isEnabled } ?: throw IOException("bluetooth off")
            val device: BluetoothDevice = adapter.getRemoteDevice(address)
            val cb = Callback()
            val gatt = checkNotNull(device.connectGatt(context, false, cb, BluetoothDevice.TRANSPORT_LE)) { "connect failed" }
            val client = GattClient(gatt, cb)
            try {
                withTimeout(CONNECT_TIMEOUT_MS) { cb.connected.await() }
                client.discover()
            } catch (e: Exception) {
                client.close()
                throw e
            }
            return client
        }
    }
}
