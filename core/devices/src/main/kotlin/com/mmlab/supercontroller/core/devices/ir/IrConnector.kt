package com.mmlab.supercontroller.core.devices.ir

import android.content.Context
import android.hardware.ConsumerIrManager
import com.mmlab.supercontroller.core.devices.Connector
import com.mmlab.supercontroller.core.devices.DevicesStore
import com.mmlab.supercontroller.core.devices.Link
import com.mmlab.supercontroller.core.devices.LinkResult
import com.mmlab.supercontroller.core.devices.Paired
import com.mmlab.supercontroller.core.devices.Remote
import com.mmlab.supercontroller.core.devices.newLink
import com.mmlab.supercontroller.core.domain.automation.ActionResult
import com.mmlab.supercontroller.core.domain.automation.RunReason
import com.mmlab.supercontroller.core.domain.devices.Platform
import com.mmlab.supercontroller.core.domain.devices.TvKey
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** باعث الأشعة تحت الحمراء في الهاتف (واجهة لتُستبدل في الاختبار). */
interface IrEmitter {
    val available: Boolean
    fun transmit(t: IrTransmission): Boolean
}

@Singleton
class ConsumerIrEmitter @Inject constructor(@ApplicationContext context: Context) : IrEmitter {
    private val manager = context.getSystemService(ConsumerIrManager::class.java)

    override val available: Boolean get() = manager?.hasIrEmitter() == true

    // الإرسال يحجز الباعث حتى انتهاء النمط (ثانيتان كحد أقصى)
    override fun transmit(t: IrTransmission): Boolean = available && runCatching { manager!!.transmit(t.frequency, t.pattern) }.isSuccess
}

/**
 * ريموت أشعة تحت الحمراء من الهاتف نفسه: لا شبكة ولا أسرار. الاتصال يحفظ معرّف الريموت في القاعدة،
 * والأزرار تُرسل بالاسم. غير متاح (ويُخفى) على الهواتف بلا باعث.
 */
@Singleton
class IrConnector @Inject constructor(private val db: IrDatabase, private val emitter: IrEmitter, private val store: DevicesStore) : Connector {
    override val platform = Platform.IR

    val available: Boolean get() = emitter.available

    suspend fun search(query: String): List<IrRemote> = db.search(query)

    /** أسماء أزرار ريموت الجهاز [deviceId] بترتيبها في القاعدة. */
    suspend fun buttons(deviceId: String): List<String> {
        val data = store.current()
        val linkId = data.devices.firstOrNull { it.id == deviceId }?.linkId
        val link = data.links.firstOrNull { it.id == linkId && it.platform == Platform.IR } ?: return emptyList()
        return db.find(link.host)?.buttons?.map { it.name }?.distinct().orEmpty()
    }

    /** ريموت مختار من القاعدة: جاهز للتأكيد مباشرة. */
    suspend fun add(remoteId: String): LinkResult {
        if (!available) return LinkResult.Unreachable
        val r = db.find(remoteId) ?: return LinkResult.Invalid
        val link = newLink(Platform.IR, r.title, r.id)
        return LinkResult.Ready(link, listOf(Remote(REMOTE_ID, r.title, r.kind)))
    }

    override suspend fun list(link: Link, secret: String?): List<Remote>? {
        val r = db.find(link.host)
        return if (!available || r == null) null else listOf(Remote(REMOTE_ID, link.name, r.kind))
    }

    override suspend fun power(link: Link, secret: String?, device: Paired, on: Boolean): ActionResult = send(link, if (on) POWER_ON else POWER_OFF)

    override suspend fun setValue(link: Link, secret: String?, device: Paired, attribute: String, value: String): ActionResult = when (attribute) {
        ATTR_BUTTON -> send(link, listOf(value))
        TvKey.ATTRIBUTE -> TvKey.parse(value)?.let { send(link, names(it)) } ?: ActionResult.Failed(RunReason.UNKNOWN)
        else -> ActionResult.Failed(RunReason.UNKNOWN)
    }

    private suspend fun send(link: Link, candidates: List<String>): ActionResult {
        val remote = db.find(link.host) ?: return ActionResult.Failed(RunReason.DEVICE_UNREACHABLE)
        val button = candidates.firstNotNullOfOrNull { c -> remote.buttons.firstOrNull { it.name.equals(c, ignoreCase = true) } }
            ?: return ActionResult.Failed(RunReason.UNKNOWN)
        val t = button.code.transmission() ?: return ActionResult.Failed(RunReason.UNKNOWN)
        return if (emitter.transmit(t)) ActionResult.Done else ActionResult.Failed(RunReason.DEVICE_UNREACHABLE)
    }

    companion object {
        const val REMOTE_ID = "ir"
        const val ATTR_BUTTON = "button"
        private val POWER_ON = listOf("Power_on", "On", "Power")
        private val POWER_OFF = listOf("Power_off", "Off", "Power")

        /** أسماء الأزرار الشائعة في القاعدة لكل مفتاح موحّد. */
        fun names(key: TvKey): List<String> = when (key) {
            TvKey.POWER -> listOf("Power")
            TvKey.HOME -> listOf("Home", "Menu")
            TvKey.BACK -> listOf("Back", "Return", "Exit")
            TvKey.UP -> listOf("Up")
            TvKey.DOWN -> listOf("Down")
            TvKey.LEFT -> listOf("Left")
            TvKey.RIGHT -> listOf("Right")
            TvKey.OK -> listOf("Ok", "Enter", "Select")
            TvKey.PLAY_PAUSE -> listOf("Play", "Pause", "Play_pause")
            TvKey.VOLUME_UP -> listOf("Vol_up")
            TvKey.VOLUME_DOWN -> listOf("Vol_dn", "Vol_down")
            TvKey.MUTE -> listOf("Mute")
            TvKey.CHANNEL_UP -> listOf("Ch_next", "Ch_up")
            TvKey.CHANNEL_DOWN -> listOf("Ch_prev", "Ch_dn", "Ch_down")
        }
    }
}
