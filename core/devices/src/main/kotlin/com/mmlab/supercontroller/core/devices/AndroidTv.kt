@file:Suppress("MagicNumber")

package com.mmlab.supercontroller.core.devices

import com.mmlab.supercontroller.core.devices.net.LanSocket
import com.mmlab.supercontroller.core.devices.net.PinnedTrust
import com.mmlab.supercontroller.core.devices.net.Proto
import com.mmlab.supercontroller.core.devices.net.RemoteIdentity
import com.mmlab.supercontroller.core.domain.automation.ActionResult
import com.mmlab.supercontroller.core.domain.automation.RunReason
import com.mmlab.supercontroller.core.domain.devices.DeviceKind
import com.mmlab.supercontroller.core.domain.devices.Platform
import com.mmlab.supercontroller.core.domain.devices.TvKey
import com.mmlab.supercontroller.core.domain.di.IoDispatcher
import java.io.IOException
import java.math.BigInteger
import java.security.MessageDigest
import java.security.interfaces.RSAPublicKey
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.SSLSocket
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * Android TV / Google TV عبر بروتوكول الريموت الرسمي (الإصدار 2) بلا تطبيق مرافق:
 * الاقتران على 6467 (رمز من 6 خانات يظهر على التلفاز)، ثم الأوامر على 6466 بشهادة العميل نفسها.
 */
@Singleton
class AndroidTvConnector @Inject constructor(private val identity: RemoteIdentity, @IoDispatcher private val io: CoroutineDispatcher) : Connector {
    override val platform = Platform.ANDROID_TV

    /** جلسة اقتران مفتوحة تنتظر الرمز الذي يكتبه المستخدم. */
    private class PendingPairing(val socket: SSLSocket, val trust: PinnedTrust)

    private val pending = mutableMapOf<String, PendingPairing>()

    /** يبدأ الاقتران فيعرض التلفاز رمزًا. true ⇒ ينتظر الرمز. */
    suspend fun startPairing(host: String): Boolean = withContext(io) {
        synchronized(pending) { pending.remove(host) }?.let { runCatching { it.socket.close() } }
        runCatching {
            val trust = PinnedTrust(null)
            val s = LanSocket.tls(host, PAIRING_PORT, trust, identity.keyManagers(), PAIR_TIMEOUT_MS)
            try {
                exchange(s, AtvMessages.pairingRequest(), AtvMessages.PAIRING_REQUEST_ACK)
                exchange(s, AtvMessages.option(), AtvMessages.PAIRING_OPTION)
                exchange(s, AtvMessages.configuration(), AtvMessages.PAIRING_CONFIGURATION_ACK)
            } catch (e: IOException) {
                s.close()
                throw e
            }
            synchronized(pending) { pending[host] = PendingPairing(s, trust) }
            true
        }.getOrDefault(false)
    }

    /** يرسل الرمز؛ يعيد بصمة شهادة التلفاز عند النجاح، أو null إن كان الرمز خطأ أو انقطع الاتصال. */
    suspend fun finishPairing(host: String, code: String): String? = withContext(io) {
        val p = synchronized(pending) { pending.remove(host) } ?: return@withContext null
        try {
            val server = p.trust.peer?.publicKey as? RSAPublicKey ?: return@withContext null
            val secret = AtvSecret.compute(identity.publicKey, server, code) ?: return@withContext null
            exchange(p.socket, AtvMessages.secret(secret), AtvMessages.PAIRING_SECRET_ACK)
            p.trust.seen
        } catch (_: IOException) {
            null
        } finally {
            runCatching { p.socket.close() }
        }
    }

    override suspend fun list(link: Link, secret: String?): List<Remote>? = withContext(io) {
        val on = runCatching { session(link) { _, started -> started } }.getOrNull() ?: return@withContext null
        listOf(Remote(TV_ID, link.name, DeviceKind.TV, on))
    }

    override suspend fun power(link: Link, secret: String?, device: Paired, on: Boolean): ActionResult = send(link, if (on) AtvKeys.WAKEUP else AtvKeys.SLEEP)

    override suspend fun setValue(link: Link, secret: String?, device: Paired, attribute: String, value: String): ActionResult {
        val key = TvKey.parse(value)?.takeIf { attribute == TvKey.ATTRIBUTE } ?: return ActionResult.Failed(RunReason.UNKNOWN)
        return send(link, AtvKeys.code(key))
    }

    private suspend fun send(link: Link, keyCode: Int): ActionResult = withContext(io) {
        try {
            session(link) { s, _ -> s.outputStream.write(Proto.frame(AtvMessages.key(keyCode))) }
            ActionResult.Done
        } catch (_: IOException) {
            ActionResult.Failed(RunReason.DEVICE_UNREACHABLE)
        }
    }

    /** جلسة ريموت: الرد على الإعداد والتفعيل، ثم [block] مع حالة التشغيل إن أرسلها التلفاز. */
    private fun <T> session(link: Link, block: (SSLSocket, Boolean?) -> T): T {
        val pin = link.extra["pin"] ?: throw IOException("not paired")
        LanSocket.tls(link.host, REMOTE_PORT, PinnedTrust(pin), identity.keyManagers()).use { s ->
            var started: Boolean? = null
            var active = false
            var rounds = 0
            while (!active && rounds++ < MAX_ROUNDS) {
                val m = Proto.parse(Proto.readFrame(s.inputStream))
                when {
                    m.has(AtvMessages.REMOTE_CONFIGURE) -> s.outputStream.write(Proto.frame(AtvMessages.configureReply()))

                    m.has(AtvMessages.REMOTE_SET_ACTIVE) -> {
                        s.outputStream.write(Proto.frame(AtvMessages.setActive()))
                        active = true
                    }

                    m.has(AtvMessages.REMOTE_PING_REQUEST) ->
                        s.outputStream.write(Proto.frame(AtvMessages.pong(m.nested(AtvMessages.REMOTE_PING_REQUEST)?.int(1) ?: 0)))

                    m.has(AtvMessages.REMOTE_START) -> started = m.nested(AtvMessages.REMOTE_START)?.int(1) == 1L
                }
            }
            if (!active) throw IOException("not activated")
            return block(s, started)
        }
    }

