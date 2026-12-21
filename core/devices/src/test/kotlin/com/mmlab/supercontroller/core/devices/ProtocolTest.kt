package com.mmlab.supercontroller.core.devices

import com.google.common.truth.Truth.assertThat
import com.mmlab.supercontroller.core.domain.devices.DeviceKind
import com.mmlab.supercontroller.core.domain.devices.Platform
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import org.junit.Test

/** تحليل ردود المنصات وترميز الحزم، دون شبكة. */
class ProtocolTest {
    @Test fun huePairing() {
        assertThat(HueParse.pairing("""[{"success":{"username":"abc123"}}]""")).isEqualTo(PairOutcome.Paired("abc123"))
        val notPressed = """[{"error":{"type":101,"address":"","description":"link button not pressed"}}]"""
        assertThat(HueParse.pairing(notPressed)).isEqualTo(PairOutcome.PressButton)
        assertThat(HueParse.pairing("not json")).isEqualTo(PairOutcome.Unreachable)
    }

    @Test fun hueLightsWithRooms() {
        val lights = """{"1":{"name":"Desk","type":"Extended color light","state":{"on":true}},""" +
            """"2":{"name":"Kettle","type":"On/Off plug-in unit","state":{"on":false}}}"""
        val groups = """{"1":{"name":"Office","type":"Room","lights":["1"]},"2":{"name":"All","type":"LightGroup","lights":["1","2"]}}"""
        assertThat(HueParse.lights(lights, groups)).containsExactly(
            Remote("1", "Desk", DeviceKind.LIGHT, true, "Office"),
            Remote("2", "Kettle", DeviceKind.PLUG, false, ""),
        )
        assertThat(HueParse.lights("[]", null)).isNull()
        assertThat(HueParse.scenes("""{"abc":{"name":"Relax"}}""")).containsExactly(Remote("abc", "Relax", DeviceKind.OTHER))
    }

    @Test fun homeAssistantEntities() {
        val states = """[
            {"entity_id":"light.kitchen","state":"on","attributes":{"friendly_name":"Kitchen"}},
            {"entity_id":"lock.door","state":"unlocked","attributes":{}},
            {"entity_id":"sensor.temp","state":"21","attributes":{}},
            {"entity_id":"climate.ac","state":"cool","attributes":{"friendly_name":"AC"}},
            {"entity_id":"scene.movie","state":"scening","attributes":{"friendly_name":"Movie"}}
        ]"""
        assertThat(HaParse.entities(states)).containsExactly(
            Remote("light.kitchen", "Kitchen", DeviceKind.LIGHT, true),
            Remote("lock.door", "lock.door", DeviceKind.LOCK, false),
            Remote("climate.ac", "AC", DeviceKind.AC, true),
        )
        assertThat(HaParse.scenes(states)).containsExactly(Remote("scene.movie", "Movie", DeviceKind.OTHER))
    }

    @Test fun rokuInfo() {
        val xml = "<device-info><user-device-name>Living TV</user-device-name><power-mode>DisplayOff</power-mode></device-info>"
        assertThat(RokuParse.info(xml)).isEqualTo(RokuParse.Info("Living TV", false))
        assertThat(RokuParse.info("<x/>")).isEqualTo(RokuParse.Info(null, null))
    }

    @Test fun wakeOnLanPacket() {
        val p = WakeOnLanPacket.build("aa:bb:cc:dd:ee:ff")!!
        assertThat(p.size).isEqualTo(102)
        assertThat(p.take(6).all { it == 0xFF.toByte() }).isTrue()
        assertThat(p.copyOfRange(6, 12).toList()).isEqualTo(p.copyOfRange(96, 102).toList())
        assertThat(p[6]).isEqualTo(0xAA.toByte())
        assertThat(WakeOnLanPacket.parseMac("AA-BB-CC-DD-EE-FF")).isNotNull()
        listOf("", "aa:bb:cc", "zz:bb:cc:dd:ee:ff", "aaa:bb:cc:dd:ee:ff").forEach { assertThat(WakeOnLanPacket.parseMac(it)).isNull() }
    }

    @Test fun mqttRemainingLength() {
        assertThat(MqttPackets.remainingLength(0).toList()).containsExactly(0.toByte())
        assertThat(MqttPackets.remainingLength(127).toList()).containsExactly(0x7F.toByte())
        assertThat(MqttPackets.remainingLength(128).toList()).containsExactly(0x80.toByte(), 0x01.toByte()).inOrder()
        assertThat(MqttPackets.remainingLength(16_383).toList()).containsExactly(0xFF.toByte(), 0x7F.toByte()).inOrder()
    }

    @Test fun mqttConnectAndPublishBytes() {
        val c = MqttPackets.connect("id", "u", "p")
        // ترويسة ثابتة 0x10، ثم "MQTT" بطول 4، المستوى 4، الأعلام: جلسة نظيفة + مستخدم + كلمة مرور
        assertThat(c[0]).isEqualTo(0x10.toByte())
        assertThat(c.copyOfRange(2, 8).decodeToString()).isEqualTo("\u0000\u0004MQTT")
        assertThat(c[8]).isEqualTo(4.toByte())
        assertThat(c[9]).isEqualTo(0xC2.toByte())
        assertThat(c[1].toInt()).isEqualTo(c.size - 2)
        // بلا مستخدم: لا تُرسل كلمة المرور أيضًا
        assertThat(MqttPackets.connect("id", null, "p")[9]).isEqualTo(0x02.toByte())
        val p = MqttPackets.publish("a/b", "ON".toByteArray())
        val expected = byteArrayOf(0x30, 7, 0, 3) + "a/bON".toByteArray()
        assertThat(p.toList()).isEqualTo(expected.toList())
        assertThat(MqttPackets.publish("t", byteArrayOf(), retain = true)[0]).isEqualTo(0x31.toByte())
    }

    @Test fun mqttConnAck() {
        fun ack(vararg b: Int) = MqttPackets.readConnAck(DataInputStream(ByteArrayInputStream(b.map { it.toByte() }.toByteArray())))
        assertThat(ack(0x20, 2, 0, 0)).isEqualTo(0)
        assertThat(ack(0x20, 2, 0, 5)).isEqualTo(5)
        assertThat(ack(0x30, 2, 0, 0)).isEqualTo(-1)
    }

    @Test fun ssdpIdentifiesRokuAndHue() {
        val roku = "HTTP/1.1 200 OK\r\nST: roku:ecp\r\nLOCATION: http://192.168.1.20:8060/\r\nUSN: uuid:roku:ecp:X\r\n\r\n"
        assertThat(SsdpParse.parse(roku, "192.168.1.20")).isEqualTo(Found(Platform.ROKU, "Roku", "192.168.1.20", 8060))
        val hue = "HTTP/1.1 200 OK\r\nSERVER: Hue/1.0 UPnP/1.0 IpBridge/1.60.0\r\nLOCATION: http://192.168.1.5:80/description.xml\r\n\r\n"
        assertThat(SsdpParse.parse(hue, "192.168.1.5")).isEqualTo(Found(Platform.HUE, "Hue Bridge", "192.168.1.5"))
        assertThat(SsdpParse.parse("HTTP/1.1 200 OK\r\nST: upnp:rootdevice\r\n\r\n", "192.168.1.9")).isNull()
    }

    @Test fun ipv6HostsAreBracketed() {
        assertThat(hostUrl("fe80::1", 8060)).isEqualTo("http://[fe80::1]:8060")
        assertThat(hostUrl("192.168.1.2")).isEqualTo("http://192.168.1.2")
    }
}
