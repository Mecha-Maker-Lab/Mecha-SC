// قيم وحدود واضحة في سياقها
@file:Suppress("MagicNumber")

package com.mmlab.supercontroller.core.domain.automation

import com.mmlab.supercontroller.core.domain.control.ControlMethod
import java.time.DayOfWeek
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/** أيام الأسبوع تُحفظ برقم ISO (1 = الاثنين … 7 = الأحد) حتى يبقى الملف ثابتًا بين اللغات. */
object DayOfWeekSerializer : KSerializer<DayOfWeek> {
    override val descriptor = PrimitiveSerialDescriptor("DayOfWeek", PrimitiveKind.INT)
    override fun serialize(encoder: Encoder, value: DayOfWeek) = encoder.encodeInt(value.value)
    override fun deserialize(decoder: Decoder): DayOfWeek = DayOfWeek.of(decoder.decodeInt().coerceIn(1, 7))
}

typealias Day =
    @Serializable(with = DayOfWeekSerializer::class)
    DayOfWeek

/**
 * أتمتة واحدة: مُشغِّل واحد ← شروط اختيارية ← قائمة إجراءات مرتبة بتأخير اختياري.
 * تعمل على الهاتف فقط. المعرّف UUID والأوقات UTC بالمللي ثانية (قابلة للمزامنة).
 */
@Serializable
data class Automation(
    val id: String,
    val name: String,
    val trigger: Trigger,
    val conditions: List<Condition> = emptyList(),
    val actions: List<ActionStep>,
    val enabled: Boolean = true,
    val cooldownMinutes: Int = 0,
    val oncePerDay: Boolean = false,
    val notifyOnRun: Boolean = false,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
)

/** خطوة إجراء مع تأخير قبلها بالثواني. */
@Serializable
data class ActionStep(val action: Action, val delaySeconds: Int = 0)

/** نوع الشروق أو الغروب. */
@Serializable
enum class SunEventType { SUNRISE, SUNSET }

/** المُشغِّلات. لا يوجد مُشغِّل موقع/سياج جغرافي عمدًا. */
@Serializable
sealed interface Trigger {
    // الوقت
    @Serializable
    @SerialName("TimeOfDay")
    data class TimeOfDay(val hour: Int, val minute: Int, val days: Set<Day> = DayOfWeek.entries.toSet()) : Trigger

    @Serializable
    @SerialName("Sun")
    data class Sun(val type: SunEventType, val cityId: String, val offsetMinutes: Int = 0, val days: Set<Day> = DayOfWeek.entries.toSet()) : Trigger

    @Serializable
    @SerialName("Countdown")
    data class Countdown(val minutes: Int) : Trigger

    // الاتصال
    @Serializable
    @SerialName("BluetoothDevice")
    data class BluetoothDevice(val address: String, val name: String, val connected: Boolean) : Trigger

    @Serializable
    @SerialName("WifiNetwork")
    data class WifiNetwork(val ssid: String, val joined: Boolean) : Trigger

    @Serializable
    @SerialName("Charging")
    data class Charging(val started: Boolean) : Trigger

    @Serializable
    @SerialName("Battery")
    data class Battery(val below: Boolean, val percent: Int) : Trigger

    @Serializable
    @SerialName("NfcTag")
    data class NfcTag(val tagId: String) : Trigger

    // التطبيقات والهاتف
    @Serializable
    @SerialName("AppEvent")
    data class AppEvent(val packageName: String, val opened: Boolean) : Trigger

    @Serializable
    @SerialName("NotificationFrom")
    data class NotificationFrom(val packageName: String) : Trigger

    @Serializable
    @SerialName("Screen")
    data class Screen(val on: Boolean) : Trigger

    @Serializable
    @SerialName("IncomingCall")
    data object IncomingCall : Trigger

    // المنزل الذكي
    @Serializable
    @SerialName("DeviceState")
    data class DeviceState(val deviceId: String, val attribute: String, val value: String) : Trigger

    @Serializable
    @SerialName("BleProximity")
    data class BleProximity(val beaconId: String, val near: Boolean) : Trigger
}

/** الشروط («فقط إذا»). */
@Serializable
sealed interface Condition {
    /** نافذة زمنية بالدقائق من منتصف الليل؛ تدعم العبور فوق منتصف الليل (22:00 ← 06:00). */
    @Serializable
    @SerialName("TimeWindow")
    data class TimeWindow(val startMinute: Int, val endMinute: Int) : Condition

