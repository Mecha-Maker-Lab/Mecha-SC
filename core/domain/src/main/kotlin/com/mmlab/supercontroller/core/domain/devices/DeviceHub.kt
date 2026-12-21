package com.mmlab.supercontroller.core.domain.devices

import com.mmlab.supercontroller.core.domain.automation.ActionResult
import com.mmlab.supercontroller.core.domain.automation.TriggerEvent
import kotlinx.coroutines.flow.Flow

/** منصة الجهاز الذكي. كل منصة تتصل مباشرة من الهاتف أو عبر خادمنا (لا جسر وسيط). */
enum class Platform {
    GOOGLE_HOME,
    TUYA,
    SMARTTHINGS,
    HUE,
    HOME_ASSISTANT,
    MQTT,
    WAKE_ON_LAN,
    ANDROID_TV,
    FIRE_TV,
    ROKU,
    LG_WEBOS,
    SAMSUNG_TV,
    IR,
    BLE,
    PC_HID,
    WEBHOOK,
}

/** نوع الجهاز لعرض الأيقونة والإجراءات المناسبة. */
enum class DeviceKind { LIGHT, PLUG, SWITCH, TV, SPEAKER, AC, FAN, LOCK, SENSOR, COMPUTER, OTHER }

/** جهاز مقترن (بلا أي بيانات اعتماد: تلك في مخزن Tink تحت مفتاح الجهاز). */
data class Device(
    val id: String,
    val name: String,
    val platform: Platform,
    val kind: DeviceKind,
    val room: String = "",
    val on: Boolean? = null,
    val reachable: Boolean = true,
)

/** مشهد من المنصة (Home Assistant / Hue / SmartThings). */
data class Scene(val id: String, val name: String, val platform: Platform)

/**
 * محور الأجهزة: ما تحتاجه الأتمتة وميكا وشاشة الأجهزة. التنفيذ في وحدة الأجهزة،
 * وأحداث الحالة تصل كـ [TriggerEvent.DeviceStateChanged] و[TriggerEvent.BeaconChanged].
 */
interface DeviceHub {
    val devices: Flow<List<Device>>
    val scenes: Flow<List<Scene>>
    val events: Flow<TriggerEvent>
    suspend fun power(deviceId: String, on: Boolean): ActionResult
    suspend fun runScene(sceneId: String): ActionResult
    suspend fun setValue(deviceId: String, attribute: String, value: String): ActionResult

    /** يقرأ الحالة والمشاهد من المنصات الآن (للشاشات التي تحتاج قائمة حديثة). */
    suspend fun refresh() = Unit

    /** حذف كل الأجهزة وأسرارها (من «مسح بيانات هذا الهاتف»). */
    suspend fun forgetAll()
}
