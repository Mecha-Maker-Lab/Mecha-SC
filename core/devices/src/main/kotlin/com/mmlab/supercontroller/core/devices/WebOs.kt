package com.mmlab.supercontroller.core.devices

import com.mmlab.supercontroller.core.devices.net.LanSocket
import com.mmlab.supercontroller.core.devices.net.PinnedTrust
import com.mmlab.supercontroller.core.devices.net.WebSocket
import com.mmlab.supercontroller.core.domain.automation.ActionResult
import com.mmlab.supercontroller.core.domain.automation.RunReason
import com.mmlab.supercontroller.core.domain.devices.DeviceKind
import com.mmlab.supercontroller.core.domain.devices.Platform
import com.mmlab.supercontroller.core.domain.devices.TvKey
import com.mmlab.supercontroller.core.domain.di.IoDispatcher
import java.io.IOException
import java.net.URI
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/**
 * تلفاز LG (webOS) عبر SSAP المحلي: WebSocket آمن على 3001 (أو 3000 في الطرازات الأقدم).
 * التسجيل الأول يُظهر طلب موافقة على التلفاز ويعطي مفتاح عميل يُحفظ مشفّرًا.
 * أزرار التنقل تمر عبر مقبس المؤشر الذي يفتحه التلفاز، والتشغيل من الإيقاف عبر Wake-on-LAN.
 */
class WebOsConnector @Inject constructor(@IoDispatcher private val io: CoroutineDispatcher) : Connector {
    override val platform = Platform.LG_WEBOS

    data class Pairing(val clientKey: String, val pin: String?, val mac: String?)

    suspend fun pair(host: String): Pairing? = withContext(io) {
        runCatching {
            val trust = PinnedTrust(null)
            val (ws, secure) = open(host, trust, PAIR_TIMEOUT_MS)
            ws.use {
                val key = register(it, null) ?: return@use null
                val mac = runCatching { WebOsParse.mac(request(it, "ssap://com.webos.service.connectionmanager/getinfo")) }.getOrNull()
                Pairing(key, if (secure) trust.seen else null, mac)
            }
        }.getOrNull()
    }

    override suspend fun list(link: Link, secret: String?): List<Remote> = withContext(io) {
        // التلفاز المطفأ لا يفتح منفذ SSAP
        val on = runCatching { LanSocket.plain(link.host, if (link.extra["pin"] != null) SECURE_PORT else PLAIN_PORT, PROBE_MS).close() }.isSuccess
        listOf(Remote(TV_ID, link.name, DeviceKind.TV, on))
    }

    override suspend fun power(link: Link, secret: String?, device: Paired, on: Boolean): ActionResult = if (on) {
        link.extra["mac"]?.let { WakeOnLanSender.send(it, link.extra["broadcast"].orEmpty(), io) } ?: ActionResult.Failed(RunReason.DEVICE_UNREACHABLE)
    } else {
        session(link, secret) { ws -> request(ws, "ssap://system/turnOff") }
    }

    override suspend fun setValue(link: Link, secret: String?, device: Paired, attribute: String, value: String): ActionResult {
        val key = TvKey.parse(value)?.takeIf { attribute == TvKey.ATTRIBUTE } ?: return ActionResult.Failed(RunReason.UNKNOWN)
        return session(link, secret) { ws ->
            when (key) {
                TvKey.POWER -> request(ws, "ssap://system/turnOff")

                TvKey.VOLUME_UP -> request(ws, "ssap://audio/volumeUp")

                TvKey.VOLUME_DOWN -> request(ws, "ssap://audio/volumeDown")

                TvKey.CHANNEL_UP -> request(ws, "ssap://tv/channelUp")

                TvKey.CHANNEL_DOWN -> request(ws, "ssap://tv/channelDown")

                TvKey.MUTE -> {
                    val muted = WebOsParse.muted(request(ws, "ssap://audio/getStatus")) ?: false
                    request(ws, "ssap://audio/setMute", buildJsonObject { put("mute", !muted) })
                }

                else -> button(link, ws, WebOsParse.button(key))
            }
        }
    }

    private suspend fun session(link: Link, secret: String?, block: (WebSocket) -> Unit): ActionResult = withContext(io) {
        if (secret == null) return@withContext ActionResult.Failed(RunReason.PERMISSION_MISSING)
        try {
            val (ws, _) = open(link.host, PinnedTrust(link.extra["pin"]), LanSocket.READ_TIMEOUT_MS, link.extra["pin"] != null)
            ws.use {
                if (register(it, secret) == null) return@use ActionResult.Failed(RunReason.PERMISSION_MISSING)
                block(it)
                ActionResult.Done
            }
        } catch (_: IOException) {
            ActionResult.Failed(RunReason.DEVICE_UNREACHABLE)
        }
    }

    // زر عبر مقبس المؤشر (رسائل نصية بسطور، لا JSON)
    private fun button(link: Link, ws: WebSocket, name: String) {
        val path = WebOsParse.socketPath(request(ws, "ssap://com.webos.service.networkinput/getPointerInputSocket")) ?: throw IOException("no pointer socket")
        val uri = URI(path)
        val secure = uri.scheme == "wss"
        val socket = if (secure) LanSocket.tls(link.host, uri.port, PinnedTrust(link.extra["pin"])) else LanSocket.plain(link.host, uri.port)
        WebSocket.handshake(socket, link.host, uri.port, uri.rawPath + (uri.rawQuery?.let { "?$it" } ?: "")).use {
            it.sendText("type:button\nname:$name\n\n")
        }
    }