    @Serializable
    @SerialName("Weekdays")
    data class Weekdays(val days: Set<Day>) : Condition

    @Serializable
    @SerialName("BatteryRange")
    data class BatteryRange(val min: Int, val max: Int) : Condition

    @Serializable
    @SerialName("ConnectedDevice")
    data class ConnectedDevice(val address: String) : Condition

    @Serializable
    @SerialName("CurrentMode")
    data class CurrentMode(val modeId: String) : Condition
}

/** نوع مستوى الصوت. */
@Serializable
enum class VolumeStream { MEDIA, RING, ALARM, NOTIFICATION }

/** طرق HTTP المسموحة في Webhook. */
@Serializable
enum class HttpMethod { GET, POST, PUT, PATCH, DELETE }

/** الإجراءات. */
@Serializable
sealed interface Action {
    // الهاتف
    @Serializable
    @SerialName("OpenApp")
    data class OpenApp(val packageName: String) : Action

    @Serializable
    @SerialName("OpenUrl")
    data class OpenUrl(val url: String) : Action

    @Serializable
    @SerialName("ShowNotification")
    data class ShowNotification(val title: String, val text: String) : Action

    @Serializable
    @SerialName("Speak")
    data class Speak(val text: String) : Action

    @Serializable
    @SerialName("SetVolume")
    data class SetVolume(val stream: VolumeStream, val percent: Int) : Action

    @Serializable
    @SerialName("DoNotDisturb")
    data class DoNotDisturb(val on: Boolean) : Action

    @Serializable
    @SerialName("CopyText")
    data class CopyText(val text: String) : Action

    @Serializable
    @SerialName("Vibrate")
    data class Vibrate(val millis: Int) : Action

    // التحكم
    @Serializable
    @SerialName("ControlService")
    data class ControlService(val start: Boolean) : Action

    @Serializable
    @SerialName("SwitchProfile")
    data class SwitchProfile(val profileId: String) : Action

    @Serializable
    @SerialName("AutoScroll")
    data class AutoScroll(val start: Boolean) : Action

    @Serializable
    @SerialName("EnableMethod")
    data class EnableMethod(val method: ControlMethod, val enabled: Boolean) : Action

    // المنزل الذكي
    @Serializable
    @SerialName("DevicePower")
    data class DevicePower(val deviceId: String, val on: Boolean) : Action

    @Serializable
    @SerialName("RunScene")
    data class RunScene(val sceneId: String) : Action

    @Serializable
    @SerialName("SetDeviceValue")
    data class SetDeviceValue(val deviceId: String, val attribute: String, val value: String) : Action

    // Webhook: HTTPS للإنترنت، وHTTP على الشبكة المحلية فقط (UrlPolicy)
    @Serializable
    @SerialName("Webhook")
    data class Webhook(val method: HttpMethod, val url: String, val headers: Map<String, String> = emptyMap(), val body: String = "") : Action

    // عبر Shizuku فقط
    @Serializable
    @SerialName("ToggleWifi")
    data class ToggleWifi(val on: Boolean) : Action

    @Serializable
    @SerialName("ToggleBluetooth")
    data class ToggleBluetooth(val on: Boolean) : Action
}

/** نتيجة تشغيل في السجل. */
@Serializable
enum class RunOutcome { SUCCESS, FAILED, SKIPPED }

/** سبب التخطي أو الفشل (مفاتيح ثابتة تُترجم في الواجهة، لا نصوص). */
@Serializable
enum class RunReason {
    NONE,
    PAUSED,
    DISABLED,
    COOLDOWN,
    ALREADY_RAN_TODAY,
    CONDITIONS_NOT_MET,
    NO_TOKENS,
    PERMISSION_MISSING,
    DEVICE_UNREACHABLE,
    NETWORK,
    URL_NOT_ALLOWED,
    SHIZUKU_REQUIRED,
    BACKGROUND_START_BLOCKED,
    UNKNOWN,

    // انتهى ربط منصة سحابية ويلزم تسجيل دخول جديد
    ACCOUNT_RELINK,
}

/** سجل تشغيل واحد (يُحفظ 30 يومًا على الجهاز). */
@Serializable
data class RunRecord(val id: String, val automationId: String, val at: Long, val outcome: RunOutcome, val reason: RunReason)
