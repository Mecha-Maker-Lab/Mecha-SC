// قيم وحدود واضحة في سياقها
@file:Suppress("CyclomaticComplexMethod", "MagicNumber")

package com.mmlab.supercontroller.feature.automations

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.mmlab.supercontroller.core.control.PairedDevice
import com.mmlab.supercontroller.core.domain.automation.Action
import com.mmlab.supercontroller.core.domain.automation.Cities
import com.mmlab.supercontroller.core.domain.automation.Condition
import com.mmlab.supercontroller.core.domain.automation.HttpMethod
import com.mmlab.supercontroller.core.domain.automation.SunEventType
import com.mmlab.supercontroller.core.domain.automation.Trigger
import com.mmlab.supercontroller.core.domain.automation.VolumeStream
import com.mmlab.supercontroller.core.domain.control.ControlMethod
import com.mmlab.supercontroller.core.domain.devices.BeaconSighting
import com.mmlab.supercontroller.core.domain.devices.Device
import com.mmlab.supercontroller.core.domain.devices.DeviceKind
import com.mmlab.supercontroller.core.domain.devices.Platform
import com.mmlab.supercontroller.core.domain.devices.Scene
import com.mmlab.supercontroller.core.domain.devices.TvKey
import com.mmlab.supercontroller.core.domain.repo.QuickMode
import com.mmlab.supercontroller.designsystem.component.MechaChip
import com.mmlab.supercontroller.designsystem.component.MechaRadio
import com.mmlab.supercontroller.designsystem.component.MechaSlider
import com.mmlab.supercontroller.designsystem.component.PillButton
import com.mmlab.supercontroller.designsystem.component.PlainItem
import com.mmlab.supercontroller.designsystem.format.latinString
import com.mmlab.supercontroller.designsystem.theme.Oz
import com.mmlab.supercontroller.designsystem.theme.Spacing
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale
import java.util.UUID

/** أنواع المُشغِّلات كما تظهر في المحرر، مجمّعة. */
enum class TriggerKind(val label: Int, val group: Int) {
    TIME(R.string.t_time, 0),
    SUN(R.string.t_sun, 0),
    COUNTDOWN(R.string.t_countdown, 0),
    BT_ON(R.string.t_bt_on, 1),
    BT_OFF(R.string.t_bt_off, 1),
    WIFI_ON(R.string.t_wifi_on, 1),
    WIFI_OFF(R.string.t_wifi_off, 1),
    CHARGE_ON(R.string.t_charge_on, 1),
    CHARGE_OFF(R.string.t_charge_off, 1),
    BATTERY_BELOW(R.string.t_battery_below, 1),
    BATTERY_ABOVE(R.string.t_battery_above, 1),
    NFC(R.string.t_nfc, 1),
    APP_OPEN(R.string.t_app_open, 2),
    APP_CLOSE(R.string.t_app_close, 2),
    NOTIFICATION(R.string.t_notification, 2),
    SCREEN_ON(R.string.t_screen_on, 2),
    SCREEN_OFF(R.string.t_screen_off, 2),
    CALL(R.string.t_call, 2),
    DEVICE(R.string.t_device, 3),
    BLE(R.string.t_ble, 3),
}

enum class ConditionKind(val label: Int) {
    WINDOW(R.string.k_time_window),
    WEEKDAYS(R.string.k_weekdays),
    BATTERY(R.string.k_battery),
    DEVICE(R.string.k_device),
    MODE(R.string.k_mode),
}

enum class ActionKind(val label: Int, val group: Int) {
    OPEN_APP(R.string.x_open_app, 0),
    OPEN_URL(R.string.x_open_url, 0),
    NOTIFY(R.string.x_notify, 0),
    SPEAK(R.string.x_speak, 0),
    VOLUME(R.string.x_volume, 0),
    DND_ON(R.string.x_dnd_on, 0),
    DND_OFF(R.string.x_dnd_off, 0),
    COPY(R.string.x_copy, 0),
    VIBRATE(R.string.x_vibrate, 0),
    CONTROL_ON(R.string.x_control_on, 1),
    CONTROL_OFF(R.string.x_control_off, 1),
    PROFILE(R.string.x_profile, 1),
    SCROLL_ON(R.string.x_scroll_on, 1),
    SCROLL_OFF(R.string.x_scroll_off, 1),
    METHOD(R.string.x_method, 1),
    DEVICE_ON(R.string.x_device_on, 2),
    DEVICE_OFF(R.string.x_device_off, 2),
    SCENE(R.string.x_scene, 2),
    DEVICE_VALUE(R.string.x_device_value, 2),
    WEBHOOK(R.string.x_webhook, 3),
    WIFI(R.string.x_wifi, 3),
    BLUETOOTH(R.string.x_bluetooth, 3),
}

