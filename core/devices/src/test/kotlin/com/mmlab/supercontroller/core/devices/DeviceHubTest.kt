package com.mmlab.supercontroller.core.devices

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.mmlab.supercontroller.core.devices.ble.BleConnector
import com.mmlab.supercontroller.core.devices.ble.BleScanner
import com.mmlab.supercontroller.core.devices.ble.FakeGatt
import com.mmlab.supercontroller.core.devices.ble.Gatt
import com.mmlab.supercontroller.core.devices.ble.GattOpener
import com.mmlab.supercontroller.core.devices.hid.HidHost
import com.mmlab.supercontroller.core.devices.hid.PcConnector
import com.mmlab.supercontroller.core.devices.ir.IrConnector
import com.mmlab.supercontroller.core.devices.ir.IrDatabase
import com.mmlab.supercontroller.core.devices.ir.IrEmitter
import com.mmlab.supercontroller.core.devices.ir.IrTransmission
import com.mmlab.supercontroller.core.domain.automation.ActionResult
import com.mmlab.supercontroller.core.domain.automation.RunReason
import com.mmlab.supercontroller.core.domain.devices.DeviceKind
import com.mmlab.supercontroller.core.domain.devices.Platform
import com.mmlab.supercontroller.core.domain.devices.TvKey
import com.mmlab.supercontroller.core.domain.repo.CredentialRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** موافقة المستخدم، والغرف، والحذف مع أسراره، وعدم حفظ أي شيء قبل الموافقة. */
@RunWith(RobolectricTestRunner::class)
class DeviceHubTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val secrets = object : CredentialRepository {
        val map = mutableMapOf<String, String>()
        override suspend fun put(key: String, secret: String) {
            map[key] = secret
        }
        override suspend fun get(key: String) = map[key]
        override suspend fun remove(key: String) {
            map.remove(key)
        }
        override suspend fun removePrefix(prefix: String) {
            map.keys.removeAll { it.startsWith(prefix) }
        }
        override suspend fun clear() = map.clear()
    }
    private val io = Dispatchers.Unconfined
    private val http = LanHttp(io)

    // باعث وهمي يسجّل ما يُرسل
    private val emitter = object : IrEmitter {
        var has = true
        val sent = mutableListOf<IrTransmission>()
        override val available get() = has
        override fun transmit(t: IrTransmission) = sent.add(t)
    }

    // جهاز Bluetooth وهمي: تنبيه وبطارية
    private val gatt = GattOpener { FakeGatt(listOf(Gatt.IMMEDIATE_ALERT, Gatt.BATTERY), mapOf(Gatt.BATTERY_LEVEL to byteArrayOf(77))) }
    private val devicesStore = DevicesStore(context)
    private val hid = HidHost(context, io)
    private val ir = IrConnector(IrDatabase(context, io), emitter, devicesStore)
    private val hub = DeviceHubImpl(
        context,
        devicesStore,
        secrets,
        HueConnector(http),
        HomeAssistantConnector(http),
        RokuConnector(http),
        MqttConnector(io),
        WakeOnLanConnector(io),
        TvSetup(context, secrets, SamsungConnector(http, io), WebOsConnector(io), AndroidTvConnector(FakeIdentity, io), FireTvConnector(FakeIdentity, io)),
        PhoneConnectors(ir, BleConnector(gatt), BleScanner(context), PcConnector(hid, devicesStore), hid),
    )

    // هوية بلا Keystore (لا تُستعمل في هذه الاختبارات)
    private object FakeIdentity : com.mmlab.supercontroller.core.devices.net.RemoteIdentity {
        override val publicKey get() = error("unused")
        override fun keyManagers() = error("unused")
        override fun signRaw(data: ByteArray) = error("unused")
    }

    @Before fun grant() {
        shadowOf(ApplicationProvider.getApplicationContext<android.app.Application>()).grantPermissions(LocalNetwork.PERMISSION)
        // مخزن DataStore واحد للعملية كلها: نبدأ كل اختبار فارغًا
        runBlocking { hub.forgetAll() }
    }

    @Test fun localNetworkPermissionIsRequiredOnNewAndroid() = runBlocking {
        if (!LocalNetwork.required) return@runBlocking
        shadowOf(ApplicationProvider.getApplicationContext<android.app.Application>()).denyPermissions(LocalNetwork.PERMISSION)
        assertThat(hub.addRoku("192.168.1.20")).isEqualTo(LinkResult.NeedsPermission)
        assertThat(hub.pairHue("192.168.1.5")).isEqualTo(LinkResult.NeedsPermission)
    }

    @Test fun nothingIsSavedBeforeConfirmation() = runBlocking {
        val r = hub.addMqtt("Fan", "192.168.1.3", 0, false, "home/fan", "ON", "OFF", "user", "pw") as LinkResult.Ready
        assertThat(hub.devices.first()).isEmpty()
        // كلمة المرور محفوظة مشفّرة باسم الاتصال، لكن رفض كل الأجهزة يحذفها
        assertThat(secrets.map).containsKey(r.link.secretKey)
        hub.confirm(r.link, emptyList())
        assertThat(secrets.map).isEmpty()
        assertThat(hub.devices.first()).isEmpty()
    }

    @Test fun confirmedDevicesAreGroupedByRoomAndEditable() = runBlocking {
        val wol = hub.addWakeOnLan("PC", "AA:BB:CC:DD:EE:FF", "") as LinkResult.Ready
        hub.confirm(wol.link, wol.remotes)
        val mqtt = hub.addMqtt("Lamp", "192.168.1.3", 1883, false, "home/lamp", "1", "0", "", "") as LinkResult.Ready
        hub.confirm(mqtt.link, mqtt.remotes)
        val lamp = hub.devices.first().first { it.platform == Platform.MQTT }
        hub.rename(lamp.id, "Night lamp", "Bedroom")
        val list = hub.devices.first()
        // الأجهزة ذات الغرفة أولًا، وما بلا غرفة في الآخر
        assertThat(list.map { it.name }).containsExactly("Night lamp", "PC").inOrder()
        assertThat(list.first().room).isEqualTo("Bedroom")
        assertThat(list.last().kind).isEqualTo(DeviceKind.COMPUTER)
    }

    @Test fun removingTheLastDeviceRemovesLinkAndSecret() = runBlocking {
        val r = hub.addMqtt("Fan", "192.168.1.3", 0, false, "home/fan", "ON", "OFF", "user", "pw") as LinkResult.Ready
        hub.confirm(r.link, r.remotes)
        val id = hub.devices.first().single().id
        hub.remove(id)
        assertThat(hub.devices.first()).isEmpty()
        assertThat(secrets.map).isEmpty()
    }

    @Test fun invalidInputIsRejected() = runBlocking {
        assertThat(hub.addWakeOnLan("PC", "not-a-mac", "")).isEqualTo(LinkResult.Invalid)
        assertThat(hub.addMqtt("", "h", 0, false, "t", "", "", "", "")).isEqualTo(LinkResult.Invalid)
        assertThat(hub.addHomeAssistant("", "x")).isEqualTo(LinkResult.Invalid)
        assertThat(hub.addHomeAssistant("http://example.com", "x")).isEqualTo(LinkResult.NotAllowed)
    }

    @Test fun unknownDeviceIsUnreachable() = runBlocking {
        assertThat(hub.power("nope/1", true)).isEqualTo(ActionResult.Failed(RunReason.DEVICE_UNREACHABLE))
        assertThat(hub.runScene("nope/1")).isEqualTo(ActionResult.Failed(RunReason.DEVICE_UNREACHABLE))
    }

    @Test fun mqttRefusesPlainTextToTheInternet() = runBlocking {
        val r = hub.addMqtt("Cloud", "8.8.8.8", 1883, false, "t", "1", "0", "", "") as LinkResult.Ready
        hub.confirm(r.link, r.remotes)
        assertThat(hub.power(hub.devices.first().single().id, true)).isEqualTo(ActionResult.Failed(RunReason.URL_NOT_ALLOWED))
    }

    @Test fun infraredRemoteSendsButtonsWithoutNetwork() = runBlocking {
        // الأشعة لا تحتاج إذن الشبكة المحلية
        shadowOf(ApplicationProvider.getApplicationContext<android.app.Application>()).denyPermissions(LocalNetwork.PERMISSION)
        val remote = ir.search("samsung tv").first()
        val r = ir.add(remote.id) as LinkResult.Ready
        hub.confirm(r.link, r.remotes)
        val tv = hub.devices.first().single()
        assertThat(tv.platform).isEqualTo(Platform.IR)
        assertThat(tv.kind).isEqualTo(DeviceKind.TV)
        assertThat(hub.power(tv.id, true)).isEqualTo(ActionResult.Done)
        assertThat(hub.setValue(tv.id, TvKey.ATTRIBUTE, "VOLUME_UP")).isEqualTo(ActionResult.Done)
        assertThat(ir.buttons(tv.id)).contains("Mute")
        assertThat(hub.setValue(tv.id, IrConnector.ATTR_BUTTON, "Mute")).isEqualTo(ActionResult.Done)
        assertThat(hub.setValue(tv.id, IrConnector.ATTR_BUTTON, "No such button")).isEqualTo(ActionResult.Failed(RunReason.UNKNOWN))
        assertThat(emitter.sent).hasSize(3)
        assertThat(emitter.sent.first().frequency).isGreaterThan(30_000)
    }

    @Test fun infraredIsUnavailableWithoutEmitter() = runBlocking {
        emitter.has = false
        assertThat(ir.add(ir.search("tv").first().id)).isEqualTo(LinkResult.Unreachable)
    }

    @Test fun bluetoothDeviceShowsReadingsWithoutLocalNetwork() = runBlocking {
        val r = BleConnector(gatt).add("aa:bb:cc:dd:ee:ff", "Keys") as LinkResult.Ready
        hub.confirm(r.link, r.remotes)
        shadowOf(ApplicationProvider.getApplicationContext<android.app.Application>()).denyPermissions(LocalNetwork.PERMISSION)
        hub.refresh()
        val d = hub.devices.first().single()
        assertThat(d.platform).isEqualTo(Platform.BLE)
        assertThat(d.kind).isEqualTo(DeviceKind.OTHER)
        assertThat(d.reachable).isTrue()
        assertThat(d.readings).containsEntry("battery", "77")
    }
}
