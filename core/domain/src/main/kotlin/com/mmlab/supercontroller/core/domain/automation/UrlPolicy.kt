// أرقام نطاقات عناوين IP المحلية
@file:Suppress("MagicNumber")

package com.mmlab.supercontroller.core.domain.automation

import java.net.URI

/**
 * سياسة عناوين Webhook والأجهزة المحلية:
 * - HTTPS مسموح لأي مضيف.
 * - HTTP (و ws) مسموح **فقط** لعناوين خاصة أو محلية الارتباط أو أسماء ‎.local.
 * يُطبَّق مرتين: عند الحفظ (هنا على النص)، وعند الاتصال على العنوان المحلول فعلًا (طبقة البيانات) ضد إعادة ربط DNS.
 */
object UrlPolicy {
    sealed interface Result {
        data object Allowed : Result
        data class Rejected(val reason: String) : Result
    }

    private val secureSchemes = setOf("https", "wss")
    private val localSchemes = setOf("http", "ws")
    const val MAX_URL = 2048

    fun check(url: String): Result {
        if (url.length > MAX_URL) return Result.Rejected("too_long")
        val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return Result.Rejected("malformed")
        val scheme = uri.scheme?.lowercase() ?: return Result.Rejected("no_scheme")
        val host = uri.host?.lowercase()?.removeSurrounding("[", "]") ?: return Result.Rejected("no_host")
        if (uri.userInfo != null) return Result.Rejected("credentials_in_url")
        return when (scheme) {
            in secureSchemes -> Result.Allowed
            in localSchemes -> if (isLocalHost(host)) Result.Allowed else Result.Rejected("http_public")
            else -> Result.Rejected("scheme")
        }
    }

    /** اسم ‎.local (mDNS) أو عنوان IP حرفي خاص/محلي. أي اسم آخر لا يُسمح له بـ HTTP. */
    fun isLocalHost(host: String): Boolean {
        val h = host.lowercase().trimEnd('.')
        if (h.endsWith(".local")) return true
        parseIpv4(h)?.let { return isPrivateIpv4(it) }
        if (h.contains(':')) return isPrivateIpv6(h)
        return false
    }

    /** يحلل IPv4 الحرفي الصارم (أربعة أجزاء عشرية) أو null. */
    fun parseIpv4(h: String): IntArray? {
        val parts = h.split('.')
        if (parts.size != 4) return null
        val out = IntArray(4)
        parts.forEachIndexed { i, p ->
            if (p.isEmpty() || p.length > 3 || !p.all(Char::isDigit)) return null
            val v = p.toInt()
            if (v > 255) return null
            out[i] = v
        }
        return out
    }

    /** 10/8، 172.16/12، 192.168/16، 169.254/16 (محلي الارتباط). لا loopback ولا عناوين عامة. */
    fun isPrivateIpv4(ip: IntArray): Boolean = when {
        ip[0] == 10 -> true
        ip[0] == 172 && ip[1] in 16..31 -> true
        ip[0] == 192 && ip[1] == 168 -> true
        ip[0] == 169 && ip[1] == 254 -> true
        else -> false
    }

    /** IPv6: fc00::/7 (ULA) و fe80::/10 (محلي الارتباط). يُزال معرّف النطاق (%wlan0). */
    fun isPrivateIpv6(h: String): Boolean {
        val addr = h.substringBefore('%')
        val first = addr.substringBefore(':').ifEmpty { return false }
        val v = first.toIntOrNull(16) ?: return false
        if (first.length > 4) return false
        return (v and 0xFE00) == 0xFC00 || (v and 0xFFC0) == 0xFE80
    }

    /** للعنوان المحلول فعلًا (بايتات): نفس القاعدة. */
    fun isLocalAddress(bytes: ByteArray): Boolean = when (bytes.size) {
        4 -> isPrivateIpv4(IntArray(4) { bytes[it].toInt() and 0xFF })

        16 -> {
            val v = ((bytes[0].toInt() and 0xFF) shl 8) or (bytes[1].toInt() and 0xFF)
            (v and 0xFE00) == 0xFC00 || (v and 0xFFC0) == 0xFE80
        }

        else -> false
    }
}
