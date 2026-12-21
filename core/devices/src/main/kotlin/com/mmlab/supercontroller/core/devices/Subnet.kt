@file:Suppress("MagicNumber")

package com.mmlab.supercontroller.core.devices

import com.mmlab.supercontroller.core.domain.devices.Platform

/**
 * مسح الشبكة الفرعية: احتياط لأجهزة لا تعلن عن نفسها بـ mDNS أو SSDP.
 * عناوين خاصة فقط، و/24 كحد أقصى (254 مضيفًا)، ومنافذ معروفة لكل منصة.
 */
object Subnet {
    /** المنفذ ⇐ المنصة والاسم الظاهر. */
    val PORTS: Map<Int, Pair<Platform, String>> = mapOf(
        8123 to (Platform.HOME_ASSISTANT to "Home Assistant"),
        1883 to (Platform.MQTT to "MQTT"),
        8060 to (Platform.ROKU to "Roku"),
        8001 to (Platform.SAMSUNG_TV to "Samsung TV"),
        3000 to (Platform.LG_WEBOS to "LG TV"),
        6466 to (Platform.ANDROID_TV to "Android TV"),
        5555 to (Platform.FIRE_TV to "Fire TV"),
    )

    private const val MIN_PREFIX = 24
    private const val BITS = 32
    private const val BYTE = 0xFF

    /** عناوين المضيفين في شبكة الهاتف (دون عنوانه هو)؛ فارغة لعنوان غير خاص أو غير IPv4. */
    fun hosts(address: ByteArray, prefix: Int): List<String> {
        if (address.size != 4 || prefix !in 1..BITS || !isPrivate(address)) return emptyList()
        val p = maxOf(prefix, MIN_PREFIX)
        val ip = address.fold(0) { acc, b -> (acc shl 8) or (b.toInt() and BYTE) }
        val mask = if (p == BITS) -1 else -1 shl (BITS - p)
        val net = ip and mask
        val count = 1 shl (BITS - p)
        return (1 until count - 1).map { net or it }.filter { it != ip }.map(::text)
    }

    // 10/8 و172.16/12 و192.168/16 فقط: لا نمسح شبكة عامة أبدًا
    private fun isPrivate(a: ByteArray): Boolean {
        val b0 = a[0].toInt() and BYTE
        val b1 = a[1].toInt() and BYTE
        return b0 == 10 || (b0 == 172 && b1 in 16..31) || (b0 == 192 && b1 == 168)
    }

    private fun text(ip: Int) = (3 downTo 0).joinToString(".") { ((ip shr (it * 8)) and BYTE).toString() }
}
