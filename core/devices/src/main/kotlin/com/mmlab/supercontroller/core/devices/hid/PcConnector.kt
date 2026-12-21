package com.mmlab.supercontroller.core.devices.hid

import com.mmlab.supercontroller.core.devices.Connector
import com.mmlab.supercontroller.core.devices.DevicesStore
import com.mmlab.supercontroller.core.devices.Link
import com.mmlab.supercontroller.core.devices.LinkResult
import com.mmlab.supercontroller.core.devices.Paired
import com.mmlab.supercontroller.core.devices.Remote
import com.mmlab.supercontroller.core.devices.newLink
import com.mmlab.supercontroller.core.domain.automation.ActionResult
import com.mmlab.supercontroller.core.domain.automation.RunReason
import com.mmlab.supercontroller.core.domain.devices.DeviceKind
import com.mmlab.supercontroller.core.domain.devices.Platform
import com.mmlab.supercontroller.core.domain.devices.TvKey
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * الكمبيوتر عبر Bluetooth HID: الاتصال يحفظ عنوان الكمبيوتر في [Link.host] ولا أسرار.
 * «تشغيل» يعني الاتصال و«إيقاف» قطع الاتصال؛ والأتمتة ترسل مفاتيح أو نصًا أو اختصارًا.
 */
@Singleton
class PcConnector @Inject constructor(private val link: HidLink, private val store: DevicesStore) : Connector {
    override val platform = Platform.PC_HID

    /** كمبيوتر اختاره المستخدم من الأجهزة المقترنة: جاهز للتأكيد. */
    fun add(address: String, name: String): LinkResult {
        val mac = address.trim().uppercase(Locale.ROOT)
        if (!MAC.matches(mac)) return LinkResult.Invalid
        val l = newLink(Platform.PC_HID, name.ifBlank { mac }, mac)
        return LinkResult.Ready(l, listOf(Remote(REMOTE_ID, l.name, DeviceKind.COMPUTER)))
    }

    /** عنوان الكمبيوتر للجهاز [deviceId]، أو null. */
    suspend fun address(deviceId: String): String? {
        val data = store.current()
        val linkId = data.devices.firstOrNull { it.id == deviceId }?.linkId
        return data.links.firstOrNull { it.id == linkId && it.platform == Platform.PC_HID }?.host
    }

    override suspend fun list(link: Link, secret: String?): List<Remote> =
        listOf(Remote(REMOTE_ID, link.name, DeviceKind.COMPUTER, on = (this.link.state.value as? HidState.Connected)?.address == link.host))

    override suspend fun power(link: Link, secret: String?, device: Paired, on: Boolean): ActionResult = if (on) {
        if (this.link.ensure(link.host)) ActionResult.Done else ActionResult.Failed(RunReason.DEVICE_UNREACHABLE)
    } else {
        this.link.disconnect()
        ActionResult.Done
    }

    override suspend fun setValue(link: Link, secret: String?, device: Paired, attribute: String, value: String): ActionResult {
        val command = command(attribute, value) ?: return ActionResult.Failed(RunReason.UNKNOWN)
        if (!this.link.ensure(link.host)) return ActionResult.Failed(RunReason.DEVICE_UNREACHABLE)
        return if (this.link.send(command)) ActionResult.Done else ActionResult.Failed(RunReason.DEVICE_UNREACHABLE)
    }

    companion object {
        const val REMOTE_ID = "pc"
        const val ATTR_TEXT = "text"
        const val ATTR_SHORTCUT = "shortcut"
        const val ATTR_KEY = "pckey"
        private val MAC = Regex("([0-9A-F]{2}:){5}[0-9A-F]{2}")

        /** خاصية الأتمتة إلى أمر: مفتاح موحّد (كالتلفاز)، أو نص، أو اختصار، أو مفتاح مسمّى. */
        fun command(attribute: String, value: String): PcCommand? = when (attribute) {
            TvKey.ATTRIBUTE -> TvKey.parse(value)?.let { fromTvKey(it) }
            ATTR_TEXT -> value.takeIf { it.isNotEmpty() }?.let { PcCommand.Type(it) }
            ATTR_SHORTCUT -> PcShortcut.entries.firstOrNull { it.name == value }?.let { PcCommand.Shortcut(it) }
            ATTR_KEY -> PcKey.entries.firstOrNull { it.name == value }?.let { PcCommand.Key(it) }
            else -> null
        }

        fun fromTvKey(k: TvKey): PcCommand? = when (k) {
            TvKey.POWER, TvKey.HOME -> null
            TvKey.BACK -> PcCommand.Key(PcKey.ESCAPE)
            TvKey.UP -> PcCommand.Key(PcKey.UP)
            TvKey.DOWN -> PcCommand.Key(PcKey.DOWN)
            TvKey.LEFT -> PcCommand.Key(PcKey.LEFT)
            TvKey.RIGHT -> PcCommand.Key(PcKey.RIGHT)
            TvKey.OK -> PcCommand.Key(PcKey.ENTER)
            TvKey.PLAY_PAUSE -> PcCommand.Media(MediaKey.PLAY_PAUSE)
            TvKey.VOLUME_UP -> PcCommand.Media(MediaKey.VOLUME_UP)
            TvKey.VOLUME_DOWN -> PcCommand.Media(MediaKey.VOLUME_DOWN)
            TvKey.MUTE -> PcCommand.Media(MediaKey.MUTE)
            TvKey.CHANNEL_UP -> PcCommand.Key(PcKey.PAGE_UP)
            TvKey.CHANNEL_DOWN -> PcCommand.Key(PcKey.PAGE_DOWN)
        }
    }
}
