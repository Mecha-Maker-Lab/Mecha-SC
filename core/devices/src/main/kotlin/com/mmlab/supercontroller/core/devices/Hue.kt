package com.mmlab.supercontroller.core.devices

import com.mmlab.supercontroller.core.domain.automation.ActionResult
import com.mmlab.supercontroller.core.domain.automation.RunReason
import com.mmlab.supercontroller.core.domain.devices.DeviceKind
import com.mmlab.supercontroller.core.domain.devices.Platform
import javax.inject.Inject
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Philips Hue محليًا (واجهة الجسر v1): الاقتران بضغط زر الجسر، ثم الأضواء والغرف والمشاهد.
 * السر هو اسم المستخدم الذي يعطيه الجسر.
 */
class HueConnector @Inject constructor(private val http: LanHttp) : Connector {
    override val platform = Platform.HUE

    /** طلب اقتران: ينجح فقط خلال 30 ثانية من ضغط زر الجسر. */
    suspend fun pair(host: String): PairOutcome {
        val r = http.request("POST", "${hostUrl(host)}/api", body = """{"devicetype":"super_controller#android"}""")
        return when (r) {
            is HttpResult.Ok -> HueParse.pairing(r.body)
            HttpResult.NotAllowed -> PairOutcome.NotAllowed
            HttpResult.Unreachable -> PairOutcome.Unreachable
        }
    }

    override suspend fun list(link: Link, secret: String?): List<Remote>? {
        val user = secret ?: return null
        val lights = http.request("GET", "${hostUrl(link.host)}/api/$user/lights") as? HttpResult.Ok ?: return null
        val groups = http.request("GET", "${hostUrl(link.host)}/api/$user/groups") as? HttpResult.Ok
        return HueParse.lights(lights.body, groups?.body)
    }

    override suspend fun power(link: Link, secret: String?, device: Paired, on: Boolean): ActionResult = state(link, secret, device, """{"on":$on}""")

    /** السطوع 0..100 ⇒ 1..254 في Hue. */
    override suspend fun setValue(link: Link, secret: String?, device: Paired, attribute: String, value: String): ActionResult {
        if (attribute != "brightness") return ActionResult.Failed(RunReason.UNKNOWN)
        val pct = value.toIntOrNull()?.coerceIn(0, 100) ?: return ActionResult.Failed(RunReason.UNKNOWN)
        return state(link, secret, device, """{"on":${pct > 0},"bri":${(pct * HUE_MAX_BRI / 100).coerceAtLeast(1)}}""")
    }

    override suspend fun scenes(link: Link, secret: String?): List<Remote> {
        val user = secret ?: return emptyList()
        val r = http.request("GET", "${hostUrl(link.host)}/api/$user/scenes") as? HttpResult.Ok ?: return emptyList()
        return HueParse.scenes(r.body)
    }

    override suspend fun runScene(link: Link, secret: String?, sceneId: String): ActionResult {
        val user = secret ?: return ActionResult.Failed(RunReason.PERMISSION_MISSING)
        return http.request("PUT", "${hostUrl(link.host)}/api/$user/groups/0/action", body = """{"scene":"$sceneId"}""").toAction()
    }

    private suspend fun state(link: Link, secret: String?, device: Paired, body: String): ActionResult {
        val user = secret ?: return ActionResult.Failed(RunReason.PERMISSION_MISSING)
        return http.request("PUT", "${hostUrl(link.host)}/api/$user/lights/${device.remoteId}/state", body = body).toAction()
    }

    private companion object {
        const val HUE_MAX_BRI = 254
    }
}

/** نتيجة الاقتران بجسر. */
sealed interface PairOutcome {
    data class Paired(val secret: String) : PairOutcome
    data object PressButton : PairOutcome
    data object Unreachable : PairOutcome
    data object NotAllowed : PairOutcome
}

/** تحليل ردود Hue (دوال خالصة تُختبر وحدها). */
object HueParse {
    private val json = Json { ignoreUnknownKeys = true }
    private const val LINK_BUTTON_NOT_PRESSED = 101

    fun pairing(body: String): PairOutcome {
        val first = runCatching { (json.parseToJsonElement(body) as JsonArray).first().jsonObject }.getOrNull() ?: return PairOutcome.Unreachable
        first["success"]?.jsonObject?.get("username")?.jsonPrimitive?.content?.let { return PairOutcome.Paired(it) }
        val type = first["error"]?.jsonObject?.get("type")?.jsonPrimitive?.intOrNull
        return if (type == LINK_BUTTON_NOT_PRESSED) PairOutcome.PressButton else PairOutcome.Unreachable
    }

    fun lights(lightsBody: String, groupsBody: String?): List<Remote>? {
        val lights = runCatching { json.parseToJsonElement(lightsBody) as JsonObject }.getOrNull() ?: return null
        // الغرفة: أول مجموعة من نوع Room تحوي الضوء
        val roomOf = mutableMapOf<String, String>()
        groupsBody?.let { runCatching { json.parseToJsonElement(it) as JsonObject }.getOrNull() }?.values?.forEach { g ->
            val o = g.jsonObject
            if (o["type"]?.jsonPrimitive?.content == "Room") {
                val name = o["name"]?.jsonPrimitive?.content.orEmpty()
                (o["lights"] as? JsonArray)?.forEach { roomOf.putIfAbsent(it.jsonPrimitive.content, name) }
            }
        }
        return lights.map { (id, v) ->
            val o = v.jsonObject
            val type = o["type"]?.jsonPrimitive?.content.orEmpty()
            Remote(
                remoteId = id,
                name = o["name"]?.jsonPrimitive?.content ?: id,
                kind = if (type.contains("plug", true)) DeviceKind.PLUG else DeviceKind.LIGHT,
                on = o["state"]?.jsonObject?.get("on")?.jsonPrimitive?.booleanOrNull,
                room = roomOf[id].orEmpty(),
            )
        }
    }

    fun scenes(body: String): List<Remote> = runCatching { json.parseToJsonElement(body) as JsonObject }.getOrNull()
        ?.map { (id, v) -> Remote(id, v.jsonObject["name"]?.jsonPrimitive?.content ?: id, DeviceKind.OTHER) }.orEmpty()
}