/** نوع القيمة المختارة، لإعادة فتح نموذجها. */
internal fun kindOf(t: Trigger): TriggerKind = TriggerKind.entries.first { it.label == AutoLabels.trigger(t) }

internal fun kindOf(a: Action): ActionKind = ActionKind.entries.first { it.label == AutoLabels.action(a) }

/** الأنواع التي تحتاج جهازًا مضافًا في «أجهزتي»؛ تُعطَّل مع شرح حتى يُضاف جهاز. */
val TriggerKind.needsDevice: Boolean get() = this == TriggerKind.DEVICE || this == TriggerKind.BLE
val ActionKind.needsDevice: Boolean get() = group == 2

/** نافذة نموذج عامة: عنوان، محتوى، «تم» يعيد القيمة أو null إن كانت ناقصة. */
@Composable
private fun <T> FormDialog(title: Int, onDismiss: () -> Unit, onDone: (T) -> Unit, build: () -> T?, content: @Composable () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) { content() } },
        confirmButton = { TextButton(onClick = { build()?.let(onDone) }) { Text(stringResource(R.string.ed_done)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.au_close)) } },
    )
}

@Composable
private fun DaysPicker(days: Set<DayOfWeek>, onChange: (Set<DayOfWeek>) -> Unit) {
    val locale = LocalContext.current.resources.configuration.locales[0] ?: Locale.getDefault()
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        // نبدأ بالأحد كما في أسبوع المنطقة
        (listOf(DayOfWeek.SUNDAY) + DayOfWeek.entries.filter { it != DayOfWeek.SUNDAY }).forEach { d ->
            MechaChip(selected = d in days, onClick = {
                onChange(
                    if (d in
                        days
                    ) {
                        days - d
                    } else {
                        days + d
                    },
                )
            }, label = { Text(d.getDisplayName(TextStyle.SHORT, locale)) })
        }
    }
}

