@file:Suppress("MagicNumber")

package com.mmlab.supercontroller.core.devices.ble

import java.util.Locale
import java.util.UUID

/** معرّفات GATT القياسية التي ندعمها (Bluetooth SIG). */
object Gatt {
    private fun sig(short: Int): UUID = UUID.fromString(String.format(Locale.ROOT, "0000%04x-0000-1000-8000-00805f9b34fb", short))

    val IMMEDIATE_ALERT: UUID = sig(0x1802)
    val ALERT_LEVEL: UUID = sig(0x2A06)
    val BATTERY: UUID = sig(0x180F)
    val BATTERY_LEVEL: UUID = sig(0x2A19)
    val ENVIRONMENT: UUID = sig(0x181A)
    val TEMPERATURE: UUID = sig(0x2A6E)
    val HUMIDITY: UUID = sig(0x2A6F)
    val EDDYSTONE: UUID = sig(0xFEAA)

    /** أسماء قصيرة تُحفظ مع الاتصال. */
    const val SERVICE_ALERT = "alert"
    const val SERVICE_BATTERY = "battery"
    const val SERVICE_ENV = "env"

    fun supported(services: Collection<UUID>): List<String> = buildList {
        if (IMMEDIATE_ALERT in services) add(SERVICE_ALERT)
        if (BATTERY in services) add(SERVICE_BATTERY)
        if (ENVIRONMENT in services) add(SERVICE_ENV)
    }

    /** مستوى التنبيه: 0 إيقاف، 1 خفيف، 2 عالٍ. */
    fun alertLevel(value: String): Byte? = when (value.lowercase(Locale.ROOT)) {
        "off", "0" -> 0
        "mild", "1" -> 1
        "high", "on", "2" -> 2
        else -> null
    }?.toByte()
}

/** تحليل القيم والإعلانات (خالص، يُختبر وحده). */
object BleParse {
    const val APPLE = 0x004C
    private const val IBEACON_LENGTH = 23
    private const val EDDYSTONE_UID_LENGTH = 18
    private const val NAMESPACE_HEX = 20
    private const val INSTANCE_HEX = 12

    fun battery(v: ByteArray?): String? = v?.takeIf { it.isNotEmpty() }?.let { (it[0].toInt() and 0xFF).coerceAtMost(100).toString() }

    /** درجة الحرارة: sint16 بوحدة 0.01 °C. */
    fun temperature(v: ByteArray?): String? = v?.takeIf { it.size >= 2 }?.let {
        val raw = ((it[1].toInt() shl 8) or (it[0].toInt() and 0xFF)).toShort().toInt()
        if (raw == Short.MIN_VALUE.toInt()) null else String.format(Locale.ROOT, "%.1f", raw / 100.0)
    }

    /** الرطوبة: uint16 بوحدة 0.01 %. */
    fun humidity(v: ByteArray?): String? = v?.takeIf { it.size >= 2 }?.let {
        val raw = ((it[1].toInt() and 0xFF) shl 8) or (it[0].toInt() and 0xFF)
        if (raw == 0xFFFF) null else String.format(Locale.ROOT, "%.0f", raw / 100.0)
    }

    /**
     * معرّف المنارة الثابت: iBeacon (UUID وmajor وminor) أو Eddystone-UID، وإلا عنوان MAC.
     * [apple] بيانات الشركة 0x004C، و[eddystone] بيانات خدمة 0xFEAA.
     */
    fun beaconId(apple: ByteArray?, eddystone: ByteArray?, address: String): String {
        if (apple != null && isIBeacon(apple)) {
            val uuid = hex(apple, 2, 16).let {
                "${it.substring(0, 8)}-${it.substring(8, 12)}-${it.substring(12, 16)}-${it.substring(16, 20)}-${it.substring(20)}"
            }
            val major = ((apple[18].toInt() and 0xFF) shl 8) or (apple[19].toInt() and 0xFF)
            val minor = ((apple[20].toInt() and 0xFF) shl 8) or (apple[21].toInt() and 0xFF)
            return "ibeacon:$uuid:$major:$minor"
        }
        if (eddystone != null && eddystone.size >= EDDYSTONE_UID_LENGTH && eddystone[0] == 0x00.toByte()) {
            return "eddystone:${hex(eddystone, 2, 10)}:${hex(eddystone, 12, 6)}"
        }
        return "mac:${address.uppercase(Locale.ROOT)}"
    }

