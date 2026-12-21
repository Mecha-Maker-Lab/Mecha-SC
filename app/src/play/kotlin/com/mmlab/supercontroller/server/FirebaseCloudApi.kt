package com.mmlab.supercontroller.server

import com.mmlab.supercontroller.core.domain.devices.CloudApi
import com.mmlab.supercontroller.core.domain.devices.CloudDevice
import com.mmlab.supercontroller.core.domain.devices.CloudReply
import com.mmlab.supercontroller.core.domain.devices.Platform
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** المنصات السحابية عبر الخادم: الرموز تبقى على الخادم مشفّرة، والتطبيق يرسل أوامر فقط. */
@Singleton
class FirebaseCloudApi @Inject constructor(private val transport: ServerTransport) : CloudApi {
    private val json = Json { ignoreUnknownKeys = true }

    override val available: Boolean get() = transport.configured

    override suspend fun platforms(): Set<Platform> {
        val r = call("cloud/platforms", JsonObject(emptyMap())) as? CloudReply.Ok ?: return emptySet()
        return r.value["platforms"]?.let { it as? JsonArray }?.mapNotNull { e -> platformOf(e.jsonPrimitive.content) }?.toSet().orEmpty()
    }

    override suspend fun start(platform: Platform): String? =
        (call("cloud/start", body(platform)) as? CloudReply.Ok)?.value?.get("url")?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("https://") }

    override suspend fun devices(platform: Platform): CloudReply<List<CloudDevice>> = call("cloud/devices", body(platform)).map { o ->
        o["devices"]?.jsonArray.orEmpty().map { it.jsonObject }.map { d ->
            CloudDevice(d.text("id"), d.text("name"), d.text("kind"), d["on"]?.jsonPrimitive?.booleanOrNull)
        }.filter { it.id.isNotEmpty() }
    }

    override suspend fun scenes(platform: Platform): CloudReply<List<Pair<String, String>>> = call("cloud/scenes", body(platform)).map { o ->
        o["scenes"]?.jsonArray.orEmpty().map { it.jsonObject }.map { it.text("id") to it.text("name") }.filter { it.first.isNotEmpty() }
    }

    override suspend fun command(platform: Platform, deviceId: String, attribute: String, value: String): CloudReply<Unit> = call(
        "cloud/command",
        body(platform) {
            put("deviceId", deviceId)
            put("attribute", attribute)
            put("value", value)
        },
    ).map { }

    override suspend fun runScene(platform: Platform, sceneId: String): CloudReply<Unit> = call(
        "cloud/scene",
        body(platform) {
            put("sceneId", sceneId)
        },
    ).map { }

    override suspend fun unlink(platform: Platform): Boolean = call("cloud/unlink", body(platform)) is CloudReply.Ok

    // ينفّذ الطلب ويحوّل رمز الخطأ: cloud_relink وcloud_not_linked يعنيان تسجيل دخول جديد
    private suspend fun call(path: String, body: JsonObject): CloudReply<JsonObject> {
        val r = try {
            transport.post(path, body.toString())
        } catch (_: IOException) {
            null
        } ?: return CloudReply.Unreachable
        val o = runCatching { json.parseToJsonElement(r.body).jsonObject }.getOrNull() ?: JsonObject(emptyMap())
        return when {
            r.ok -> CloudReply.Ok(o)
            o.text("error") in RELINK -> CloudReply.Relink
            else -> CloudReply.Unreachable
        }
    }

    private fun body(platform: Platform, extra: JsonObjectBuilder.() -> Unit = {}) = buildJsonObject {
        put("platform", wire(platform))
        extra()
    }

    private fun JsonObject.text(key: String): String = this[key]?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }.orEmpty()

    private fun <T, R> CloudReply<T>.map(f: (T) -> R): CloudReply<R> = when (this) {
        is CloudReply.Ok -> runCatching { CloudReply.Ok(f(value)) }.getOrElse { CloudReply.Unreachable }
        CloudReply.Relink -> CloudReply.Relink
        CloudReply.Unreachable -> CloudReply.Unreachable
    }

    private companion object {
        val RELINK = setOf("cloud_relink", "cloud_not_linked")

        fun wire(p: Platform) = if (p == Platform.TUYA) "tuya" else "smartthings"

        fun platformOf(s: String) = when (s) {
            "tuya" -> Platform.TUYA
            "smartthings" -> Platform.SMARTTHINGS
            else -> null
        }
    }
}