@Composable
private fun <T> Choice(options: List<T>, selected: T, label: @Composable (T) -> String, onSelect: (T) -> Unit) {
    Column {
        options.forEach { o ->
            Row(
                Modifier.fillMaxWidth().selectable(selected = o == selected, role = Role.RadioButton, onClick = {
                    onSelect(o)
                }).padding(vertical = Spacing.xxs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MechaRadio(o == selected)
                Text(label(o), Modifier.padding(start = Spacing.sm), color = Oz.colors.ink)
            }
        }
    }
}

@Composable
private fun LabeledSlider(text: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Text(text, color = Oz.colors.ink)
    MechaSlider(value, onChange, range = range)
}

@Composable
private fun AppPicker(apps: List<LaunchableApp>, selected: String?, onPick: (String) -> Unit) {
    var q by remember { mutableStateOf("") }
    OutlinedTextField(q, { q = it }, label = { Text(stringResource(R.string.ed_search_app)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
    LazyColumn(Modifier.heightIn(max = 280.dp)) {
        items(AppList.filter(apps, q), key = { it.packageName }) { a ->
            PlainItem(Modifier.fillMaxWidth(), onClick = { onPick(a.packageName) }) {
                MechaRadio(a.packageName == selected)
                Text(a.label, Modifier.padding(start = Spacing.sm), color = Oz.colors.ink)
            }
        }
    }
}

@Composable
private fun DevicePicker(devices: List<PairedDevice>, selected: String?, onPick: (PairedDevice) -> Unit) {
    if (devices.isEmpty()) Text(stringResource(R.string.ed_no_paired), color = Oz.colors.inkMuted)
    devices.forEach { d ->
        PlainItem(Modifier.fillMaxWidth(), onClick = { onPick(d) }) {
            MechaRadio(d.address == selected)
            Text(d.name, Modifier.padding(start = Spacing.sm), color = Oz.colors.ink)
        }
    }
}

/** نموذج المُشغِّل حسب نوعه. */
@Composable
@Suppress("LongParameterList")
fun TriggerForm(
    kind: TriggerKind,
    apps: List<LaunchableApp>,
    devices: List<PairedDevice>,
    home: List<Device>,
    beacons: BeaconSearch,
    onDone: (Trigger) -> Unit,
    onDismiss: () -> Unit,
) {
    var hour by remember { mutableFloatStateOf(7f) }
    var minute by remember { mutableFloatStateOf(0f) }
    var days by remember { mutableStateOf(DayOfWeek.entries.toSet()) }
    var sun by remember { mutableStateOf(SunEventType.SUNSET) }
    var city by remember { mutableStateOf(Cities.all.first().id) }
    var offset by remember { mutableFloatStateOf(0f) }
    var number by remember { mutableFloatStateOf(if (kind == TriggerKind.COUNTDOWN) 30f else 20f) }
    var text by remember { mutableStateOf("") }
    var device by remember { mutableStateOf<PairedDevice?>(null) }
    var app by remember { mutableStateOf<String?>(null) }
    var homeDevice by remember { mutableStateOf<Device?>(null) }
    var on by remember { mutableStateOf(true) }
    var beacon by remember { mutableStateOf<String?>(null) }
    val build: () -> Trigger? = {
        when (kind) {
            TriggerKind.TIME -> Trigger.TimeOfDay(hour.toInt(), minute.toInt(), days)

            TriggerKind.SUN -> Trigger.Sun(sun, city, offset.toInt(), days)

            TriggerKind.COUNTDOWN -> Trigger.Countdown(number.toInt())

            TriggerKind.BT_ON, TriggerKind.BT_OFF -> device?.let { Trigger.BluetoothDevice(it.address, it.name, kind == TriggerKind.BT_ON) }

            TriggerKind.WIFI_ON, TriggerKind.WIFI_OFF -> text.trim().takeIf { it.isNotEmpty() }?.let { Trigger.WifiNetwork(it, kind == TriggerKind.WIFI_ON) }

            TriggerKind.CHARGE_ON -> Trigger.Charging(true)

            TriggerKind.CHARGE_OFF -> Trigger.Charging(false)

            TriggerKind.BATTERY_BELOW, TriggerKind.BATTERY_ABOVE -> Trigger.Battery(kind == TriggerKind.BATTERY_BELOW, number.toInt())

            TriggerKind.NFC -> Trigger.NfcTag(UUID.randomUUID().toString())

            TriggerKind.APP_OPEN, TriggerKind.APP_CLOSE -> app?.let { Trigger.AppEvent(it, kind == TriggerKind.APP_OPEN) }

            TriggerKind.NOTIFICATION -> app?.let { Trigger.NotificationFrom(it) }

            TriggerKind.SCREEN_ON -> Trigger.Screen(true)

            TriggerKind.SCREEN_OFF -> Trigger.Screen(false)

            TriggerKind.CALL -> Trigger.IncomingCall

            // حالة التشغيل هي ما تبلّغ عنه كل المنصات
            TriggerKind.DEVICE -> homeDevice?.let { Trigger.DeviceState(it.id, POWER, if (on) "on" else "off") }

            TriggerKind.BLE -> beacon?.let { Trigger.BleProximity(it, on) }
        }
    }
    FormDialog(kind.label, onDismiss, onDone, build) {
        when (kind) {
            TriggerKind.TIME -> {
                Text("%02d:%02d".format(Locale.ROOT, hour.toInt(), minute.toInt()), color = Oz.colors.ink)
                LabeledSlider(stringResource(R.string.ed_hour), hour, 0f..23f) { hour = it }
                LabeledSlider(stringResource(R.string.ed_minute), minute, 0f..59f) { minute = it }
                DaysPicker(days) { days = it }
            }

            TriggerKind.SUN -> {
                Choice(SunEventType.entries, sun, { stringResource(if (it == SunEventType.SUNRISE) R.string.ed_sunrise else R.string.ed_sunset) }) { sun = it }
                Text(stringResource(R.string.ed_city), color = Oz.colors.inkMuted)
                Choice(Cities.all.map { it.id }, city, { cityName(it) }) { city = it }
                LabeledSlider(latinString(R.string.ed_offset, offset.toInt()), offset, -180f..180f) { offset = it }
                DaysPicker(days) { days = it }
            }

            TriggerKind.COUNTDOWN -> LabeledSlider(latinString(R.string.ed_minutes, number.toInt()), number, 1f..240f) { number = it }

            TriggerKind.BT_ON, TriggerKind.BT_OFF -> DevicePicker(devices, device?.address) { device = it }

            TriggerKind.WIFI_ON, TriggerKind.WIFI_OFF -> {
                OutlinedTextField(text, { text = it.take(32) }, label = { Text(stringResource(R.string.ed_ssid)) }, singleLine = true)
                WifiPermission()
            }

            TriggerKind.BATTERY_BELOW, TriggerKind.BATTERY_ABOVE -> LabeledSlider(latinString(R.string.ed_percent, number.toInt()), number, 1f..99f) {
                number =
                    it
            }

            TriggerKind.NFC -> Text(stringResource(R.string.ed_nfc_hint), color = Oz.colors.ink)

            TriggerKind.APP_OPEN, TriggerKind.APP_CLOSE, TriggerKind.NOTIFICATION -> {
                if (kind == TriggerKind.NOTIFICATION) Text(stringResource(R.string.ed_notification_access), color = Oz.colors.inkMuted)
                AppPicker(apps, app) { app = it }
            }

            TriggerKind.DEVICE -> {
                HomeDevicePicker(home, homeDevice?.id) { homeDevice = it }
                Choice(listOf(true, false), on, { stringResource(if (it) R.string.ed_turns_on else R.string.ed_turns_off) }) { on = it }
            }

            TriggerKind.BLE -> {
                BeaconPicker(beacons, beacon) { beacon = it }
                Choice(listOf(true, false), on, { stringResource(if (it) R.string.ed_ble_near else R.string.ed_ble_far) }) { on = it }
            }

            else -> Text(stringResource(R.string.ed_no_options), color = Oz.colors.inkMuted)
        }
    }
}

/** اسم المدينة المترجم بالمعرّف. */
@Composable
fun cityName(id: String): String = stringResource(
    when (id) {
        "riyadh" -> R.string.city_riyadh
        "jeddah" -> R.string.city_jeddah
        "makkah" -> R.string.city_makkah
        "madinah" -> R.string.city_madinah
        "dammam" -> R.string.city_dammam
        "abha" -> R.string.city_abha
        "tabuk" -> R.string.city_tabuk
        "dubai" -> R.string.city_dubai
        "abu_dhabi" -> R.string.city_abu_dhabi
        "doha" -> R.string.city_doha
        "kuwait" -> R.string.city_kuwait
        "manama" -> R.string.city_manama
        "muscat" -> R.string.city_muscat
        "cairo" -> R.string.city_cairo
        "amman" -> R.string.city_amman
        "baghdad" -> R.string.city_baghdad
        "casablanca" -> R.string.city_casablanca
        "istanbul" -> R.string.city_istanbul
        "karachi" -> R.string.city_karachi
        "jakarta" -> R.string.city_jakarta
        "london" -> R.string.city_london
        "paris" -> R.string.city_paris
        "madrid" -> R.string.city_madrid
        "sao_paulo" -> R.string.city_sao_paulo
        "new_york" -> R.string.city_new_york
        "beijing" -> R.string.city_beijing
        "tokyo" -> R.string.city_tokyo
        else -> R.string.city_riyadh
    },
)

@Composable
fun ConditionForm(kind: ConditionKind, devices: List<PairedDevice>, onDone: (Condition) -> Unit, onDismiss: () -> Unit) {
    var a by remember { mutableFloatStateOf(if (kind == ConditionKind.BATTERY) 20f else 8f) }
    var b by remember { mutableFloatStateOf(if (kind == ConditionKind.BATTERY) 100f else 22f) }
    var days by remember { mutableStateOf(DayOfWeek.entries.toSet()) }
    var device by remember { mutableStateOf<PairedDevice?>(null) }
    var mode by remember { mutableStateOf(QuickMode.CAR) }
    FormDialog(kind.label, onDismiss, onDone, {
        when (kind) {
            ConditionKind.WINDOW -> Condition.TimeWindow(a.toInt() * 60, b.toInt() * 60 % 1440)
            ConditionKind.WEEKDAYS -> days.takeIf { it.isNotEmpty() }?.let { Condition.Weekdays(it) }
            ConditionKind.BATTERY -> Condition.BatteryRange(minOf(a, b).toInt(), maxOf(a, b).toInt())
            ConditionKind.DEVICE -> device?.let { Condition.ConnectedDevice(it.address) }
            ConditionKind.MODE -> Condition.CurrentMode(mode.name)
        }
    }) {
        when (kind) {
            ConditionKind.WINDOW -> {
                LabeledSlider(latinString(R.string.ed_from, a.toInt()), a, 0f..23f) { a = it }
                LabeledSlider(latinString(R.string.ed_to, b.toInt()), b, 0f..23f) { b = it }
            }

            ConditionKind.WEEKDAYS -> DaysPicker(days) { days = it }

            ConditionKind.BATTERY -> {
                LabeledSlider(latinString(R.string.ed_percent, a.toInt()), a, 0f..100f) { a = it }
                LabeledSlider(latinString(R.string.ed_percent, b.toInt()), b, 0f..100f) { b = it }
            }

            ConditionKind.DEVICE -> DevicePicker(devices, device?.address) { device = it }

            ConditionKind.MODE -> Choice(QuickMode.entries, mode, { stringResource(modeLabel(it)) }) { mode = it }
        }
    }
}

fun modeLabel(m: QuickMode): Int = when (m) {
    QuickMode.CAR -> R.string.mode_car
    QuickMode.HOME -> R.string.mode_home
    QuickMode.SLEEP -> R.string.mode_sleep
    QuickMode.READING -> R.string.mode_reading
}

private fun methodLabel(m: ControlMethod): Int = when (m) {
    ControlMethod.BLUETOOTH_MEDIA -> R.string.am_bt_media
    ControlMethod.BLUETOOTH_KEYS -> R.string.am_bt_keys
    ControlMethod.VOLUME_BUTTONS -> R.string.am_volume
    ControlMethod.VOICE -> R.string.am_voice
    ControlMethod.MOTION -> R.string.am_motion
    ControlMethod.HEAD_EYE -> R.string.am_head_eye
    ControlMethod.AUTO_SCROLL -> R.string.am_auto_scroll
}

/** نموذج الإجراء حسب نوعه، مع تأخير اختياري قبله. */
@Composable
@Suppress("LongParameterList")
fun ActionForm(kind: ActionKind, apps: List<LaunchableApp>, home: List<Device>, scenes: List<Scene>, onDone: (Action, Int) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    var text2 by remember { mutableStateOf("") }
    var headers by remember { mutableStateOf("") }
    var number by remember { mutableFloatStateOf(if (kind == ActionKind.VIBRATE) 300f else 50f) }
    var delay by remember { mutableFloatStateOf(0f) }
    var app by remember { mutableStateOf<String?>(null) }
    var stream by remember { mutableStateOf(VolumeStream.MEDIA) }
    var method by remember { mutableStateOf(ControlMethod.BLUETOOTH_MEDIA) }
    var http by remember { mutableStateOf(HttpMethod.POST) }
    var on by remember { mutableStateOf(true) }
    var homeDevice by remember { mutableStateOf<Device?>(null) }
    var scene by remember { mutableStateOf<Scene?>(null) }
    var key by remember { mutableStateOf(TvKey.POWER) }
    var mode by remember { mutableStateOf(QuickMode.CAR) }
    val build: () -> Pair<Action, Int>? = {
        val act: Action? = when (kind) {
            ActionKind.OPEN_APP -> app?.let { Action.OpenApp(it) }

            ActionKind.OPEN_URL -> text.trim().takeIf { it.startsWith("https://") || it.startsWith("http://") }?.let { Action.OpenUrl(it) }

            ActionKind.NOTIFY -> text.takeIf { it.isNotBlank() }?.let { Action.ShowNotification(it, text2) }

            ActionKind.SPEAK -> text.takeIf { it.isNotBlank() }?.let { Action.Speak(it) }

            ActionKind.VOLUME -> Action.SetVolume(stream, number.toInt())

            ActionKind.DND_ON -> Action.DoNotDisturb(true)

            ActionKind.DND_OFF -> Action.DoNotDisturb(false)

            ActionKind.COPY -> text.takeIf { it.isNotBlank() }?.let { Action.CopyText(it) }

            ActionKind.VIBRATE -> Action.Vibrate(number.toInt())

            ActionKind.CONTROL_ON -> Action.ControlService(true)

            ActionKind.CONTROL_OFF -> Action.ControlService(false)

            ActionKind.PROFILE -> Action.SwitchProfile(mode.name)

            ActionKind.SCROLL_ON -> Action.AutoScroll(true)

            ActionKind.SCROLL_OFF -> Action.AutoScroll(false)

            ActionKind.METHOD -> Action.EnableMethod(method, on)

            ActionKind.WEBHOOK -> text.trim().takeIf { it.isNotEmpty() }?.let {
                // الترويسات سطر لكل ترويسة «المفتاح: القيمة»؛ تُخزَّن مشفّرة ولا تُشارك أبدًا
                val h = headers.lines().mapNotNull { l -> l.split(":", limit = 2).takeIf { p -> p.size == 2 }?.let { p -> p[0].trim() to p[1].trim() } }
                    .filter { (k, _) -> k.isNotEmpty() }.toMap()
                Action.Webhook(http, it, h, text2)
            }

            ActionKind.WIFI -> Action.ToggleWifi(on)

            ActionKind.BLUETOOTH -> Action.ToggleBluetooth(on)

            ActionKind.DEVICE_ON, ActionKind.DEVICE_OFF -> homeDevice?.let { Action.DevicePower(it.id, kind == ActionKind.DEVICE_ON) }

            ActionKind.SCENE -> scene?.let { Action.RunScene(it.id) }

            // التلفاز والريموت: زر موحّد؛ غيرهما: خاصية وقيمة كما تسميهما المنصة
            ActionKind.DEVICE_VALUE -> homeDevice?.let { deviceValue(it, key, text, text2) }
        }
        act?.let { it to delay.toInt() }
    }
    FormDialog(kind.label, onDismiss, { (a, d): Pair<Action, Int> -> onDone(a, d) }, build) {
        when (kind) {
            ActionKind.OPEN_APP -> AppPicker(apps, app) { app = it }

            ActionKind.OPEN_URL -> OutlinedTextField(text, { text = it.take(2000) }, label = { Text(stringResource(R.string.ed_url)) }, singleLine = true)

            ActionKind.NOTIFY -> {
                OutlinedTextField(text, { text = it.take(100) }, label = { Text(stringResource(R.string.ed_title)) }, singleLine = true)
                OutlinedTextField(text2, { text2 = it.take(500) }, label = { Text(stringResource(R.string.ed_text)) })
            }

            ActionKind.SPEAK, ActionKind.COPY -> OutlinedTextField(text, { text = it.take(500) }, label = { Text(stringResource(R.string.ed_text)) })

            ActionKind.VOLUME -> {
                Choice(VolumeStream.entries, stream, { stringResource(streamLabel(it)) }) { stream = it }
                LabeledSlider(latinString(R.string.ed_percent, number.toInt()), number, 0f..100f) { number = it }
            }

            ActionKind.VIBRATE -> LabeledSlider(latinString(R.string.ed_millis, number.toInt()), number, 50f..3000f) { number = it }

            ActionKind.PROFILE -> Choice(QuickMode.entries, mode, { stringResource(modeLabel(it)) }) { mode = it }

            ActionKind.METHOD -> {
                Choice(ControlMethod.entries, method, { stringResource(methodLabel(it)) }) { method = it }
                Choice(listOf(true, false), on, { stringResource(if (it) R.string.ed_on else R.string.ed_off) }) { on = it }
            }

            ActionKind.WEBHOOK -> {
                Choice(HttpMethod.entries, http, { it.name }) { http = it }
                OutlinedTextField(text, { text = it.take(2000) }, label = { Text(stringResource(R.string.ed_url)) }, singleLine = true)
                OutlinedTextField(headers, { headers = it.take(2000) }, label = { Text(stringResource(R.string.ed_headers)) })
                OutlinedTextField(text2, { text2 = it.take(4000) }, label = { Text(stringResource(R.string.ed_body)) })
                Text(stringResource(R.string.ed_webhook_rule), color = Oz.colors.inkMuted)
            }

            ActionKind.WIFI, ActionKind.BLUETOOTH -> {
                Choice(listOf(true, false), on, { stringResource(if (it) R.string.ed_on else R.string.ed_off) }) { on = it }
                Text(stringResource(R.string.ed_shizuku), color = Oz.colors.inkMuted)
            }

            ActionKind.DEVICE_ON, ActionKind.DEVICE_OFF -> HomeDevicePicker(home, homeDevice?.id) { homeDevice = it }

            ActionKind.SCENE -> ScenePicker(scenes, scene?.id) { scene = it }

            ActionKind.DEVICE_VALUE -> {
                HomeDevicePicker(home, homeDevice?.id) { homeDevice = it }
                DeviceValueFields(homeDevice, key, text, text2, { key = it }, { text = it }, { text2 = it })
            }

            else -> Text(stringResource(R.string.ed_no_options), color = Oz.colors.inkMuted)
        }
        LabeledSlider(latinString(R.string.ed_delay, delay.toInt()), delay, 0f..600f) { delay = it }
    }
}

/** أجهزة «أجهزتي» (أو تنبيه بإضافة جهاز أولًا). */
@Composable
private fun HomeDevicePicker(devices: List<Device>, selected: String?, onPick: (Device) -> Unit) {
    if (devices.isEmpty()) Text(stringResource(R.string.ed_needs_device), color = Oz.colors.inkMuted)
    devices.forEach { d ->
        PlainItem(Modifier.fillMaxWidth(), onClick = { onPick(d) }) {
            MechaRadio(d.id == selected)
            Text(if (d.room.isBlank()) d.name else "${d.name} · ${d.room}", Modifier.padding(start = Spacing.sm), color = Oz.colors.ink)
        }
    }
}

/** إذن الموقع لقراءة اسم الشبكة: يُطلب مرة عند اختيار مشغّل Wi-Fi إن لم يُمنح بعد. */
@Composable
private fun WifiPermission() {
    val context = LocalContext.current
    var denied by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { denied = !it }
    LaunchedEffect(Unit) {
        val granted = context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!granted) launcher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
    }
    Text(stringResource(R.string.ed_wifi_permission), color = Oz.colors.inkMuted)
    if (denied) Text(stringResource(R.string.ed_wifi_denied), color = Oz.colors.error)
}

/** المنارات القريبة وزر البحث عنها. */
data class BeaconSearch(val found: List<BeaconSighting>, val scanning: Boolean, val onScan: () -> Unit)

/** أذونات البحث عن المنارات: البحث عن الأجهزة القريبة (Android 12+) والموقع الدقيق، تُطلب هنا فقط. */
private val BEACON_PERMISSIONS = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
    arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.ACCESS_FINE_LOCATION)
} else {
    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
}

@Composable
private fun BeaconPicker(search: BeaconSearch, selected: String?, onPick: (String) -> Unit) {
    var denied by rememberSaveable { mutableStateOf(false) }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        denied = !granted.values.all { it }
        if (!denied) search.onScan()
    }
    Text(stringResource(R.string.ed_ble_hint), color = Oz.colors.inkMuted)
    PillButton(
        stringResource(if (search.scanning) R.string.ed_ble_searching else R.string.ed_ble_search),
        { permissions.launch(BEACON_PERMISSIONS) },
        filled = false,
        enabled = !search.scanning,
    )
    if (denied) Text(stringResource(R.string.ed_ble_denied), color = Oz.colors.error)
    if (!search.scanning && search.found.isEmpty() && !denied) Text(stringResource(R.string.ed_ble_none), color = Oz.colors.inkMuted)
    search.found.forEach { b ->
        PlainItem(Modifier.fillMaxWidth(), onClick = { onPick(b.id) }) {
            MechaRadio(b.id == selected)
            Column(Modifier.padding(start = Spacing.sm)) {
                Text(b.name, color = Oz.colors.ink)
                Text(latinString(R.string.ed_ble_signal, b.rssi), style = MaterialTheme.typography.bodySmall, color = Oz.colors.inkMuted)
            }
        }
    }
}