    // بادئة iBeacon: النوع 0x02 والطول 0x15
    private fun isIBeacon(a: ByteArray): Boolean = a.size >= IBEACON_LENGTH && a[0] == 0x02.toByte() && a[1] == 0x15.toByte()

    /** مرشح بيانات الشركة لـ iBeacon معيّن (البيانات والقناع)، أو null لغير iBeacon. */
    fun iBeaconFilter(id: String): Pair<ByteArray, ByteArray>? {
        val p = id.split(':').takeIf { it.size == 4 && it[0] == "ibeacon" } ?: return null
        val uuid = runCatching { UUID.fromString(p[1]) }.getOrNull()
        val major = p[2].toIntOrNull()
        val minor = p[3].toIntOrNull()
        if (uuid == null || major == null || minor == null) return null
        val data = ByteArray(IBEACON_LENGTH)
        data[0] = 0x02
        data[1] = 0x15
        for (i in 0 until 8) data[2 + i] = (uuid.mostSignificantBits shr (56 - i * 8)).toByte()
        for (i in 0 until 8) data[10 + i] = (uuid.leastSignificantBits shr (56 - i * 8)).toByte()
        data[18] = (major shr 8).toByte()
        data[19] = major.toByte()
        data[20] = (minor shr 8).toByte()
        data[21] = minor.toByte()
        // آخر بايت (قوة الإرسال) لا يُقارن
        val mask = ByteArray(IBEACON_LENGTH) { if (it < IBEACON_LENGTH - 1) 0xFF.toByte() else 0 }
        return data to mask
    }

    /** مرشح بيانات الخدمة لـ Eddystone-UID معيّن. */
    fun eddystoneFilter(id: String): Pair<ByteArray, ByteArray>? {
        val p = id.split(':').takeIf { it.size == 3 && it[0] == "eddystone" } ?: return null
        if (p[1].length != NAMESPACE_HEX || p[2].length != INSTANCE_HEX) return null
        val bytes = runCatching { unhex(p[1] + p[2]) }.getOrNull() ?: return null
        val data = byteArrayOf(0x00, 0x00) + bytes
        val mask = byteArrayOf(0xFF.toByte(), 0x00) + ByteArray(bytes.size) { 0xFF.toByte() }
        return data to mask
    }

    fun macOf(id: String): String? = id.removePrefix("mac:").takeIf { id.startsWith("mac:") && it.matches(Regex("([0-9A-F]{2}:){5}[0-9A-F]{2}")) }

    private fun hex(b: ByteArray, from: Int, len: Int) = (from until from + len).joinToString("") { String.format(Locale.ROOT, "%02x", b[it]) }

    private fun unhex(s: String) = ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
}

/**
 * قرب المنارة (خالص، يُختبر وحده): متوسط متحرك لقوة الإشارة. «قريب» عند تجاوز [NEAR_RSSI]،
 * و«بعيد» عند الضعف تحت [FAR_RSSI] أو الغياب [LOST_MS]. الفرق بين العتبتين يمنع التذبذب.
 */
class ProximityTracker {
    private class State(var rssi: Double, var seen: Long, var near: Boolean)

    private val states = mutableMapOf<String, State>()

    /** إشارة جديدة؛ يعيد الحالة الجديدة إن تغيّرت. */
    fun update(id: String, rssi: Int, now: Long): Boolean? {
        val s = states.getOrPut(id) { State(rssi.toDouble(), now, false) }
        s.rssi = s.rssi * (1 - ALPHA) + rssi * ALPHA
        s.seen = now
        val near = if (s.near) s.rssi >= FAR_RSSI else s.rssi >= NEAR_RSSI
        return near.takeIf { it != s.near }?.also { s.near = it }
    }

    /** المنارات القريبة التي غابت طويلًا تصبح بعيدة. */
    fun tick(now: Long): List<String> = states.filter { (_, s) -> s.near && now - s.seen > LOST_MS }.keys.onEach { states.getValue(it).near = false }.toList()

    companion object {
        const val NEAR_RSSI = -75
        const val FAR_RSSI = -88
        const val LOST_MS = 45_000L
        private const val ALPHA = 0.35
    }
}
