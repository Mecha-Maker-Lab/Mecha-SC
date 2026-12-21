package com.mmlab.supercontroller.core.devices

import com.mmlab.supercontroller.core.domain.automation.ActionResult
import com.mmlab.supercontroller.core.domain.automation.RunReason
import com.mmlab.supercontroller.core.domain.devices.DeviceKind
import com.mmlab.supercontroller.core.domain.devices.Platform
import javax.inject.Inject

/** تلفاز Roku عبر ECP المحلي (منفذ 8060، بلا اقتران). */
class RokuConnector @Inject constructor(private val http: LanHttp) : Connector {
    override val platform = Platform.ROKU

    private fun base(link: Link) = hostUrl(link.host, PORT)

    override suspend fun list(link: Link, secret: String?): List<Remote>? {
        val r = http.request("GET", "${base(link)}/query/device-info") as? HttpResult.Ok ?: return null
        val info = RokuParse.info(r.body)
        return listOf(Remote(TV_ID, info.name ?: link.name, DeviceKind.TV, info.on))
    }

    override suspend fun power(link: Link, secret: String?, device: Paired, on: Boolean): ActionResult = key(link, if (on) "PowerOn" else "PowerOff")

    /** setValue("key", "Home") يضغط أي زر من أزرار الريموت المعروفة. */
    override suspend fun setValue(link: Link, secret: String?, device: Paired, attribute: String, value: String): ActionResult =
        if (attribute == "key" && value in RokuParse.KEYS) key(link, value) else ActionResult.Failed(RunReason.UNKNOWN)

    private suspend fun key(link: Link, key: String) = http.request("POST", "${base(link)}/keypress/$key").toAction()

    companion object {
        const val PORT = 8060
        const val TV_ID = "tv"
    }
}

/** تحليل device-info من Roku (XML بسيط نقرأ منه حقلين). */
object RokuParse {
    val KEYS =
        setOf("Home", "Back", "Select", "Up", "Down", "Left", "Right", "Play", "Rev", "Fwd", "VolumeUp", "VolumeDown", "VolumeMute", "PowerOn", "PowerOff")

    data class Info(val name: String?, val on: Boolean?)

    private fun tag(xml: String, name: String) = Regex("<$name>([^<]*)</$name>").find(xml)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }

    fun info(xml: String) = Info(
        name = tag(xml, "user-device-name") ?: tag(xml, "friendly-device-name"),
        on = tag(xml, "power-mode")?.let { it == "PowerOn" },
    )
}
