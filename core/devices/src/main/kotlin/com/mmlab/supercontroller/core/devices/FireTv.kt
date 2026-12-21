@file:Suppress("MagicNumber")

package com.mmlab.supercontroller.core.devices

import com.mmlab.supercontroller.core.devices.net.LanSocket
import com.mmlab.supercontroller.core.devices.net.RemoteIdentity
import com.mmlab.supercontroller.core.domain.automation.ActionResult
import com.mmlab.supercontroller.core.domain.automation.RunReason
import com.mmlab.supercontroller.core.domain.devices.DeviceKind
import com.mmlab.supercontroller.core.domain.devices.Platform
import com.mmlab.supercontroller.core.domain.devices.TvKey
import com.mmlab.supercontroller.core.domain.di.IoDispatcher
import java.io.DataInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.interfaces.RSAPublicKey
import java.util.Base64
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * Fire TV عبر ADB على الشبكة (المنفذ 5555) بلا تطبيق مرافق. يفعّل المستخدم «تصحيح ADB» من خيارات المطوّر،
 * ويوافق مرة واحدة على مفتاح التطبيق على شاشة التلفاز. نرسل فقط أوامر «input keyevent» بأرقام ثابتة.
 */
class FireTvConnector @Inject constructor(private val identity: RemoteIdentity, @IoDispatcher private val io: CoroutineDispatcher) : Connector {
    override val platform = Platform.FIRE_TV

    /** اتصال أول ينتظر موافقة المستخدم على التلفاز (حتى 60 ثانية). */
    suspend fun pair(host: String): Boolean = withContext(io) { runCatching { connect(host, PAIR_TIMEOUT_MS).close() }.isSuccess }

    override suspend fun list(link: Link, secret: String?): List<Remote>? = withContext(io) {
        val reachable = runCatching { connect(link.host, LanSocket.READ_TIMEOUT_MS).close() }.isSuccess
        if (!reachable) null else listOf(Remote(TV_ID, link.name, DeviceKind.TV))
    }

    override suspend fun power(link: Link, secret: String?, device: Paired, on: Boolean): ActionResult =
        keyEvent(link, if (on) AtvKeys.WAKEUP else AtvKeys.SLEEP)

    override suspend fun setValue(link: Link, secret: String?, device: Paired, attribute: String, value: String): ActionResult {
        val key = TvKey.parse(value)?.takeIf { attribute == TvKey.ATTRIBUTE } ?: return ActionResult.Failed(RunReason.UNKNOWN)
        return keyEvent(link, AtvKeys.code(key))
    }

    private suspend fun keyEvent(link: Link, code: Int): ActionResult = withContext(io) {
        try {
            connect(link.host, LanSocket.READ_TIMEOUT_MS).use { it.shell("input keyevent $code") }
            ActionResult.Done
        } catch (_: IOException) {
            ActionResult.Failed(RunReason.DEVICE_UNREACHABLE)
        }
    }

    private fun connect(host: String, timeout: Int): AdbSession {
        val socket = LanSocket.plain(host, PORT, timeout)
        return try {
            AdbSession(socket.getInputStream(), socket.getOutputStream(), identity) { socket.close() }.also { it.handshake() }
        } catch (e: IOException) {
            socket.close()
            throw e
        }
    }

    companion object {
        const val PORT = 5555
        const val TV_ID = "tv"
        private const val PAIR_TIMEOUT_MS = 60_000
    }
}

