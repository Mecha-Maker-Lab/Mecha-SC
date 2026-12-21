package com.mmlab.supercontroller.core.devices.net

import com.mmlab.supercontroller.core.domain.automation.UrlPolicy
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest
import java.security.cert.X509Certificate
import javax.net.ssl.KeyManager
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509TrustManager

/** العنوان ليس على الشبكة المحلية: لا نتصل به أبدًا. */
class NotLocalException : IOException("not a local address")

/** الشهادة تغيّرت عن المحفوظة عند الاقتران: نرفض الاتصال (احتمال انتحال). */
class PinMismatchException : IOException("certificate changed")

/**
 * الثقة عند أول استخدام (TOFU): أجهزة التلفاز تستخدم شهادات موقّعة ذاتيًا بلا اسم مضيف، فلا تمر بالتحقق العادي.
 * عند الاقتران نحفظ بصمة SHA-256 لشهادة الجهاز، وبعدها لا نقبل إلا الشهادة نفسها.
 */
class PinnedTrust(private val expected: String?) : X509TrustManager {
    /** بصمة الشهادة التي قدّمها الجهاز في هذا الاتصال. */
    var seen: String? = null
        private set

    /** شهادة الجهاز نفسها (يحتاجها اقتران Android TV). */
    var peer: X509Certificate? = null
        private set

    override fun checkServerTrusted(chain: Array<out X509Certificate>, authType: String?) {
        val leaf = chain.firstOrNull() ?: throw PinMismatchException()
        val fp = fingerprint(leaf)
        if (expected != null && expected != fp) throw PinMismatchException()
        seen = fp
        peer = leaf
    }

    override fun checkClientTrusted(chain: Array<out X509Certificate>, authType: String?) = throw UnsupportedOperationException()

    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()

    companion object {
        fun fingerprint(cert: X509Certificate): String = MessageDigest.getInstance("SHA-256").digest(cert.encoded).joinToString("") { "%02x".format(it) }
    }
}

/** اتصال TCP/TLS بجهاز على الشبكة المحلية فقط. */
object LanSocket {
    const val CONNECT_TIMEOUT_MS = 5_000
    const val READ_TIMEOUT_MS = 10_000

    /** يحلّ الاسم ويرفض أي عنوان خارج الشبكة المحلية (حماية من إعادة التوجيه وDNS rebinding). */
    fun resolveLocal(host: String): InetAddress {
        val addresses = InetAddress.getAllByName(host.removePrefix("[").removeSuffix("]"))
        if (addresses.isEmpty() || !addresses.all { UrlPolicy.isLocalAddress(it.address) }) throw NotLocalException()
        return addresses.first()
    }

    fun plain(host: String, port: Int, readTimeout: Int = READ_TIMEOUT_MS): Socket = Socket().apply {
        connect(InetSocketAddress(resolveLocal(host), port), CONNECT_TIMEOUT_MS)
        soTimeout = readTimeout
        tcpNoDelay = true
    }

    /** TLS مثبّت ببصمة ([trust])، مع شهادة عميل اختيارية (Android TV). */
    fun tls(host: String, port: Int, trust: PinnedTrust, keys: Array<KeyManager>? = null, readTimeout: Int = READ_TIMEOUT_MS): SSLSocket {
        val raw = plain(host, port, readTimeout)
        val ctx = SSLContext.getInstance("TLS").apply { init(keys, arrayOf(trust), null) }
        return try {
            (ctx.socketFactory.createSocket(raw, host, port, true) as SSLSocket).apply { startHandshake() }
        } catch (e: IOException) {
            raw.close()
            throw e
        }
    }
}
