package com.mmlab.supercontroller.core.devices

import com.mmlab.supercontroller.core.domain.automation.ActionResult
import com.mmlab.supercontroller.core.domain.automation.RunReason
import com.mmlab.supercontroller.core.domain.devices.DeviceKind
import com.mmlab.supercontroller.core.domain.devices.Platform
import javax.inject.Inject
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * Home Assistant عبر REST: عنوان الخادم + رمز وصول طويل الأمد (السر).
 * يعمل محليًا، أو عن بُعد إن كان للمستخدم عنوان HTTPS خاص به (لا خادم وسيط منا).
 */
class HomeAssistantConnector @Inject constructor(private val http: LanHttp) : Connector {
    override val platform = Platform.HOME_ASSISTANT

    private fun auth(secret: String) = mapOf("Authorization" to "Bearer $secret")

    /** فحص العنوان والرمز قبل الحفظ. */
    suspend fun check(baseUrl: String, token: String): HttpResult = http.request("GET", "${baseUrl.trimEnd('/')}/api/", auth(token))

    override suspend fun list(link: Link, secret: String?): List<Remote>? {
        val token = secret ?: return null
        val r = http.request("GET", "${link.host.trimEnd('/')}/api/states", auth(token)) as? HttpResult.Ok ?: return null
        return if (r.code == HTTP_OK) HaParse.entities(r.body) else null
    }

    override suspend fun power(link: Link, secret: String?, device: Paired, on: Boolean): ActionResult {
        val domain = device.remoteId.substringBefore('.')
        val service = when (domain) {
            "lock" -> if (on) "lock" else "unlock"
            "cover" -> if (on) "open_cover" else "close_cover"
            else -> if (on) "turn_on" else "turn_off"
        }
        return call(link, secret, domain, service, device.remoteId)
    }

    /** السطوع بالنسبة المئوية للأضواء، والحرارة للمكيّفات. */
    override suspend fun setValue(link: Link, secret: String?, device: Paired, attribute: String, value: String): ActionResult {
        val domain = device.remoteId.substringBefore('.')
        val n = value.toIntOrNull() ?: return ActionResult.Failed(RunReason.UNKNOWN)
        return when {
            attribute == "brightness" && domain == "light" -> call(link, secret, "light", "turn_on", device.remoteId, "brightness_pct" to n.coerceIn(0, 100))
            attribute == "temperature" && domain == "climate" -> call(link, secret, "climate", "set_temperature", device.remoteId, "temperature" to n)
            else -> ActionResult.Failed(RunReason.UNKNOWN)
        }
    }

    override suspend fun scenes(link: Link, secret: String?): List<Remote> {
        val token = secret ?: return emptyList()
        val r = http.request("GET", "${link.host.trimEnd('/')}/api/states", auth(token)) as? HttpResult.Ok ?: return emptyList()
        return HaParse.scenes(r.body)
    }

    override suspend fun runScene(link: Link, secret: String?, sceneId: String): ActionResult = call(link, secret, "scene", "turn_on", sceneId)

    private suspend fun call(link: Link, secret: String?, domain: String, service: String, entity: String, extra: Pair<String, Int>? = null): ActionResult {
        val token = secret ?: return ActionResult.Failed(RunReason.PERMISSION_MISSING)
        val body = buildJsonObject {
            put("entity_id", entity)
            extra?.let { put(it.first, it.second) }
        }.toString()
        return http.request("POST", "${link.host.trimEnd('/')}/api/services/$domain/$service", auth(token), body).toAction()
    }

    private companion object {
        const val HTTP_OK = 200
    }
}

/** تحليل حالات Home Assistant. */
object HaParse {
    private val json = Json { ignoreUnknownKeys = true }

    private val kinds = mapOf(
        "light" to DeviceKind.LIGHT,
        "switch" to DeviceKind.SWITCH,
        "input_boolean" to DeviceKind.SWITCH,
        "fan" to DeviceKind.FAN,
        "climate" to DeviceKind.AC,
        "lock" to DeviceKind.LOCK,
        "media_player" to DeviceKind.TV,
        "cover" to DeviceKind.OTHER,
    )

    private fun states(body: String) = runCatching { json.parseToJsonElement(body) as JsonArray }.getOrNull()?.map { it.jsonObject }.orEmpty()

    fun entities(body: String): List<Remote> = states(body).mapNotNull { o ->
        val id = o["entity_id"]?.jsonPrimitive?.content ?: return@mapNotNull null
        val kind = kinds[id.substringBefore('.')] ?: return@mapNotNull null
        val state = o["state"]?.jsonPrimitive?.content
        val name = (o["attributes"]?.jsonObject?.get("friendly_name") as? JsonPrimitive)?.content ?: id
        val on = when (state) {
            "on", "locked", "open", "playing", "heat", "cool", "auto", "dry", "fan_only", "heat_cool" -> true
            "off", "unlocked", "closed", "idle", "standby", "paused" -> false
            else -> null
        }
        Remote(id, name, kind, on)
    }

    fun scenes(body: String): List<Remote> = states(body).mapNotNull { o ->
        val id = o["entity_id"]?.jsonPrimitive?.content?.takeIf { it.startsWith("scene.") } ?: return@mapNotNull null
        Remote(id, (o["attributes"]?.jsonObject?.get("friendly_name") as? JsonPrimitive)?.content ?: id, DeviceKind.OTHER)
    }
}