    private fun exchange(s: SSLSocket, message: ByteArray, expect: Int) {
        s.outputStream.write(Proto.frame(message))
        val reply = Proto.parse(Proto.readFrame(s.inputStream))
        if (reply.int(AtvMessages.STATUS) != AtvMessages.STATUS_OK || !reply.has(expect)) throw IOException("pairing refused")
    }

    companion object {
        const val PAIRING_PORT = 6467
        const val REMOTE_PORT = 6466
        const val TV_ID = "tv"
        private const val PAIR_TIMEOUT_MS = 120_000
        private const val MAX_ROUNDS = 10
    }
}

/** سر الاقتران (خالص): SHA-256 لمفتاحي العميل والتلفاز وآخر 4 خانات من الرمز؛ أول خانتين للتحقق. */
object AtvSecret {
    private const val CODE_LENGTH = 6
    private const val HEX = 16

    fun compute(client: RSAPublicKey, server: RSAPublicKey, code: String): ByteArray? {
        val c = code.trim().uppercase()
        if (c.length != CODE_LENGTH || c.any { it !in "0123456789ABCDEF" }) return null
        val digest = MessageDigest.getInstance("SHA-256").run {
            update(unsigned(client.modulus))
            update(unsigned(client.publicExponent))
            update(unsigned(server.modulus))
            update(unsigned(server.publicExponent))
            update(hex(c.substring(2)))
            digest()
        }
        return if ((digest[0].toInt() and 0xFF) == c.substring(0, 2).toInt(HEX)) digest else null
    }

    /** الأعداد بلا بايت الإشارة الزائد (كما يرمّزها التلفاز). */
    fun unsigned(n: BigInteger): ByteArray = n.toByteArray().let { if (it.size > 1 && it[0] == 0.toByte()) it.copyOfRange(1, it.size) else it }

    private fun hex(s: String) = ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(HEX).toByte() }
}

/** رسائل الاقتران والريموت (أرقام الحقول من تعريف البروتوكول المنشور). */
object AtvMessages {
    const val STATUS = 2
    const val STATUS_OK = 200L
    const val PAIRING_REQUEST_ACK = 11
    const val PAIRING_OPTION = 20
    const val PAIRING_CONFIGURATION_ACK = 31
    const val PAIRING_SECRET_ACK = 41
    const val REMOTE_CONFIGURE = 1
    const val REMOTE_SET_ACTIVE = 2
    const val REMOTE_PING_REQUEST = 8
    const val REMOTE_START = 40
    private const val PROTOCOL_VERSION = 2L
    private const val HEXADECIMAL = 3L
    private const val SYMBOLS = 6L
    private const val ROLE_INPUT = 1L
    private const val ACTIVE_FEATURES = 622L
    private const val DIRECTION_SHORT = 3L

    private fun pairing(field: Int, body: Proto.Writer) = Proto.Writer().int(1, PROTOCOL_VERSION).int(STATUS, STATUS_OK).message(field, body).toByteArray()

    private fun encoding() = Proto.Writer().int(1, HEXADECIMAL).int(2, SYMBOLS)

    fun pairingRequest() = pairing(10, Proto.Writer().string(1, "atvremote").string(2, SamsungConnector.APP_NAME))

    fun option() = pairing(PAIRING_OPTION, Proto.Writer().message(1, encoding()).int(3, ROLE_INPUT))

    fun configuration() = pairing(30, Proto.Writer().message(1, encoding()).int(2, ROLE_INPUT))

    fun secret(secret: ByteArray) = pairing(40, Proto.Writer().bytes(1, secret))

    fun configureReply(): ByteArray = Proto.Writer().message(
        REMOTE_CONFIGURE,
        Proto.Writer().int(1, ACTIVE_FEATURES).message(
            2,
            Proto.Writer().string(1, "Phone").string(2, "MMLab").int(3, 1).string(4, "1").string(5, "com.mmlab.supercontroller").string(6, "1.0.0"),
        ),
    ).toByteArray()

    fun setActive(): ByteArray = Proto.Writer().message(REMOTE_SET_ACTIVE, Proto.Writer().int(1, ACTIVE_FEATURES)).toByteArray()

    fun pong(value: Long): ByteArray = Proto.Writer().message(9, Proto.Writer().int(1, value)).toByteArray()

    fun key(code: Int): ByteArray = Proto.Writer().message(10, Proto.Writer().int(1, code.toLong()).int(2, DIRECTION_SHORT)).toByteArray()
}

/** رموز مفاتيح Android (KeyEvent)، مشتركة بين Android TV وFire TV. */
object AtvKeys {
    const val WAKEUP = 224
    const val SLEEP = 223

    fun code(key: TvKey): Int = when (key) {
        TvKey.POWER -> 26
        TvKey.HOME -> 3
        TvKey.BACK -> 4
        TvKey.UP -> 19
        TvKey.DOWN -> 20
        TvKey.LEFT -> 21
        TvKey.RIGHT -> 22
        TvKey.OK -> 23
        TvKey.PLAY_PAUSE -> 85
        TvKey.VOLUME_UP -> 24
        TvKey.VOLUME_DOWN -> 25
        TvKey.MUTE -> 164
        TvKey.CHANNEL_UP -> 166
        TvKey.CHANNEL_DOWN -> 167
    }
}
