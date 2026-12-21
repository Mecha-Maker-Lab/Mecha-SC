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
import java.net.URLEncoder
import java.util.Base64
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/**
 * تلفاز Samsung (Tizen) عبر واجهته المحلية: WebSocket آمن على المنفذ 8002. عند أول اتصال يطلب التلفاز
 * الموافقة على شاشته، ثم يعطي رمزًا يُحفظ مشفّرًا. التشغيل من الإيقاف عبر Wake-on-LAN بعنوان MAC المحفوظ.
 */
class SamsungConnector @Inject constructor(private val http: LanHttp, @IoDispatcher private val io: CoroutineDispatcher) : Connector {
    override val platform = Platform.SAMSUNG_TV

    /** نتيجة الاقتران: الرمز وبصمة الشهادة وعنوان MAC (إن عُرف). */
    data class Pairing(val token: String, val pin: String, val mac: String?, val name: String?)

    /** يفتح الاتصال وينتظر موافقة المستخدم على التلفاز (حتى 30 ثانية). */
    suspend fun pair(host: String): Pairing? = withContext(io) {
        val info = info(host)
        val trust = PinnedTrust(null)
        runCatching {
            open(host, trust, null, PAIR_TIMEOUT_MS).use { ws ->
                val token = SamsungParse.token(ws.receiveText()) ?: return@use null
                Pairing(token, trust.seen ?: return@use null, info?.mac, info?.name)
            }
        }.getOrNull()
    }

    override suspend fun list(link: Link, secret: String?): List<Remote>? {
        val on = info(link.host) != null
        return listOf(Remote(TV_ID, link.name, DeviceKind.TV, on))
    }

    override suspend fun power(link: Link, secret: String?, device: Paired, on: Boolean): ActionResult {
        val isOn = info(link.host) != null
        return when {
            on == isOn -> ActionResult.Done
            on -> wake(link)
            else -> key(link, secret, TvKey.POWER)
        }
    }

    override suspend fun setValue(link: Link, secret: String?, device: Paired, attribute: String, value: String): ActionResult {
        val k = TvKey.parse(value)
        return if (attribute == TvKey.ATTRIBUTE && k != null) key(link, secret, k) else ActionResult.Failed(RunReason.UNKNOWN)
    }

    private suspend fun wake(link: Link): ActionResult {
        val mac = link.extra["mac"] ?: return ActionResult.Failed(RunReason.DEVICE_UNREACHABLE)
        return WakeOnLanSender.send(mac, link.extra["broadcast"].orEmpty(), io)
    }

    private suspend fun key(link: Link, secret: String?, key: TvKey): ActionResult = withContext(io) {
        val pin = link.extra["pin"] ?: return@withContext ActionResult.Failed(RunReason.PERMISSION_MISSING)
        try {
            open(link.host, PinnedTrust(pin), secret, LanSocket.READ_TIMEOUT_MS).use { ws ->
                if (SamsungParse.token(ws.receiveText()) == null) return@use ActionResult.Failed(RunReason.PERMISSION_MISSING)
                ws.sendText(SamsungParse.keyCommand(key))
                ActionResult.Done
            }
        } catch (_: IOException) {
            ActionResult.Failed(RunReason.DEVICE_UNREACHABLE)
        }
    }

    private fun open(host: String, trust: PinnedTrust, token: String?, timeout: Int): WebSocket {
        val name = Base64.getEncoder().encodeToString(APP_NAME.toByteArray())
        val path = "/api/v2/channels/samsung.remote.control?name=${URLEncoder.encode(name, "UTF-8")}" +
            (token?.let { "&token=${URLEncoder.encode(it, "UTF-8")}" } ?: "")
        return WebSocket.handshake(LanSocket.tls(host, PORT, trust, readTimeout = timeout), host, PORT, path)
    }

    // معلومات التلفاز (المنفذ 8001، HTTP عادي): يجيب فقط وهو يعمل
    private suspend fun info(host: String): SamsungParse.Info? {
        val r = http.request("GET", "${hostUrl(host, INFO_PORT)}/api/v2/") as? HttpResult.Ok ?: return null
        return if (r.code in 200..299) SamsungParse.info(r.body) else null
    }

    companion object {
        const val PORT = 8002
        const val INFO_PORT = 8001
        const val TV_ID = "tv"
        const val APP_NAME = "Super Controller"
        private const val PAIR_TIMEOUT_MS = 30_000
    }
}

/** تحليل رسائل Samsung (خالص، يُختبر وحده). */
object SamsungParse {
    private val json = Json { ignoreUnknownKeys = true }

    data class Info(val name: String?, val mac: String?)

    /** رمز الوصول من رسالة ms.channel.connect، أو null إن رفض المستخدم أو لم يصل رمز. */
    fun token(message: String?): String? {
        val o = message?.let { runCatching { json.parseToJsonElement(it).jsonObject }.getOrNull() } ?: return null
        if ((o["event"] as? JsonPrimitive)?.contentOrNull != "ms.channel.connect") return null
        val data = o["data"] as? JsonObject
        // بعض الطرازات لا ترسل رمزًا جديدًا إن كان الرمز المرسل صالحًا
        return (data?.get("token") as? JsonPrimitive)?.contentOrNull ?: ""
    }

    fun info(body: String): Info? {
        val device = runCatching { json.parseToJsonElement(body).jsonObject["device"] as? JsonObject }.getOrNull() ?: return null
        fun s(k: String) = (device[k] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        return Info(s("name"), s("wifiMac"))
    }

    fun code(key: TvKey): String = when (key) {
        TvKey.POWER -> "KEY_POWER"
        TvKey.HOME -> "KEY_HOME"
        TvKey.BACK -> "KEY_RETURN"
        TvKey.UP -> "KEY_UP"
        TvKey.DOWN -> "KEY_DOWN"
        TvKey.LEFT -> "KEY_LEFT"
        TvKey.RIGHT -> "KEY_RIGHT"
        TvKey.OK -> "KEY_ENTER"
        TvKey.PLAY_PAUSE -> "KEY_PLAY_BACK"
        TvKey.VOLUME_UP -> "KEY_VOLUP"
        TvKey.VOLUME_DOWN -> "KEY_VOLDOWN"
        TvKey.MUTE -> "KEY_MUTE"
        TvKey.CHANNEL_UP -> "KEY_CHUP"
        TvKey.CHANNEL_DOWN -> "KEY_CHDOWN"
    }

    fun keyCommand(key: TvKey): String = buildJsonObject {
        put("method", "ms.remote.control")
        put(
            "params",
            buildJsonObject {
                put("Cmd", "Click")
                put("DataOfCmd", code(key))
                put("Option", "false")
                put("TypeOfRemote", "SendRemoteKey")
            },
        )
    }.toString()
}
