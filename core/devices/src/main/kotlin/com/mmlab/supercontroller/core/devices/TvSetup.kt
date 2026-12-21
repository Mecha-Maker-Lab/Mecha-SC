package com.mmlab.supercontroller.core.devices

import android.content.Context
import com.mmlab.supercontroller.core.domain.devices.DeviceKind
import com.mmlab.supercontroller.core.domain.devices.Platform
import com.mmlab.supercontroller.core.domain.repo.CredentialRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * اقتران أجهزة التلفاز: الموافقة تتم على شاشة التلفاز، والرمز أو المفتاح مشفّر في مخزن Tink،
 * وبصمة الشهادة وعنوان MAC في extra. لا يُحفظ شيء قبل أن يؤكد المستخدم في شاشة الاختيار.
 */
@Singleton
class TvSetup @Inject constructor(
    @ApplicationContext private val context: Context,
    private val credentials: CredentialRepository,
    private val samsung: SamsungConnector,
    private val webOs: WebOsConnector,
    private val androidTv: AndroidTvConnector,
    private val fireTv: FireTvConnector,
) {
    val connectors: List<Connector> get() = listOf(samsung, webOs, androidTv, fireTv)

    /** Samsung: ينتظر ضغط «سماح» على التلفاز ثم يحفظ الرمز. */
    suspend fun addSamsung(host: String, name: String = "Samsung TV"): LinkResult = tv(host) { h ->
        val p = samsung.pair(h) ?: return@tv LinkResult.Unreachable
        val link = newLink(Platform.SAMSUNG_TV, p.name ?: name, h, extra = tvExtra(p.pin, p.mac))
        credentials.put(link.secretKey, p.token)
        LinkResult.Ready(link, listOf(Remote(SamsungConnector.TV_ID, link.name, DeviceKind.TV)))
    }

    /** LG webOS: ينتظر قبول الطلب على التلفاز ثم يحفظ مفتاح العميل. */
    suspend fun addWebOs(host: String, name: String = "LG TV"): LinkResult = tv(host) { h ->
        val p = webOs.pair(h) ?: return@tv LinkResult.Unreachable
        val link = newLink(Platform.LG_WEBOS, name, h, extra = tvExtra(p.pin, p.mac))
        credentials.put(link.secretKey, p.clientKey)
        LinkResult.Ready(link, listOf(Remote(WebOsConnector.TV_ID, link.name, DeviceKind.TV)))
    }

    /** Android TV خطوة 1: يعرض التلفاز رمزًا من 6 خانات. */
    suspend fun startAndroidTv(host: String): LinkResult = tv(host) { h ->
        if (androidTv.startPairing(h)) LinkResult.EnterCode else LinkResult.Unreachable
    }

    /** Android TV خطوة 2: الرمز المكتوب. البصمة تُحفظ لتثبيت شهادة التلفاز في كل اتصال لاحق. */
    suspend fun finishAndroidTv(host: String, code: String, name: String = "Android TV"): LinkResult = tv(host) { h ->
        val pin = androidTv.finishPairing(h, code.trim()) ?: return@tv LinkResult.BadCredentials
        val link = newLink(Platform.ANDROID_TV, name, h, extra = mapOf("pin" to pin))
        LinkResult.Ready(link, listOf(Remote(AndroidTvConnector.TV_ID, link.name, DeviceKind.TV)))
    }

    /** Fire TV: يحتاج «تصحيح ADB» مفعّلًا، ثم قبول المفتاح على التلفاز. */
    suspend fun addFireTv(host: String, name: String = "Fire TV"): LinkResult = tv(host) { h ->
        if (!fireTv.pair(h)) return@tv LinkResult.Unreachable
        val link = newLink(Platform.FIRE_TV, name, h)
        LinkResult.Ready(link, listOf(Remote(FireTvConnector.TV_ID, link.name, DeviceKind.TV)))
    }

    private suspend fun tv(host: String, block: suspend (String) -> LinkResult): LinkResult {
        val h = host.trim()
        return when {
            h.isEmpty() -> LinkResult.Invalid
            !LocalNetwork.granted(context) -> LinkResult.NeedsPermission
            else -> block(h)
        }
    }

    private fun tvExtra(pin: String?, mac: String?) = buildMap {
        pin?.let { put("pin", it) }
        mac?.let { put("mac", it) }
    }
}
