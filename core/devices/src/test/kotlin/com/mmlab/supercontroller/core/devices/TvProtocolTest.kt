package com.mmlab.supercontroller.core.devices

import com.google.common.truth.Truth.assertThat
import com.mmlab.supercontroller.core.devices.net.Proto
import com.mmlab.supercontroller.core.devices.net.WebSocket
import com.mmlab.supercontroller.core.domain.devices.Platform
import com.mmlab.supercontroller.core.domain.devices.TvKey
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.IOException
import java.math.BigInteger
import java.net.ServerSocket
import java.net.Socket
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.interfaces.RSAPublicKey
import java.util.Base64
import kotlin.concurrent.thread
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertThrows
import org.junit.Test

/** بروتوكولات التلفاز دون تلفاز حقيقي: WebSocket على مقبس محلي، وترميز Protobuf وADB، وتحليل الرسائل. */
class TvProtocolTest {
    // ——— WebSocket ———

    @Test fun webSocketHandshakePingAndMaskedFrames() {
        ServerSocket(0).use { server ->
            var fromClient: String? = null
            var pong = false
            val tv = thread {
                server.accept().use { s ->
                    val input = DataInputStream(s.getInputStream())
                    val headers = generateSequence { readLine(input) }.takeWhile { it.isNotEmpty() }.toList()
                    val key = headers.first { it.startsWith("Sec-WebSocket-Key:") }.substringAfter(':').trim()
                    val out = s.getOutputStream()
                    out.write(
                        "HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: ${WebSocket.acceptFor(
                            key,
                        )}\r\n\r\n".toByteArray(),
                    )
                    // ping ثم نص مجزأ إلى إطارين
                    out.write(byteArrayOf(0x89.toByte(), 1, 'p'.code.toByte()))
                    out.write(byteArrayOf(0x01, 3) + "hel".toByteArray())
                    out.write(byteArrayOf(0x80.toByte(), 2) + "lo".toByteArray())
                    out.flush()
                    val p = readClientFrame(input)
                    pong = p.first == 0xA && p.second.contentEquals("p".toByteArray())
                    val t = readClientFrame(input)
                    fromClient = String(t.second)
                }
            }
            Socket("127.0.0.1", server.localPort).use { socket ->
                val ws = WebSocket.handshake(socket, "127.0.0.1", server.localPort, "/")
                assertThat(ws.receiveText()).isEqualTo("hello")
                ws.sendText("hi")
                tv.join(5_000)
            }
            assertThat(pong).isTrue()
            assertThat(fromClient).isEqualTo("hi")
        }
    }

    @Test fun webSocketRejectsWrongAccept() {
        ServerSocket(0).use { server ->
            val tv = thread {
                server.accept().use { s ->
                    val input = DataInputStream(s.getInputStream())
                    generateSequence { readLine(input) }.takeWhile { it.isNotEmpty() }.toList()
                    s.getOutputStream().write("HTTP/1.1 101 OK\r\nSec-WebSocket-Accept: wrong\r\n\r\n".toByteArray())
                    s.getOutputStream().flush()
                }
            }
            Socket("127.0.0.1", server.localPort).use { socket ->
                assertThrows(IOException::class.java) { WebSocket.handshake(socket, "127.0.0.1", server.localPort, "/") }
            }
            tv.join(5_000)
        }
    }

    @Test fun webSocketAcceptMatchesRfcExample() {
        assertThat(WebSocket.acceptFor("dGhlIHNhbXBsZSBub25jZQ==")).isEqualTo("s3pPLMBiTxaQ9kYGzzhZRbK+xOo=")
    }

    // ——— Protobuf ———

    @Test fun protoVarintAndRoundTrip() {
        assertThat(Proto.varint(300)).isEqualTo(byteArrayOf(0xAC.toByte(), 0x02))
        val bytes = Proto.Writer().int(1, 2).string(2, "tv").message(10, Proto.Writer().int(1, 622)).toByteArray()
        val m = Proto.parse(bytes)
        assertThat(m.int(1)).isEqualTo(2L)
        assertThat(String(m.bytes(2)!!)).isEqualTo("tv")
        assertThat(m.nested(10)?.int(1)).isEqualTo(622L)
        assertThat(m.has(3)).isFalse()
        assertThat(Proto.readFrame(ByteArrayInputStream(Proto.frame(bytes)))).isEqualTo(bytes)
    }

    @Test fun androidTvKeyMessage() {
        val m = Proto.parse(AtvMessages.key(AtvKeys.code(TvKey.VOLUME_UP)))
        assertThat(m.nested(10)?.int(1)).isEqualTo(24L)
        assertThat(m.nested(10)?.int(2)).isEqualTo(3L)
        val req = Proto.parse(AtvMessages.pairingRequest())
        assertThat(req.int(AtvMessages.STATUS)).isEqualTo(AtvMessages.STATUS_OK)
        assertThat(String(req.nested(10)!!.bytes(1)!!)).isEqualTo("atvremote")
    }

    // ——— سر اقتران Android TV ———

    @Test fun androidTvSecretChecksFirstByte() {
        val client = rsa()
        val server = rsa()
        val digest = MessageDigest.getInstance("SHA-256").run {
            listOf(client.modulus, client.publicExponent, server.modulus, server.publicExponent).forEach { update(AtvSecret.unsigned(it)) }
            update(byteArrayOf(0xAB.toByte(), 0xCD.toByte()))
            digest()
        }
        val good = "%02X".format(digest[0].toInt() and 0xFF) + "abcd"
        val bad = "%02X".format((digest[0].toInt() + 1) and 0xFF) + "ABCD"
        assertThat(AtvSecret.compute(client, server, good)).isEqualTo(digest)
        assertThat(AtvSecret.compute(client, server, bad)).isNull()
        assertThat(AtvSecret.compute(client, server, "12345")).isNull()
        assertThat(AtvSecret.compute(client, server, "12345G")).isNull()
        assertThat(AtvSecret.unsigned(BigInteger("255"))).isEqualTo(byteArrayOf(0xFF.toByte()))
    }

    // ——— ADB (Fire TV) ———

    @Test fun adbMessageHeaderAndChecksum() {
        val bytes = AdbWire.message(AdbWire.OPEN, 1, 0, "shell:x\u0000".toByteArray())
        val m = AdbWire.header(bytes.copyOf(AdbWire.HEADER))
        assertThat(m.command).isEqualTo(AdbWire.OPEN)
        assertThat(m.length).isEqualTo(8)
        val sum = java.nio.ByteBuffer.wrap(bytes, 16, 4).order(java.nio.ByteOrder.LITTLE_ENDIAN).int
        assertThat(sum).isEqualTo("shell:x\u0000".toByteArray().sumOf { it.toInt() and 0xFF })
        val broken = bytes.copyOf(AdbWire.HEADER).also { it[20] = 0 }
        assertThrows(IOException::class.java) { AdbWire.header(broken) }
    }

    @Test fun adbPublicKeyFormat() {
        val key = rsa()
        val text = String(AdbWire.publicKey(key, "SuperController")).trimEnd('\u0000')
        assertThat(text).endsWith(" SuperController")
        val raw = Base64.getDecoder().decode(text.substringBefore(' '))
        assertThat(raw.size).isEqualTo(524)
        val b = java.nio.ByteBuffer.wrap(raw).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        assertThat(b.int).isEqualTo(64)
        val n0inv = b.int.toLong() and 0xFFFFFFFFL
        val n0 = key.modulus.mod(BigInteger.ONE.shiftLeft(32)).toLong()
        // n0inv = -1/n0 (mod 2^32)
        assertThat((n0inv * n0 + 1) and 0xFFFFFFFFL).isEqualTo(0L)
        b.position(4 + 4 + 64 * 4 * 2)
        assertThat(b.int).isEqualTo(65537)
    }

    // ——— Samsung ———

    @Test fun samsungMessages() {
        assertThat(SamsungParse.token("""{"event":"ms.channel.connect","data":{"token":"123"}}""")).isEqualTo("123")
        assertThat(SamsungParse.token("""{"event":"ms.channel.unauthorized"}""")).isNull()
        assertThat(SamsungParse.token(null)).isNull()
        assertThat(
            SamsungParse.info("""{"device":{"name":"Living TV","wifiMac":"AA:BB:CC:DD:EE:FF"}}"""),
        ).isEqualTo(SamsungParse.Info("Living TV", "AA:BB:CC:DD:EE:FF"))
        val cmd = kotlinx.serialization.json.Json.parseToJsonElement(SamsungParse.keyCommand(TvKey.VOLUME_UP)).jsonObject
        assertThat((cmd["params"] as JsonObject)["DataOfCmd"]).isEqualTo(JsonPrimitive("KEY_VOLUP"))
    }

    // ——— LG webOS ———

    @Test fun webOsMessages() {
        assertThat(WebOsParse.registration("""{"type":"registered","id":"reg0","payload":{"client-key":"k1"}}""")).isEqualTo(WebOsParse.Reg.Registered("k1"))
        assertThat(WebOsParse.registration("""{"type":"response","id":"reg0","payload":{"pairingType":"PROMPT"}}""")).isEqualTo(WebOsParse.Reg.Waiting)
        assertThat(WebOsParse.registration("""{"type":"error","id":"reg0","error":"403 cancelled"}""")).isEqualTo(WebOsParse.Reg.Rejected)
        assertThat(WebOsParse.register("k1")).contains("\"client-key\":\"k1\"")
        assertThat(WebOsParse.response("""{"type":"response","id":"a","payload":{"mute":true}}""", "b")).isNull()
        assertThat(WebOsParse.muted(WebOsParse.response("""{"type":"response","id":"a","payload":{"mute":true}}""", "a")!!)).isTrue()
        assertThrows(IOException::class.java) { WebOsParse.response("""{"type":"error","id":"a"}""", "a") }
        val info = kotlinx.serialization.json.Json.parseToJsonElement(
            """{"wifiInfo":{"macAddress":"aa:bb:cc:dd:ee:ff"},"wiredInfo":{"macAddress":""}}""",
        ).jsonObject
        assertThat(WebOsParse.mac(info)).isEqualTo("aa:bb:cc:dd:ee:ff")
        assertThat(WebOsParse.button(TvKey.OK)).isEqualTo("ENTER")
    }

    // ——— الاكتشاف ———

    @Test fun ssdpFindsTvs() {
        val samsung = "HTTP/1.1 200 OK\r\nST: urn:samsung.com:device:RemoteControlReceiver:1\r\nLOCATION: http://192.168.1.20:7676/rcr/\r\n"
        assertThat(SsdpParse.parse(samsung, "192.168.1.20")?.platform).isEqualTo(Platform.SAMSUNG_TV)
        val lg = "HTTP/1.1 200 OK\r\nST: urn:lge-com:service:webos-second-screen:1\r\nLOCATION: http://192.168.1.30:1754/\r\n"
        assertThat(SsdpParse.parse(lg, "192.168.1.30")).isEqualTo(Found(Platform.LG_WEBOS, "LG TV", "192.168.1.30"))
    }

    @Test fun tvKeysParseAndMapToDistinctAndroidCodes() {
        assertThat(TvKey.parse("volume_up")).isEqualTo(TvKey.VOLUME_UP)
        assertThat(TvKey.parse("nope")).isNull()
        assertThat(TvKey.entries.map(AtvKeys::code).toSet()).hasSize(TvKey.entries.size)
    }

    private fun rsa(): RSAPublicKey = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair().public as RSAPublicKey

    private fun readLine(input: DataInputStream): String {
        val sb = StringBuilder()
        while (true) {
            val c = input.read()
            if (c < 0 || c == '\n'.code) return sb.toString().trimEnd('\r')
            sb.append(c.toChar())
        }
    }

    /** إطار من العميل: يجب أن يكون مقنّعًا. */
    private fun readClientFrame(input: DataInputStream): Pair<Int, ByteArray> {
        val b0 = input.readUnsignedByte()
        val b1 = input.readUnsignedByte()
        check(b1 and 0x80 != 0) { "client frame must be masked" }
        val mask = ByteArray(4).also { input.readFully(it) }
        val data = ByteArray(b1 and 0x7F).also { input.readFully(it) }
        return (b0 and 0x0F) to ByteArray(data.size) { (data[it].toInt() xor mask[it % 4].toInt()).toByte() }
    }
}