@Composable
private fun ScenePicker(scenes: List<Scene>, selected: String?, onPick: (Scene) -> Unit) {
    if (scenes.isEmpty()) Text(stringResource(R.string.ed_no_scenes), color = Oz.colors.inkMuted)
    scenes.forEach { sc ->
        PlainItem(Modifier.fillMaxWidth(), onClick = { onPick(sc) }) {
            MechaRadio(sc.id == selected)
            Text(sc.name, Modifier.padding(start = Spacing.sm), color = Oz.colors.ink)
        }
    }
}

/** التلفاز والكمبيوتر يُتحكَّم بهما بالمفاتيح الموحّدة. */
private val Device.usesKeys: Boolean get() = kind == DeviceKind.TV || platform == Platform.PC_HID

/** التلفاز والريموت والكمبيوتر: زر موحّد؛ غيرها: خاصية وقيمة كما تسميهما المنصة. */
private fun deviceValue(d: Device, key: TvKey, attribute: String, value: String): Action? = if (d.usesKeys) {
    Action.SetDeviceValue(d.id, TvKey.ATTRIBUTE, key.name)
} else {
    attribute.trim().takeIf { it.isNotEmpty() }?.let { Action.SetDeviceValue(d.id, it, value.trim()) }
}

@Suppress("LongParameterList")
@Composable
private fun DeviceValueFields(
    device: Device?,
    key: TvKey,
    attribute: String,
    value: String,
    onKey: (TvKey) -> Unit,
    onAttribute: (String) -> Unit,
    onValue: (String) -> Unit,
) {
    when {
        device == null -> Unit

        device.usesKeys -> Choice(TvKey.entries, key, { stringResource(keyLabel(it)) }, onKey)

        else -> {
            OutlinedTextField(attribute, { onAttribute(it.take(MAX_ATTR)) }, label = { Text(stringResource(R.string.ed_attribute)) }, singleLine = true)
            OutlinedTextField(value, { onValue(it.take(MAX_ATTR)) }, label = { Text(stringResource(R.string.ed_value)) }, singleLine = true)
        }
    }
}

