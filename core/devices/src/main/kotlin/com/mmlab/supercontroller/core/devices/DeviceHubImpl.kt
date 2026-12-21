package com.mmlab.supercontroller.core.devices

import android.content.Context
import com.mmlab.supercontroller.core.devices.cloud.CloudSetup
import com.mmlab.supercontroller.core.domain.automation.ActionResult
import com.mmlab.supercontroller.core.domain.automation.RunReason
import com.mmlab.supercontroller.core.domain.automation.TriggerEvent
import com.mmlab.supercontroller.core.domain.devices.BeaconSighting
import com.mmlab.supercontroller.core.domain.devices.Device
import com.mmlab.supercontroller.core.domain.devices.DeviceHub
import com.mmlab.supercontroller.core.domain.devices.DeviceKind
import com.mmlab.supercontroller.core.domain.devices.Platform
import com.mmlab.supercontroller.core.domain.devices.Scene
import com.mmlab.supercontroller.core.domain.repo.CredentialRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.isActive

/**
 * محور الأجهزة: يجمع كل الاتصالات المحلية في قائمة واحدة مرتبة بالغرف.
 * كل جهاز جديد يحتاج موافقة المستخدم ([confirm])، والأسرار مشفّرة في مخزن Tink.
 */
@Singleton
@Suppress("LongParameterList")
class DeviceHubImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: DevicesStore,
    private val credentials: CredentialRepository,
    hue: HueConnector,
    ha: HomeAssistantConnector,
    roku: RokuConnector,
    mqtt: MqttConnector,
    wol: WakeOnLanConnector,
    tvs: TvSetup,
    private val phone: PhoneConnectors,
    cloud: CloudSetup,
) : DeviceHub {
    private val hueConnector = hue
    private val haConnector = ha
    private val connectors: Map<Platform, Connector> =
        (listOf(hue, ha, roku, mqtt, wol) + tvs.connectors + phone.connectors + cloud.connectors).associateBy { it.platform }

    /** حالة التشغيل المعروفة لكل جهاز، والأجهزة التي لم تُجب في آخر تحديث. */
    private val power = MutableStateFlow<Map<String, Boolean?>>(emptyMap())
    private val unreachable = MutableStateFlow<Set<String>>(emptySet())
    private val sceneList = MutableStateFlow<List<Scene>>(emptyList())
    private val readings = MutableStateFlow<Map<String, Map<String, String>>>(emptyMap())

    override val devices: Flow<List<Device>> = combine(store.data, power, unreachable, readings) { data, on, down, values ->
        val links = data.links.associateBy { it.id }
        data.devices.mapNotNull { p ->
            val link = links[p.linkId] ?: return@mapNotNull null
            Device(p.id, p.name, link.platform, p.kind, p.room, on[p.id], p.id !in down, values[p.id].orEmpty())
        }.sortedWith(compareBy({ it.room.ifBlank { "\uFFFF" } }, { it.name }))
    }

    override val scenes: Flow<List<Scene>> = sceneList

    /** تحديث دوري (كل 30 ثانية) ما دام هناك من يستمع: تغيّر حالة جهاز يصبح حدث مُشغِّل. */
    override val events: Flow<TriggerEvent> = flow {
        var last = power.value
        while (currentCoroutineContext().isActive) {
            refresh()
            val now = power.value
            now.forEach { (id, on) ->
                if (on != null && last[id] != null && last[id] != on) emit(TriggerEvent.DeviceStateChanged(id, ATTR_POWER, if (on) "on" else "off"))
            }
            last = now
            delay(POLL_MS)
        }
    }

    /** يقرأ حالة كل الأجهزة والمشاهد من منصاتها. */
    override suspend fun refresh() {
        val data = store.current()
        val lan = LocalNetwork.granted(context)
        val on = mutableMapOf<String, Boolean?>()
        val down = mutableSetOf<String>()
        val values = mutableMapOf<String, Map<String, String>>()
        val scenes = mutableListOf<Scene>()
        // بلا إذن الشبكة المحلية تُتخطّى الاتصالات المحلية وتبقى أجهزة الهاتف (IR وBLE)
        data.links.filter { lan || !needsLan(it) }.forEach { link ->
            val c = connectors[link.platform] ?: return@forEach
            val secret = credentials.get(link.secretKey)
            val remotes = c.list(link, secret)
            data.devices.filter { it.linkId == link.id }.forEach { p ->
                val r = remotes?.firstOrNull { it.remoteId == p.remoteId }
                if (remotes == null) down += p.id else on[p.id] = r?.on
                r?.readings?.takeIf { it.isNotEmpty() }?.let { values[p.id] = it }
            }
            c.scenes(link, secret).forEach { scenes += Scene("${link.id}/${it.remoteId}", it.name, link.platform) }
        }
        power.value = on
        unreachable.value = down
        readings.value = values
        sceneList.value = scenes
    }

    override suspend fun power(deviceId: String, on: Boolean): ActionResult = withDevice(deviceId) { c, link, secret, p ->
        c.power(link, secret, p, on).also { if (it == ActionResult.Done) power.value = power.value + (p.id to on) }
    }

    override suspend fun setValue(deviceId: String, attribute: String, value: String): ActionResult =
        withDevice(deviceId) { c, link, secret, p -> c.setValue(link, secret, p, attribute, value) }

    override suspend fun runScene(sceneId: String): ActionResult {
        val linkId = sceneId.substringBefore('/')
        val link = store.current().links.firstOrNull { it.id == linkId } ?: return ActionResult.Failed(RunReason.DEVICE_UNREACHABLE)
        if (needsLan(link) && !LocalNetwork.granted(context)) return ActionResult.Failed(RunReason.PERMISSION_MISSING)
        val c = connectors[link.platform] ?: return ActionResult.Failed(RunReason.UNKNOWN)
        return c.runScene(link, credentials.get(link.secretKey), sceneId.substringAfter('/'))
    }

    private suspend fun withDevice(deviceId: String, block: suspend (Connector, Link, String?, Paired) -> ActionResult): ActionResult {
        val data = store.current()
        val p = data.devices.firstOrNull { it.id == deviceId }
        val link = p?.let { d -> data.links.firstOrNull { it.id == d.linkId } }
        val c = link?.let { connectors[it.platform] }
        return when {
            p == null || link == null || c == null -> ActionResult.Failed(RunReason.DEVICE_UNREACHABLE)
            needsLan(link) && !LocalNetwork.granted(context) -> ActionResult.Failed(RunReason.PERMISSION_MISSING)
            else -> block(c, link, credentials.get(link.secretKey), p)
        }
    }

    override fun scanBeacons(): Flow<BeaconSighting> = phone.scanner.nearby()

    override fun proximity(beaconIds: Set<String>): Flow<TriggerEvent> = phone.scanner.proximity(beaconIds)

    // ——— الإعداد والاقتران (من شاشة الأجهزة) ———

    private suspend fun ready(link: Link, secret: String?): LinkResult {
        val remotes = connectors.getValue(link.platform).list(link, secret) ?: return LinkResult.Unreachable
        return LinkResult.Ready(link, remotes)
    }

    /** جسر Hue: يجب أن يضغط المستخدم زر الجسر قبل هذه الخطوة بثوانٍ. */
    suspend fun pairHue(host: String, name: String = "Hue"): LinkResult {
        if (!LocalNetwork.granted(context)) return LinkResult.NeedsPermission
        return when (val r = hueConnector.pair(host.trim())) {
            is PairOutcome.Paired -> ready(newLink(Platform.HUE, name, host.trim()), r.secret).also {
                if (it is LinkResult.Ready) credentials.put(it.link.secretKey, r.secret)
            }

            PairOutcome.PressButton -> LinkResult.PressBridgeButton

            PairOutcome.NotAllowed -> LinkResult.NotAllowed

            PairOutcome.Unreachable -> LinkResult.Unreachable
        }
    }

    suspend fun addHomeAssistant(url: String, token: String): LinkResult {
        val base = url.trim().trimEnd('/')
        if (base.isEmpty() || token.isBlank()) return LinkResult.Invalid
        val link = newLink(Platform.HOME_ASSISTANT, "Home Assistant", base)
        if (needsLan(link) && !LocalNetwork.granted(context)) return LinkResult.NeedsPermission
        return when (val r = haConnector.check(base, token.trim())) {
            HttpResult.NotAllowed -> LinkResult.NotAllowed

            HttpResult.Unreachable -> LinkResult.Unreachable

            is HttpResult.Ok -> when (r.code) {
                HTTP_UNAUTHORIZED, HTTP_FORBIDDEN -> LinkResult.BadCredentials
                in HTTP_OK_RANGE -> ready(link, token.trim()).also { if (it is LinkResult.Ready) credentials.put(link.secretKey, token.trim()) }
                else -> LinkResult.Unreachable
            }
        }
    }

    suspend fun addRoku(host: String, name: String = "Roku"): LinkResult {
        if (!LocalNetwork.granted(context)) return LinkResult.NeedsPermission
        return ready(newLink(Platform.ROKU, name, host.trim()), null)
    }

    suspend fun addWakeOnLan(name: String, mac: String, broadcast: String): LinkResult {
        if (name.isBlank() || WakeOnLanPacket.parseMac(mac) == null) return LinkResult.Invalid
        if (!LocalNetwork.granted(context)) return LinkResult.NeedsPermission
        return ready(newLink(Platform.WAKE_ON_LAN, name.trim(), mac.trim().uppercase(), extra = mapOf("broadcast" to broadcast.trim())), null)
    }

    /** زر MQTT: يرسل [onPayload] أو [offPayload] إلى [topic] على الوسيط. */
    @Suppress("LongParameterList")
    suspend fun addMqtt(
        name: String,
        host: String,
        port: Int,
        tls: Boolean,
        topic: String,
        onPayload: String,
        offPayload: String,
        user: String,
        password: String,
    ): LinkResult {
        if (name.isBlank() || host.isBlank() || topic.isBlank()) return LinkResult.Invalid
        if (!LocalNetwork.granted(context)) return LinkResult.NeedsPermission
        val link = newLink(
            Platform.MQTT,
            name.trim(),
            host.trim(),
            port,
            mapOf(
                "topic" to topic.trim(),
                "onPayload" to onPayload,
                "offPayload" to offPayload,
                "user" to user.trim(),
                "tls" to tls.toString(),
                "kind" to DeviceKind.SWITCH.name,
            ),
        )
        if (password.isNotEmpty()) credentials.put(link.secretKey, password)
        return ready(link, password.ifEmpty { null })
    }

    /** موافقة المستخدم على الأجهزة المختارة: الآن فقط تُحفظ. */
    suspend fun confirm(link: Link, chosen: List<Remote>) {
        if (chosen.isEmpty()) {
            // لم يختر شيئًا لاتصال جديد: لا يبقى سر على الهاتف ولا ربط على الخادم
            if (store.current().links.none { it.id == link.id }) {
                credentials.remove(link.secretKey)
                connectors[link.platform]?.forget(link)
            }
            return
        }
        store.update { d ->
            val links = d.links.filterNot { it.id == link.id } + link
            val devices = d.devices.filterNot { it.linkId == link.id } + chosen.map { Paired(link.id, it.remoteId, it.name, it.kind, it.room) }
            d.copy(links = links, devices = devices)
        }
        power.value = power.value + chosen.associate { "${link.id}/${it.remoteId}" to it.on }
        readings.value = readings.value + chosen.filter { it.readings.isNotEmpty() }.associate { "${link.id}/${it.remoteId}" to it.readings }
    }

    /** تعديل الاسم (يُتجاهل الفارغ) والغرفة معًا. */
    suspend fun rename(deviceId: String, name: String, room: String) = edit(deviceId) {
        it.copy(name = name.trim().take(MAX_NAME).ifBlank { it.name }, room = room.trim().take(MAX_NAME))
    }

    private suspend fun edit(deviceId: String, change: (Paired) -> Paired) = store.update { d ->
        d.copy(
            devices = d.devices.map {
                if (it.id ==
                    deviceId
                ) {
                    change(it)
                } else {
                    it
                }
            },
        )
    }

    /** حذف جهاز؛ وإن كان آخر جهاز في اتصاله يُحذف الاتصال وسرّه. */
    suspend fun remove(deviceId: String) {
        var orphan: Link? = null
        store.update { d ->
            val devices = d.devices.filterNot { it.id == deviceId }
            val used = devices.map { it.linkId }.toSet()
            orphan = d.links.firstOrNull { it.id !in used }
            d.copy(links = d.links.filter { it.id in used }, devices = devices)
        }
        orphan?.let {
            credentials.remove(it.secretKey)
            connectors[it.platform]?.forget(it)
        }
    }

    override suspend fun forgetAll() {
        store.current().links.forEach { connectors[it.platform]?.forget(it) }
        credentials.removePrefix("dev:")
        store.update { DevicesData() }
    }

    companion object {
        const val ATTR_POWER = "power"
        private const val POLL_MS = 30_000L
        private const val MAX_NAME = 40
        private const val HTTP_UNAUTHORIZED = 401
        private const val HTTP_FORBIDDEN = 403
        private val HTTP_OK_RANGE = 200..299
    }
}

/** Home Assistant عبر HTTPS عام وأجهزة الهاتف (IR وBLE والكمبيوتر) والمنصات السحابية لا تحتاج إذن الشبكة المحلية؛ كل ما عداها محلي. */
private fun needsLan(link: Link) = link.platform !in NO_LAN && !(link.platform == Platform.HOME_ASSISTANT && link.host.startsWith("https://", true))

private val NO_LAN = setOf(Platform.IR, Platform.BLE, Platform.PC_HID, Platform.SMARTTHINGS, Platform.TUYA)
