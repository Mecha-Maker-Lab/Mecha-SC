package com.mmlab.supercontroller.core.devices

import com.mmlab.supercontroller.core.domain.automation.ActionResult
import com.mmlab.supercontroller.core.domain.automation.RunReason
import com.mmlab.supercontroller.core.domain.automation.UrlPolicy
import com.mmlab.supercontroller.core.domain.devices.DeviceKind
import com.mmlab.supercontroller.core.domain.devices.Platform
import com.mmlab.supercontroller.core.domain.di.IoDispatcher
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import javax.inject.Inject
import javax.net.ssl.SSLSocketFactory
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * MQTT: كل جهاز زر يرسل رسالة إلى موضوع (topic) على وسيط المستخدم.
 * link.host = الوسيط، link.port = المنفذ، extra: topic وonPayload وoffPayload وuser وtls.
 * السر = كلمة مرور الوسيط (إن وُجدت). اتصال بلا TLS مسموح للعناوين المحلية فقط.
 */
class MqttConnector @Inject constructor(@IoDispatcher private val io: CoroutineDispatcher) : Connector {
    override val platform = Platform.MQTT

    override suspend fun list(link: Link, secret: String?): List<Remote> =
        listOf(Remote(BUTTON_ID, link.name, DeviceKind.valueOf(link.extra["kind"] ?: DeviceKind.SWITCH.name)))

    override suspend fun power(link: Link, secret: String?, device: Paired, on: Boolean): ActionResult {
        val topic = link.extra["topic"].orEmpty()
        val payload = link.extra[if (on) "onPayload" else "offPayload"].orEmpty()
        if (topic.isBlank()) return ActionResult.Failed(RunReason.UNKNOWN)
        return publish(link, secret, topic, payload)
    }

    /** إرسال رسالة واحدة (QoS 0) ثم قطع الاتصال. */
    suspend fun publish(link: Link, secret: String?, topic: String, payload: String): ActionResult = withContext(io) {
        val tls = link.extra["tls"] == "true"
        val addresses = runCatching { InetAddress.getAllByName(link.host) }.getOrNull() ?: return@withContext ActionResult.Failed(RunReason.DEVICE_UNREACHABLE)
        if (!tls && !addresses.all { UrlPolicy.isLocalAddress(it.address) }) return@withContext ActionResult.Failed(RunReason.URL_NOT_ALLOWED)
        val port = link.port.takeIf { it > 0 } ?: if (tls) TLS_PORT else PLAIN_PORT
        runCatching {
            val raw = Socket().apply { connect(InetSocketAddress(addresses.first(), port), TIMEOUT_MS) }
            val socket = if (tls) SSLSocketFactory.getDefault().let { (it as SSLSocketFactory).createSocket(raw, link.host, port, true) } else raw
            socket.use { s ->
                s.soTimeout = TIMEOUT_MS
                val out = s.getOutputStream()
                out.write(MqttPackets.connect("sc-${System.nanoTime()}", link.extra["user"], secret))
                out.flush()
                val code = MqttPackets.readConnAck(DataInputStream(s.getInputStream()))
                if (code !=
                    0
                ) {
                    return@runCatching ActionResult.Failed(
                        if (code == BAD_AUTH ||
                            code == NOT_AUTHORIZED
                        ) {
                            RunReason.PERMISSION_MISSING
                        } else {
                            RunReason.NETWORK
                        },
                    )
                }
                out.write(MqttPackets.publish(topic, payload.toByteArray(), retain = link.extra["retain"] == "true"))
                out.write(MqttPackets.DISCONNECT)
                out.flush()
                ActionResult.Done
            }
        }.getOrElse { ActionResult.Failed(RunReason.DEVICE_UNREACHABLE) }
    }

    private companion object {
        const val PLAIN_PORT = 1883
        const val TLS_PORT = 8883
        const val TIMEOUT_MS = 6_000
        const val BAD_AUTH = 4
        const val NOT_AUTHORIZED = 5
        const val BUTTON_ID = "button"
    }
}

/** ترميز حزم MQTT 3.1.1 (دوال خالصة تُختبر بالبايت). */
object MqttPackets {
    private const val CONNECT = 0x10
    private const val CONNACK = 0x20
    private const val PUBLISH = 0x30
    private const val LEVEL_311 = 4
    private const val CLEAN_SESSION = 0x02
    private const val HAS_PASSWORD = 0x40
    private const val HAS_USER = 0x80
    private const val KEEP_ALIVE = 30
    private const val BYTE = 0xFF
    private const val SEVEN_BITS = 0x7F
    private const val CONTINUE = 0x80
    private const val SHIFT = 8
    private const val SEVEN = 7

    val DISCONNECT = byteArrayOf(0xE0.toByte(), 0)

    fun remainingLength(n: Int): ByteArray {
        val out = ByteArrayOutputStream()
        var x = n
        do {
            var b = x and SEVEN_BITS
            x = x shr SEVEN
            if (x > 0) b = b or CONTINUE
            out.write(b)
        } while (x > 0)
        return out.toByteArray()
    }

    private fun str(s: String): ByteArray {
        val b = s.toByteArray()
        return byteArrayOf((b.size shr SHIFT and BYTE).toByte(), (b.size and BYTE).toByte()) + b
    }

    private fun packet(type: Int, body: ByteArray) = byteArrayOf(type.toByte()) + remainingLength(body.size) + body

    fun connect(clientId: String, user: String?, password: String?): ByteArray {
        var flags = CLEAN_SESSION
        if (!user.isNullOrEmpty()) flags = flags or HAS_USER
        if (!user.isNullOrEmpty() && !password.isNullOrEmpty()) flags = flags or HAS_PASSWORD
        var body = str("MQTT") + byteArrayOf(LEVEL_311.toByte(), flags.toByte(), 0, KEEP_ALIVE.toByte()) + str(clientId)
        if (flags and HAS_USER != 0) body += str(user!!)
        if (flags and HAS_PASSWORD != 0) body += str(password!!)
        return packet(CONNECT, body)
    }

    fun publish(topic: String, payload: ByteArray, retain: Boolean = false): ByteArray = packet(PUBLISH or (if (retain) 1 else 0), str(topic) + payload)

    /** يقرأ CONNACK ويعيد رمز القبول (0 = مقبول)، أو -1 إن لم يكن الرد CONNACK. */
    fun readConnAck(input: DataInputStream): Int {
        val type = input.readUnsignedByte()
        val len = input.readUnsignedByte()
        if (type != CONNACK || len != 2) return -1
        input.readUnsignedByte()
        return input.readUnsignedByte()
    }
}
