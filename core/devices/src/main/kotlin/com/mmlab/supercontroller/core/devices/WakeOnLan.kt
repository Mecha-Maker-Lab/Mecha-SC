package com.mmlab.supercontroller.core.devices

import com.mmlab.supercontroller.core.domain.automation.ActionResult
import com.mmlab.supercontroller.core.domain.automation.RunReason
import com.mmlab.supercontroller.core.domain.devices.DeviceKind
import com.mmlab.supercontroller.core.domain.devices.Platform
import com.mmlab.supercontroller.core.domain.di.IoDispatcher
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * Wake-on-LAN: «الحزمة السحرية» عبر UDP لإيقاظ حاسوب على الشبكة نفسها.
 * التشغيل فقط؛ الإطفاء غير ممكن بهذا البروتوكول. العنوان (MAC) في link.host.
 */
class WakeOnLanConnector @Inject constructor(@IoDispatcher private val io: CoroutineDispatcher) : Connector {
    override val platform = Platform.WAKE_ON_LAN

    override suspend fun list(link: Link, secret: String?): List<Remote> = listOf(Remote(PC_ID, link.name, DeviceKind.COMPUTER))

    override suspend fun power(link: Link, secret: String?, device: Paired, on: Boolean): ActionResult =
        if (!on) ActionResult.Failed(RunReason.UNKNOWN) else WakeOnLanSender.send(link.host, link.extra["broadcast"].orEmpty(), io)

    private companion object {
        const val PC_ID = "pc"
    }
}

/** إرسال حزمة الإيقاظ (للحاسوب، ولتشغيل التلفاز من وضع الاستعداد). */
object WakeOnLanSender {
    private const val PORT = 9
    private const val BROADCAST = "255.255.255.255"

    suspend fun send(mac: String, broadcast: String, io: CoroutineDispatcher): ActionResult {
        val packet = WakeOnLanPacket.build(mac) ?: return ActionResult.Failed(RunReason.UNKNOWN)
        return withContext(io) {
            runCatching {
                DatagramSocket().use { s ->
                    s.broadcast = true
                    listOfNotNull(BROADCAST, broadcast.takeIf { it.isNotBlank() }).forEach { t ->
                        s.send(DatagramPacket(packet, packet.size, InetAddress.getByName(t), PORT))
                    }
                }
                ActionResult.Done
            }.getOrElse { ActionResult.Failed(RunReason.NETWORK) }
        }
    }
}

/** بناء الحزمة: 6 بايتات 0xFF ثم عنوان MAC مكررًا 16 مرة. */
object WakeOnLanPacket {
    private const val MAC_BYTES = 6
    private const val REPEAT = 16
    private const val HEX = 16

    fun parseMac(mac: String): ByteArray? {
        val parts = mac.trim().split(':', '-').takeIf { it.size == MAC_BYTES } ?: return null
        return parts.map { p -> p.takeIf { it.length == 2 }?.toIntOrNull(HEX)?.toByte() ?: return null }.toByteArray()
    }

    fun build(mac: String): ByteArray? {
        val m = parseMac(mac) ?: return null
        return ByteArray(MAC_BYTES) { 0xFF.toByte() } + (1..REPEAT).flatMap { m.toList() }.toByteArray()
    }
}
