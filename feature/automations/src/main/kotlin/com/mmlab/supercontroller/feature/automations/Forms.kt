// قيم وحدود واضحة في سياقها
@file:Suppress("CyclomaticComplexMethod", "MagicNumber")

package com.mmlab.supercontroller.feature.automations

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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.mmlab.supercontroller.core.domain.repo.QuickMode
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
            FilterChip(selected = d in days, onClick = {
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
                RadioButton(selected = o == selected, onClick = null)
                Text(label(o), Modifier.padding(start = Spacing.sm), color = Oz.colors.ink)
            }
        }
    }
}

@Composable
private fun LabeledSlider(text: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Text(text, color = Oz.colors.ink)
    Slider(value = value, onValueChange = onChange, valueRange = range)
}

@Composable
private fun AppPicker(apps: List<LaunchableApp>, selected: String?, onPick: (String) -> Unit) {
    var q by remember { mutableStateOf("") }
    OutlinedTextField(q, { q = it }, label = { Text(stringResource(R.string.ed_search_app)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
    LazyColumn(Modifier.heightIn(max = 280.dp)) {
        items(AppList.filter(apps, q), key = { it.packageName }) { a ->
            PlainItem(Modifier.fillMaxWidth(), onClick = { onPick(a.packageName) }) {
                RadioButton(selected = a.packageName == selected, onClick = null)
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
            RadioButton(selected = d.address == selected, onClick = null)
            Text(d.name, Modifier.padding(start = Spacing.sm), color = Oz.colors.ink)
        }
    }
}

/** نموذج المُشغِّل حسب نوعه. */
@Composable
fun TriggerForm(kind: TriggerKind, apps: List<LaunchableApp>, devices: List<PairedDevice>, onDone: (Trigger) -> Unit, onDismiss: () -> Unit) {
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
            TriggerKind.DEVICE, TriggerKind.BLE -> null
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
                Text(stringResource(R.string.ed_wifi_permission), color = Oz.colors.inkMuted)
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

            TriggerKind.DEVICE, TriggerKind.BLE -> Text(stringResource(R.string.ed_needs_device), color = Oz.colors.inkMuted)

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
fun ActionForm(kind: ActionKind, apps: List<LaunchableApp>, onDone: (Action, Int) -> Unit, onDismiss: () -> Unit) {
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

            ActionKind.DEVICE_ON, ActionKind.DEVICE_OFF, ActionKind.SCENE, ActionKind.DEVICE_VALUE -> null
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

            ActionKind.DEVICE_ON, ActionKind.DEVICE_OFF, ActionKind.SCENE, ActionKind.DEVICE_VALUE ->
                Text(stringResource(R.string.ed_needs_device), color = Oz.colors.inkMuted)

            else -> Text(stringResource(R.string.ed_no_options), color = Oz.colors.inkMuted)
        }
        LabeledSlider(latinString(R.string.ed_delay, delay.toInt()), delay, 0f..600f) { delay = it }
    }
}

private fun streamLabel(s: VolumeStream): Int = when (s) {
    VolumeStream.MEDIA -> R.string.ed_stream_media
    VolumeStream.RING -> R.string.ed_stream_ring
    VolumeStream.ALARM -> R.string.ed_stream_alarm
    VolumeStream.NOTIFICATION -> R.string.ed_stream_notification
}
