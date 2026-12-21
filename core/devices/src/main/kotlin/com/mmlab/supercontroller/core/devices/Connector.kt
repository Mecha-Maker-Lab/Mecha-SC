package com.mmlab.supercontroller.core.devices

import com.mmlab.supercontroller.core.domain.automation.ActionResult
import com.mmlab.supercontroller.core.domain.automation.RunReason
import com.mmlab.supercontroller.core.domain.devices.Platform

/** واجهة موحدة لكل منصة. [secret] هو سر الاتصال من مخزن Tink (أو null إن لم يلزم). */
interface Connector {
    val platform: Platform

    /** أجهزة المنصة الآن (مع حالة التشغيل إن عُرفت). */
    suspend fun list(link: Link, secret: String?): List<Remote>?

    suspend fun power(link: Link, secret: String?, device: Paired, on: Boolean): ActionResult

    suspend fun setValue(link: Link, secret: String?, device: Paired, attribute: String, value: String): ActionResult = ActionResult.Failed(RunReason.UNKNOWN)

    suspend fun scenes(link: Link, secret: String?): List<Remote> = emptyList()

    suspend fun runScene(link: Link, secret: String?, sceneId: String): ActionResult = ActionResult.Failed(RunReason.UNKNOWN)

    /** حُذف الاتصال: تنظيف خارج الهاتف إن لزم (المنصات السحابية تلغي الربط على الخادم). */
    suspend fun forget(link: Link) = Unit
}

/** تحويل نتيجة HTTP إلى نتيجة إجراء. */
internal fun HttpResult.toAction(): ActionResult = when (this) {
    is HttpResult.Ok -> if (code in 200..299) ActionResult.Done else ActionResult.Failed(RunReason.DEVICE_UNREACHABLE)
    HttpResult.NotAllowed -> ActionResult.Failed(RunReason.URL_NOT_ALLOWED)
    HttpResult.Unreachable -> ActionResult.Failed(RunReason.DEVICE_UNREACHABLE)
}

/** رابط http للمضيف (IPv6 بين أقواس). */
internal fun hostUrl(host: String, port: Int = 0, scheme: String = "http"): String {
    val h = if (host.contains(':') && !host.startsWith("[")) "[$host]" else host
    return if (port > 0) "$scheme://$h:$port" else "$scheme://$h"
}
