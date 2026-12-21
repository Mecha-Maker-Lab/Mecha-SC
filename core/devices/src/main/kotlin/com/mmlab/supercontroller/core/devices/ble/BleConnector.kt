package com.mmlab.supercontroller.core.devices.ble

import android.content.Context
import com.mmlab.supercontroller.core.devices.Connector
import com.mmlab.supercontroller.core.devices.Link
import com.mmlab.supercontroller.core.devices.LinkResult
import com.mmlab.supercontroller.core.devices.Paired
import com.mmlab.supercontroller.core.devices.Remote
import com.mmlab.supercontroller.core.devices.newLink
import com.mmlab.supercontroller.core.domain.automation.ActionResult
import com.mmlab.supercontroller.core.domain.automation.RunReason
import com.mmlab.supercontroller.core.domain.devices.DeviceKind
import com.mmlab.supercontroller.core.domain.devices.Platform
import com.mmlab.supercontroller.core.domain.devices.Readings
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** يفتح جلسة GATT حقيقية عبر [GattClient]. */
class AndroidGattOpener @Inject constructor(@ApplicationContext private val context: Context) : GattOpener {
    override suspend fun open(address: String): GattSession = GattClient.connect(context, address)
}

/**
 * أجهزة Bluetooth LE بخدمات GATT القياسية: التنبيه الفوري (رنين محدد المفاتيح)، والبطارية، والبيئة
 * (حرارة ورطوبة). الإضافة بعد اختيار المستخدم الجهاز من نافذة النظام (CompanionDeviceManager)،
 * والعنوان يُحفظ في [Link.host]. القراءات تُخزَّن 5 دقائق لتجنّب الاتصال مع كل تحديث.
 */
@Singleton
class BleConnector @Inject constructor(private val opener: GattOpener) : Connector {
    override val platform = Platform.BLE

    private val lock = Mutex()
    private val cache = mutableMapOf<String, Pair<Long, Map<String, String>>>()

    /** جهاز اختاره المستخدم: نتصل ونكتشف خدماته. */
    suspend fun add(address: String, name: String): LinkResult {
        val mac = address.trim().uppercase(Locale.ROOT)
        if (!MAC.matches(mac)) return LinkResult.Invalid
        return try {
            val services = supportedServices(mac)
            if (services.isEmpty()) {
                LinkResult.NoStandardServices
            } else {
                val link = newLink(Platform.BLE, name.ifBlank { mac }, mac, extra = mapOf(SERVICES to services.joinToString(",")))
                LinkResult.Ready(link, listOf(remote(link, readings(link, force = true))))
            }
        } catch (_: SecurityException) {
            LinkResult.NeedsPermission
        } catch (@Suppress("TooGenericExceptionCaught") _: Exception) {
            LinkResult.Unreachable
        }
    }

    // الاتصال واكتشاف الخدمات ثم الإغلاق
    private suspend fun supportedServices(mac: String): List<String> = opener.open(mac).use { Gatt.supported(it.services) }

    override suspend fun list(link: Link, secret: String?): List<Remote>? {
        val values = readings(link, force = false) ?: return null
        return listOf(remote(link, values))
    }

    override suspend fun power(link: Link, secret: String?, device: Paired, on: Boolean): ActionResult = alert(link, if (on) "high" else "off")

    override suspend fun setValue(link: Link, secret: String?, device: Paired, attribute: String, value: String): ActionResult =
        if (attribute == ATTR_ALERT) alert(link, value) else ActionResult.Failed(RunReason.UNKNOWN)

    private suspend fun alert(link: Link, value: String): ActionResult {
        val level = Gatt.alertLevel(value) ?: return ActionResult.Failed(RunReason.UNKNOWN)
        if (Gatt.SERVICE_ALERT !in services(link)) return ActionResult.Failed(RunReason.UNKNOWN)
        return session(link) { s ->
            if (s.write(Gatt.IMMEDIATE_ALERT, Gatt.ALERT_LEVEL, byteArrayOf(level))) ActionResult.Done else ActionResult.Failed(RunReason.DEVICE_UNREACHABLE)
        }
    }

    /** القراءات (من الذاكرة إن كانت حديثة)؛ null إن تعذّر الاتصال. جهاز التنبيه وحده لا يحتاج اتصالًا. */
    private suspend fun readings(link: Link, force: Boolean): Map<String, String>? = lock.withLock {
        val sensors = services(link) - Gatt.SERVICE_ALERT
        if (sensors.isEmpty()) return@withLock emptyMap()
        val now = System.currentTimeMillis()
        cache[link.id]?.takeIf { !force && now - it.first < CACHE_MS }?.let { return@withLock it.second }
        val values = runCatching { opener.open(link.host).use { read(it, sensors) } }.getOrNull() ?: return@withLock null
        cache[link.id] = now to values
        values
    }

    private suspend fun read(s: GattSession, sensors: Set<String>): Map<String, String> = buildMap {
        if (Gatt.SERVICE_BATTERY in sensors) BleParse.battery(s.read(Gatt.BATTERY, Gatt.BATTERY_LEVEL))?.let { put(Readings.BATTERY, it) }
        if (Gatt.SERVICE_ENV in sensors) {
            BleParse.temperature(s.read(Gatt.ENVIRONMENT, Gatt.TEMPERATURE))?.let { put(Readings.TEMPERATURE, it) }
            BleParse.humidity(s.read(Gatt.ENVIRONMENT, Gatt.HUMIDITY))?.let { put(Readings.HUMIDITY, it) }
        }
    }

    private suspend fun session(link: Link, block: suspend (GattSession) -> ActionResult): ActionResult = try {
        opener.open(link.host).use { block(it) }
    } catch (_: SecurityException) {
        ActionResult.Failed(RunReason.PERMISSION_MISSING)
    } catch (@Suppress("TooGenericExceptionCaught") _: Exception) {
        ActionResult.Failed(RunReason.DEVICE_UNREACHABLE)
    }

    private fun remote(link: Link, values: Map<String, String>?) =
        Remote(REMOTE_ID, link.name, if (Gatt.SERVICE_ALERT in services(link)) DeviceKind.OTHER else DeviceKind.SENSOR, readings = values.orEmpty())

    companion object {
        const val REMOTE_ID = "ble"
        const val ATTR_ALERT = "alert"
        private const val SERVICES = "services"
        private const val CACHE_MS = 5 * 60_000L
        private val MAC = Regex("([0-9A-F]{2}:){5}[0-9A-F]{2}")

        fun services(link: Link): Set<String> = link.extra[SERVICES].orEmpty().split(',').filter { it.isNotBlank() }.toSet()
    }
}
