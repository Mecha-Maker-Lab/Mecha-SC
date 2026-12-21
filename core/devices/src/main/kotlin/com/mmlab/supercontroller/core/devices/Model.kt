package com.mmlab.supercontroller.core.devices

import com.mmlab.supercontroller.core.domain.devices.DeviceKind
import com.mmlab.supercontroller.core.domain.devices.Platform
import java.util.UUID
import kotlinx.serialization.Serializable

/**
 * اتصال بمنصة: جسر Hue، خادم Home Assistant، وسيط MQTT، تلفاز Roku، أو جهاز Wake-on-LAN.
 * لا يحوي أي سر: الأسرار في مخزن Tink تحت المفتاح [secretKey].
 */
@Serializable
data class Link(val id: String, val platform: Platform, val name: String, val host: String, val port: Int = 0, val extra: Map<String, String> = emptyMap()) {
    val secretKey: String get() = "dev:$id"
}

/** اتصال جديد بمعرّف عشوائي قصير. */
internal fun newLink(platform: Platform, name: String, host: String, port: Int = 0, extra: Map<String, String> = emptyMap()) =
    Link(UUID.randomUUID().toString().take(LINK_ID_LENGTH), platform, name, host, port, extra)

private const val LINK_ID_LENGTH = 8

/** جهاز وافق المستخدم على إضافته. المعرّف ثابت: معرّف الاتصال + معرّف الجهاز في المنصة. */
@Serializable
data class Paired(
    val linkId: String,
    val remoteId: String,
    val name: String,
    val kind: DeviceKind,
    val room: String = "",
    val extra: Map<String, String> = emptyMap(),
) {
    val id: String get() = "$linkId/$remoteId"
}

/** كل ما يُحفظ عن الأجهزة (بلا أسرار). */
@Serializable
data class DevicesData(val links: List<Link> = emptyList(), val devices: List<Paired> = emptyList())

/** جهاز كما تعرضه المنصة قبل أن يؤكد المستخدم إضافته. */
data class Remote(
    val remoteId: String,
    val name: String,
    val kind: DeviceKind,
    val on: Boolean? = null,
    val room: String = "",
    val readings: Map<String, String> = emptyMap(),
)

/** نتيجة إعداد اتصال جديد. */
sealed interface LinkResult {
    /** نجح: هذه أجهزة المنصة ليختار المستخدم منها. */
    data class Ready(val link: Link, val remotes: List<Remote>) : LinkResult

    /** جسر Hue ينتظر ضغط زره. */
    data object PressBridgeButton : LinkResult

    /** Android TV يعرض رمزًا ينتظر كتابته. */
    data object EnterCode : LinkResult

    /** جهاز Bluetooth بلا خدمة GATT قياسية ندعمها. */
    data object NoStandardServices : LinkResult
    data object BadCredentials : LinkResult
    data object Unreachable : LinkResult
    data object NotAllowed : LinkResult
    data object NeedsPermission : LinkResult
    data object Invalid : LinkResult
}

/** جهاز ظهر في البحث على الشبكة. */
data class Found(val platform: Platform, val name: String, val host: String, val port: Int = 0)
