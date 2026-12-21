package com.mmlab.supercontroller.core.devices.ble

import com.google.common.truth.Truth.assertThat
import com.mmlab.supercontroller.core.devices.LinkResult
import com.mmlab.supercontroller.core.devices.Paired
import com.mmlab.supercontroller.core.domain.automation.ActionResult
import com.mmlab.supercontroller.core.domain.automation.RunReason
import com.mmlab.supercontroller.core.domain.devices.DeviceKind
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Test

/** جلسة GATT وهمية: خدمات وقيم ثابتة، وتسجيل ما يُكتب. */
class FakeGatt(override val services: List<UUID>, private val values: Map<UUID, ByteArray> = emptyMap()) : GattSession {
    val written = mutableListOf<Pair<UUID, ByteArray>>()
    var closed = false
    override suspend fun read(service: UUID, characteristic: UUID) = values[characteristic]
    override suspend fun write(service: UUID, characteristic: UUID, value: ByteArray) = written.add(characteristic to value)
    override fun close() {
        closed = true
    }
}

/** تحليل قيم GATT والإعلانات، وقرب المنارة، وموصّل Bluetooth بجلسة وهمية. */
class BleTest {
    @Test fun parsesStandardValues() {
        assertThat(BleParse.battery(byteArrayOf(87))).isEqualTo("87")
        // 0x0907 = 2311 → 23.1 °C؛ والسالب: -550 → -5.5
        assertThat(BleParse.temperature(byteArrayOf(0x07, 0x09))).isEqualTo("23.1")
        assertThat(BleParse.temperature(byteArrayOf(0xDA.toByte(), 0xFD.toByte()))).isEqualTo("-5.5")
        assertThat(BleParse.temperature(byteArrayOf(0x00, 0x80.toByte()))).isNull()
        assertThat(BleParse.humidity(byteArrayOf(0x88.toByte(), 0x13))).isEqualTo("50")
        assertThat(BleParse.battery(byteArrayOf())).isNull()
    }

    @Test fun beaconIdsRoundTripThroughFilters() {
        val uuid = UUID.fromString("f7826da6-4fa2-4e98-8024-bc5b71e0893e")
        val (data, mask) = BleParse.iBeaconFilter("ibeacon:$uuid:1:513")!!
        // الإعلان نفسه (مع قوة إرسال) يعطي المعرّف ذاته
        val advert = data.copyOf().also { it[22] = 0xC5.toByte() }
        assertThat(BleParse.beaconId(advert, null, "00:11:22:33:44:55")).isEqualTo("ibeacon:$uuid:1:513")
        assertThat(mask.last()).isEqualTo(0.toByte())

        val eddy = BleParse.eddystoneFilter("eddystone:00112233445566778899:aabbccddeeff")!!.first
        assertThat(BleParse.beaconId(null, eddy, "00:11:22:33:44:55")).isEqualTo("eddystone:00112233445566778899:aabbccddeeff")

        assertThat(BleParse.beaconId(null, null, "aa:bb:cc:dd:ee:ff")).isEqualTo("mac:AA:BB:CC:DD:EE:FF")
        assertThat(BleParse.macOf("mac:AA:BB:CC:DD:EE:FF")).isEqualTo("AA:BB:CC:DD:EE:FF")
        assertThat(BleParse.iBeaconFilter("mac:AA:BB:CC:DD:EE:FF")).isNull()
        assertThat(BleParse.eddystoneFilter("eddystone:short:id")).isNull()
    }

    @Test fun proximityHasHysteresisAndTimeout() {
        val t = ProximityTracker()
        assertThat(t.update("b", -60, 0)).isTrue()
        // ضعف بسيط بين العتبتين لا يغيّر الحالة
        assertThat(t.update("b", -80, 1_000)).isNull()
        repeat(10) { assertThat(t.update("b", -95, 2_000L + it)).isAnyOf(null, false) }
        assertThat(t.update("b", -60, 3_000)).isNull()
        repeat(10) { t.update("b", -60, 4_000L + it) }
        // الغياب الطويل يعني الابتعاد مرة واحدة
        assertThat(t.tick(4_010 + ProximityTracker.LOST_MS)).containsExactly("b")
        assertThat(t.tick(10 * ProximityTracker.LOST_MS)).isEmpty()
    }

    @Test fun connectorAddsRingsAndReads() = runBlocking {
        val tag = FakeGatt(listOf(Gatt.IMMEDIATE_ALERT, Gatt.BATTERY), mapOf(Gatt.BATTERY_LEVEL to byteArrayOf(40)))
        val ble = BleConnector { tag }
        val r = ble.add("aa:bb:cc:dd:ee:ff", "") as LinkResult.Ready
        assertThat(r.link.host).isEqualTo("AA:BB:CC:DD:EE:FF")
        assertThat(r.remotes.single().kind).isEqualTo(DeviceKind.OTHER)
        assertThat(r.remotes.single().readings).containsExactly("battery", "40")
        val p = Paired(r.link.id, BleConnector.REMOTE_ID, "Tag", DeviceKind.OTHER)
        assertThat(ble.power(r.link, null, p, true)).isEqualTo(ActionResult.Done)
        assertThat(ble.setValue(r.link, null, p, BleConnector.ATTR_ALERT, "off")).isEqualTo(ActionResult.Done)
        assertThat(tag.written.map { it.second.single().toInt() }).containsExactly(2, 0).inOrder()
        assertThat(ble.setValue(r.link, null, p, BleConnector.ATTR_ALERT, "loud")).isEqualTo(ActionResult.Failed(RunReason.UNKNOWN))
        assertThat(tag.closed).isTrue()
    }

    @Test fun connectorRejectsUnsupportedAndReportsFailures() = runBlocking {
        assertThat(BleConnector { FakeGatt(listOf(UUID.randomUUID())) }.add("AA:BB:CC:DD:EE:FF", "x")).isEqualTo(LinkResult.NoStandardServices)
        assertThat(BleConnector { throw SecurityException() }.add("AA:BB:CC:DD:EE:FF", "x")).isEqualTo(LinkResult.NeedsPermission)
        assertThat(BleConnector { throw IOException() }.add("AA:BB:CC:DD:EE:FF", "x")).isEqualTo(LinkResult.Unreachable)
        assertThat(BleConnector { error("unused") }.add("not a mac", "x")).isEqualTo(LinkResult.Invalid)
        // مستشعر بلا تنبيه: نوعه مستشعر، والرنين غير مدعوم
        val env = FakeGatt(listOf(Gatt.ENVIRONMENT), mapOf(Gatt.TEMPERATURE to byteArrayOf(0x07, 0x09), Gatt.HUMIDITY to byteArrayOf(0x88.toByte(), 0x13)))
        val ble = BleConnector { env }
        val r = ble.add("AA:BB:CC:DD:EE:01", "Room") as LinkResult.Ready
        assertThat(r.remotes.single().kind).isEqualTo(DeviceKind.SENSOR)
        assertThat(r.remotes.single().readings).containsExactly("temperature", "23.1", "humidity", "50")
        assertThat(ble.power(r.link, null, Paired(r.link.id, "ble", "Room", DeviceKind.SENSOR), true)).isEqualTo(ActionResult.Failed(RunReason.UNKNOWN))
    }
}
