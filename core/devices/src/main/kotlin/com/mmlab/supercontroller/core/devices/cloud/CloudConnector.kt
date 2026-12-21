package com.mmlab.supercontroller.core.devices.cloud

import com.mmlab.supercontroller.core.devices.Connector
import com.mmlab.supercontroller.core.devices.Link
import com.mmlab.supercontroller.core.devices.Paired
import com.mmlab.supercontroller.core.devices.Remote
import com.mmlab.supercontroller.core.domain.automation.ActionResult
import com.mmlab.supercontroller.core.domain.automation.RunReason
import com.mmlab.supercontroller.core.domain.devices.CloudApi
import com.mmlab.supercontroller.core.domain.devices.CloudReply
import com.mmlab.supercontroller.core.domain.devices.DeviceKind
import com.mmlab.supercontroller.core.domain.devices.Platform

/**
 * منصة سحابية (SmartThings أو Tuya) عبر الخادم. لا سر على الهاتف: الرموز على الخادم مشفّرة.
 * القوائم تُحفظ دقيقتين لأن كل طلب يمر بالخادم، والتحديث الدوري كل 30 ثانية.
 */
class CloudConnector(override val platform: Platform, private val api: CloudApi, private val clock: () -> Long = System::currentTimeMillis) : Connector {
    private var devices: Pair<Long, List<Remote>>? = null
    private var sceneCache: Pair<Long, List<Remote>>? = null

    override suspend fun list(link: Link, secret: String?): List<Remote>? {
        devices?.takeIf { clock() - it.first < CACHE_MS }?.let { return it.second }
        val r = api.devices(platform) as? CloudReply.Ok ?: return null
        return r.value.map { Remote(it.id, it.name, kindOf(it.kind), it.on) }.also { devices = clock() to it }
    }

    override suspend fun power(link: Link, secret: String?, device: Paired, on: Boolean): ActionResult =
        send(device.remoteId, ATTR_POWER, if (on) "on" else "off").also { if (it == ActionResult.Done) devices = null }

    /** السطوع (0..100) لـ SmartThings فقط؛ رموز السطوع في Tuya تختلف بين الأجهزة فلا نخمّنها. */
    override suspend fun setValue(link: Link, secret: String?, device: Paired, attribute: String, value: String): ActionResult {
        val level = value.toIntOrNull()?.coerceIn(0, MAX_LEVEL)
        return if (attribute == "brightness" && level != null && platform == Platform.SMARTTHINGS) {
            send(device.remoteId, "level", level.toString())
        } else {
            ActionResult.Failed(RunReason.UNKNOWN)
        }
    }

    override suspend fun scenes(link: Link, secret: String?): List<Remote> {
        sceneCache?.takeIf { clock() - it.first < CACHE_MS }?.let { return it.second }
        val r = api.scenes(platform) as? CloudReply.Ok ?: return emptyList()
        return r.value.map { (id, name) -> Remote(id, name, DeviceKind.OTHER) }.also { sceneCache = clock() to it }
    }

    override suspend fun runScene(link: Link, secret: String?, sceneId: String): ActionResult = api.runScene(platform, sceneId).toAction()

    /** آخر جهاز حُذف: نلغي الربط على الخادم فتُحذف الرموز المشفّرة. */
    override suspend fun forget(link: Link) {
        devices = null
        sceneCache = null
        api.unlink(platform)
    }

    /** يُفرغ الذاكرة المؤقتة (بعد ربط جديد). */
    fun invalidate() {
        devices = null
        sceneCache = null
    }

    private suspend fun send(id: String, attribute: String, value: String) = api.command(platform, id, attribute, value).toAction()

    private fun CloudReply<*>.toAction(): ActionResult = when (this) {
        is CloudReply.Ok -> ActionResult.Done
        CloudReply.Relink -> ActionResult.Failed(RunReason.ACCOUNT_RELINK)
        CloudReply.Unreachable -> ActionResult.Failed(RunReason.NETWORK)
    }

    companion object {
        const val ATTR_POWER = "power"
        private const val CACHE_MS = 120_000L
        private const val MAX_LEVEL = 100

        fun kindOf(name: String): DeviceKind = DeviceKind.entries.firstOrNull { it.name == name } ?: DeviceKind.OTHER
    }
}