private const val POWER = "power"
private const val MAX_ATTR = 100

private fun keyLabel(k: TvKey): Int = when (k) {
    TvKey.POWER -> R.string.ed_k_power
    TvKey.HOME -> R.string.ed_k_home
    TvKey.BACK -> R.string.ed_k_back
    TvKey.UP -> R.string.ed_k_up
    TvKey.DOWN -> R.string.ed_k_down
    TvKey.LEFT -> R.string.ed_k_left
    TvKey.RIGHT -> R.string.ed_k_right
    TvKey.OK -> R.string.ed_k_ok
    TvKey.PLAY_PAUSE -> R.string.ed_k_play
    TvKey.VOLUME_UP -> R.string.ed_k_vol_up
    TvKey.VOLUME_DOWN -> R.string.ed_k_vol_down
    TvKey.MUTE -> R.string.ed_k_mute
    TvKey.CHANNEL_UP -> R.string.ed_k_ch_up
    TvKey.CHANNEL_DOWN -> R.string.ed_k_ch_down
}

private fun streamLabel(s: VolumeStream): Int = when (s) {
    VolumeStream.MEDIA -> R.string.ed_stream_media
    VolumeStream.RING -> R.string.ed_stream_ring
    VolumeStream.ALARM -> R.string.ed_stream_alarm
    VolumeStream.NOTIFICATION -> R.string.ed_stream_notification
}