/** جلسة ADB دنيا: الاتصال والمصادقة بالمفتاح، ثم أمر shell واحد وانتظار انتهائه. */
class AdbSession(input: InputStream, private val output: OutputStream, private val identity: RemoteIdentity, private val onClose: () -> Unit) :
    java.io.Closeable {
    private val input = DataInputStream(input)

    fun handshake() {
        write(AdbWire.message(AdbWire.CNXN, AdbWire.VERSION, AdbWire.MAX_DATA, "host::\u0000".toByteArray()))
        var signed = false
        while (true) {
            val m = read()
            when {
                m.command == AdbWire.CNXN -> return

                m.command == AdbWire.AUTH && m.arg0 == AdbWire.AUTH_TOKEN && !signed -> {
                    signed = true
                    write(AdbWire.message(AdbWire.AUTH, AdbWire.AUTH_SIGNATURE, 0, identity.signRaw(AdbWire.SHA1_DIGEST_INFO + m.data)))
                }

                // المفتاح غير معروف للتلفاز: نرسله ليوافق عليه المستخدم على الشاشة
                m.command == AdbWire.AUTH && m.arg0 == AdbWire.AUTH_TOKEN ->
                    write(AdbWire.message(AdbWire.AUTH, AdbWire.AUTH_RSAPUBLICKEY, 0, AdbWire.publicKey(identity.publicKey, "SuperController")))

                else -> throw IOException("unexpected adb message")
            }
        }
    }

    fun shell(command: String) {
        write(AdbWire.message(AdbWire.OPEN, LOCAL_ID, 0, "shell:$command\u0000".toByteArray()))
        while (true) {
            val m = read()
            when (m.command) {
                AdbWire.OKAY -> Unit

                AdbWire.WRTE -> write(AdbWire.message(AdbWire.OKAY, LOCAL_ID, m.arg0, ByteArray(0)))

                AdbWire.CLSE -> {
                    write(AdbWire.message(AdbWire.CLSE, LOCAL_ID, m.arg0, ByteArray(0)))
                    return
                }

                else -> throw IOException("unexpected adb message")
            }
        }
    }

    private fun write(bytes: ByteArray) {
        output.write(bytes)
        output.flush()
    }

    private fun read(): AdbWire.Message {
        val header = ByteArray(AdbWire.HEADER).also { input.readFully(it) }
        val m = AdbWire.header(header)
        if (m.length < 0 || m.length > AdbWire.MAX_DATA) throw IOException("bad adb length")
        return m.copy(data = ByteArray(m.length).also { input.readFully(it) })
    }

    override fun close() = onClose()

    private companion object {
        const val LOCAL_ID = 1
    }
}

/** ترميز رسائل ADB ومفتاحه العام (خالص، يُختبر وحده). */
object AdbWire {
    const val CNXN = 0x4e584e43
    const val AUTH = 0x48545541
    const val OPEN = 0x4e45504f
    const val OKAY = 0x59414b4f
    const val CLSE = 0x45534c43
    const val WRTE = 0x45545257
    const val VERSION = 0x01000000
    const val MAX_DATA = 256 * 1024
    const val HEADER = 24
    const val AUTH_TOKEN = 1
    const val AUTH_SIGNATURE = 2
    const val AUTH_RSAPUBLICKEY = 3
    private const val KEY_WORDS = 64
    private const val WORD_BITS = 32

    /** بادئة DigestInfo لـ SHA-1: ADB يوقّع رمزه كأنه بصمة SHA-1 جاهزة. */
    val SHA1_DIGEST_INFO = byteArrayOf(
        0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e, 0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14,
    )

    data class Message(val command: Int, val arg0: Int, val arg1: Int, val length: Int, val data: ByteArray = ByteArray(0)) {
        override fun equals(other: Any?) =
            other is Message && command == other.command && arg0 == other.arg0 && arg1 == other.arg1 && data.contentEquals(other.data)
        override fun hashCode() = command
    }

    fun message(command: Int, arg0: Int, arg1: Int, data: ByteArray): ByteArray = ByteBuffer.allocate(HEADER + data.size).order(ByteOrder.LITTLE_ENDIAN).apply {
        putInt(command)
        putInt(arg0)
        putInt(arg1)
        putInt(data.size)
        putInt(data.sumOf { it.toInt() and 0xFF })
        putInt(command.inv())
        put(data)
    }.array()

    fun header(bytes: ByteArray): Message {
        val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val m = Message(b.int, b.int, b.int, b.int)
        b.int
        if (b.int != m.command.inv()) throw IOException("bad adb magic")
        return m
    }

    /** المفتاح العام بصيغة ADB: عدد الكلمات، n0inv، المعامل وrr بترتيب صغير، ثم الأس؛ base64 ثم الاسم. */
    fun publicKey(key: RSAPublicKey, name: String): ByteArray {
        val n = key.modulus
        val r32 = BigInteger.ONE.shiftLeft(WORD_BITS)
        val n0inv = r32.subtract(n.mod(r32).modInverse(r32)).toInt()
        val rr = BigInteger.ONE.shiftLeft(KEY_WORDS * WORD_BITS * 2).mod(n)
        val b = ByteBuffer.allocate(4 + 4 + KEY_WORDS * 4 * 2 + 4).order(ByteOrder.LITTLE_ENDIAN)
        b.putInt(KEY_WORDS)
        b.putInt(n0inv)
        words(n).forEach { b.putInt(it) }
        words(rr).forEach { b.putInt(it) }
        b.putInt(key.publicExponent.toInt())
        return (Base64.getEncoder().encodeToString(b.array()) + " $name\u0000").toByteArray()
    }

    private fun words(v: BigInteger): IntArray {
        val mask = BigInteger.ONE.shiftLeft(WORD_BITS).subtract(BigInteger.ONE)
        return IntArray(KEY_WORDS) { v.shiftRight(it * WORD_BITS).and(mask).toLong().toInt() }
    }
}