    /** الآمن أولًا ثم العادي للطرازات القديمة؛ يعيد المقبس وهل هو آمن. */
    private fun open(host: String, trust: PinnedTrust, timeout: Int, secureOnly: Boolean? = null): Pair<WebSocket, Boolean> {
        if (secureOnly != false) {
            try {
                return WebSocket.handshake(LanSocket.tls(host, SECURE_PORT, trust, readTimeout = timeout), host, SECURE_PORT, "/") to true
            } catch (e: IOException) {
                if (secureOnly == true) throw e
            }
        }
        return WebSocket.handshake(LanSocket.plain(host, PLAIN_PORT, timeout), host, PLAIN_PORT, "/") to false
    }

    /** التسجيل: يعيد مفتاح العميل بعد الموافقة، أو null عند الرفض. */
    private fun register(ws: WebSocket, clientKey: String?): String? {
        ws.sendText(WebOsParse.register(clientKey))
        while (true) {
            when (val r = WebOsParse.registration(ws.receiveText() ?: return null)) {
                is WebOsParse.Reg.Registered -> return r.clientKey
                WebOsParse.Reg.Rejected -> return null
                WebOsParse.Reg.Waiting -> Unit
            }
        }
    }

    private val nextId = java.util.concurrent.atomic.AtomicInteger()

    private fun request(ws: WebSocket, uri: String, payload: JsonObject? = null): JsonObject {
        val id = "r${nextId.incrementAndGet()}"
        ws.sendText(WebOsParse.request(id, uri, payload))
        while (true) {
            val msg = ws.receiveText() ?: throw IOException("closed")
            WebOsParse.response(msg, id)?.let { return it }
        }
    }

    companion object {
        const val SECURE_PORT = 3001
        const val PLAIN_PORT = 3000
        const val TV_ID = "tv"
        private const val PAIR_TIMEOUT_MS = 60_000
        private const val PROBE_MS = 2_000
    }
}

/** رسائل SSAP (خالصة، تُختبر وحدها). */
object WebOsParse {
    private val json = Json { ignoreUnknownKeys = true }

    /** الأذونات التي يطلبها التطبيق عند التسجيل (يراها المستخدم على التلفاز). */
    val PERMISSIONS = listOf(
        "LAUNCH", "CONTROL_AUDIO", "CONTROL_POWER", "CONTROL_INPUT_MEDIA_PLAYBACK", "CONTROL_INPUT_TV",
        "CONTROL_MOUSE_AND_KEYBOARD", "READ_TV_CHANNEL_LIST", "READ_NETWORK_STATE", "READ_POWER_STATE",
    )

    sealed interface Reg {
        data class Registered(val clientKey: String) : Reg
        data object Waiting : Reg
        data object Rejected : Reg
    }

    fun register(clientKey: String?): String = buildJsonObject {
        put("type", "register")
        put("id", "reg0")
        put(
            "payload",
            buildJsonObject {
                put("forcePairing", false)
                put("pairingType", "PROMPT")
                clientKey?.let { put("client-key", it) }
                put(
                    "manifest",
                    buildJsonObject {
                        put("manifestVersion", 1)
                        put("appVersion", "1.0")
                        put("permissions", JsonArray(PERMISSIONS.map(::JsonPrimitive)))
                    },
                )
            },
        )
    }.toString()

    fun registration(message: String): Reg {
        val o = obj(message) ?: return Reg.Waiting
        return when ((o["type"] as? JsonPrimitive)?.contentOrNull) {
            "registered" -> ((o["payload"] as? JsonObject)?.get("client-key") as? JsonPrimitive)?.contentOrNull?.let { Reg.Registered(it) } ?: Reg.Rejected
            "error" -> Reg.Rejected
            else -> Reg.Waiting
        }
    }

    fun request(id: String, uri: String, payload: JsonObject?): String = buildJsonObject {
        put("type", "request")
        put("id", id)
        put("uri", uri)
        payload?.let { put("payload", it) }
    }.toString()

    /** حمولة الرد على الطلب [id]؛ الرد بالخطأ يرمي (فيُحسب فشلًا). */
    fun response(message: String, id: String): JsonObject? {
        val o = obj(message) ?: return null
        if ((o["id"] as? JsonPrimitive)?.contentOrNull != id) return null
        if ((o["type"] as? JsonPrimitive)?.contentOrNull == "error") throw IOException("ssap error")
        return o["payload"] as? JsonObject ?: JsonObject(emptyMap())
    }

    fun socketPath(payload: JsonObject): String? = (payload["socketPath"] as? JsonPrimitive)?.contentOrNull

    fun muted(payload: JsonObject): Boolean? = (payload["mute"] as? JsonPrimitive)?.booleanOrNull ?: (payload["muteStatus"] as? JsonPrimitive)?.booleanOrNull

    fun mac(payload: JsonObject): String? {
        fun mac(k: String) = ((payload[k] as? JsonObject)?.get("macAddress") as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        return mac("wiredInfo") ?: mac("wifiInfo")
    }

    fun button(key: TvKey): String = when (key) {
        TvKey.UP -> "UP"
        TvKey.DOWN -> "DOWN"
        TvKey.LEFT -> "LEFT"
        TvKey.RIGHT -> "RIGHT"
        TvKey.OK -> "ENTER"
        TvKey.BACK -> "BACK"
        TvKey.HOME -> "HOME"
        TvKey.PLAY_PAUSE -> "PLAY"
        else -> key.name
    }

    private fun obj(message: String): JsonObject? = runCatching { json.parseToJsonElement(message).jsonObject }.getOrNull()
}
