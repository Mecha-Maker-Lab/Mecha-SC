package com.mmlab.supercontroller.core.devices.cloud

import com.mmlab.supercontroller.core.devices.Connector
import com.mmlab.supercontroller.core.devices.DevicesStore
import com.mmlab.supercontroller.core.devices.LinkResult
import com.mmlab.supercontroller.core.devices.newLink
import com.mmlab.supercontroller.core.domain.devices.CloudApi
import com.mmlab.supercontroller.core.domain.devices.Platform
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** العودة من صفحة تسجيل الدخول عبر supercontroller://cloud: نجاح لمنصة، أو رمز خطأ من الخادم. */
data class CloudReturn(val platform: Platform?, val ok: Boolean, val code: String = "")

/**
 * ربط SmartThings وTuya: تسجيل الدخول في المتصفح لدى المنصة نفسها، والخادم يحفظ الرموز مشفّرة.
 * بعد العودة إلى التطبيق نعرض الأجهزة ليختار المستخدم، ولا يُحفظ شيء قبل موافقته.
 */
@Singleton
class CloudSetup @Inject constructor(private val api: CloudApi, private val store: DevicesStore) {
    private val byPlatform = listOf(Platform.SMARTTHINGS, Platform.TUYA).associateWith { CloudConnector(it, api) }

    val connectors: List<Connector> get() = byPlatform.values.toList()

    private val pending = MutableStateFlow<CloudReturn?>(null)

    /** آخر عودة من المتصفح لم تُعالج بعد. */
    val returns: StateFlow<CloudReturn?> = pending

    /** يستقبل رابط العودة من النشاط؛ النص يأتي من خارج التطبيق فلا نثق إلا بالقيم المعروفة. */
    fun onReturn(result: String?, platform: String?, code: String?) {
        val p = when (platform) {
            "tuya" -> Platform.TUYA
            "smartthings" -> Platform.SMARTTHINGS
            else -> null
        }
        pending.value = CloudReturn(p, result == "ok" && p != null, code.orEmpty().take(MAX_CODE))
    }

    fun consumed() {
        pending.value = null
    }

    /** المنصات المهيّأة على الخادم (فارغة في نسخة بلا خادم أو دون اتصال). */
    suspend fun platforms(): Set<Platform> = if (api.available) runCatching { api.platforms() }.getOrDefault(emptySet()) else emptySet()

    /** رابط تسجيل الدخول لدى المنصة. */
    suspend fun signInUrl(platform: Platform): String? = if (platform in byPlatform) api.start(platform) else null

    /** بعد العودة من المتصفح: يعيد استخدام اتصال المنصة إن وُجد (إعادة ربط)، ثم يجلب الأجهزة. */
    suspend fun finish(platform: Platform): LinkResult {
        val c = byPlatform[platform] ?: return LinkResult.Invalid
        c.invalidate()
        val link = store.current().links.firstOrNull { it.platform == platform } ?: newLink(platform, nameOf(platform), "")
        val remotes = c.list(link, null) ?: return LinkResult.Unreachable
        return LinkResult.Ready(link, remotes)
    }

    private fun nameOf(p: Platform) = if (p == Platform.TUYA) "Tuya" else "SmartThings"

    private companion object {
        const val MAX_CODE = 40
    }
}
