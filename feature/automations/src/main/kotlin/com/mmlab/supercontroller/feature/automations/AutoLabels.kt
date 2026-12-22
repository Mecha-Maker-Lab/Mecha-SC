package com.mmlab.supercontroller.feature.automations

import androidx.annotation.StringRes
import com.mmlab.supercontroller.core.domain.automation.Action
import com.mmlab.supercontroller.core.domain.automation.Condition
import com.mmlab.supercontroller.core.domain.automation.RunReason
import com.mmlab.supercontroller.core.domain.automation.Trigger
import java.util.Locale

/** أسماء أنواع المُشغِّلات والشروط والإجراءات والأسباب (مفاتيح ثابتة تُترجم). */
object AutoLabels {
    @StringRes fun trigger(t: Trigger): Int = when (t) {
        is Trigger.TimeOfDay -> R.string.t_time
        is Trigger.Sun -> R.string.t_sun
        is Trigger.Countdown -> R.string.t_countdown
        is Trigger.BluetoothDevice -> if (t.connected) R.string.t_bt_on else R.string.t_bt_off
        is Trigger.WifiNetwork -> if (t.joined) R.string.t_wifi_on else R.string.t_wifi_off
        is Trigger.Charging -> if (t.started) R.string.t_charge_on else R.string.t_charge_off
        is Trigger.Battery -> if (t.below) R.string.t_battery_below else R.string.t_battery_above
        is Trigger.NfcTag -> R.string.t_nfc
        is Trigger.AppEvent -> if (t.opened) R.string.t_app_open else R.string.t_app_close
        is Trigger.NotificationFrom -> R.string.t_notification
        is Trigger.Screen -> if (t.on) R.string.t_screen_on else R.string.t_screen_off
        Trigger.IncomingCall -> R.string.t_call
        is Trigger.DeviceState -> R.string.t_device
        is Trigger.BleProximity -> R.string.t_ble
    }

    @StringRes fun condition(c: Condition): Int = when (c) {
        is Condition.TimeWindow -> R.string.k_time_window
        is Condition.Weekdays -> R.string.k_weekdays
        is Condition.BatteryRange -> R.string.k_battery
        is Condition.ConnectedDevice -> R.string.k_device
        is Condition.CurrentMode -> R.string.k_mode
    }

    @StringRes fun action(a: Action): Int = when (a) {
        is Action.OpenApp -> R.string.x_open_app
        is Action.OpenUrl -> R.string.x_open_url
        is Action.ShowNotification -> R.string.x_notify
        is Action.Speak -> R.string.x_speak
        is Action.SetVolume -> R.string.x_volume
        is Action.DoNotDisturb -> if (a.on) R.string.x_dnd_on else R.string.x_dnd_off
        is Action.CopyText -> R.string.x_copy
        is Action.Vibrate -> R.string.x_vibrate
        is Action.ControlService -> if (a.start) R.string.x_control_on else R.string.x_control_off
        is Action.SwitchProfile -> R.string.x_profile
        is Action.AutoScroll -> if (a.start) R.string.x_scroll_on else R.string.x_scroll_off
        is Action.EnableMethod -> R.string.x_method
        is Action.DevicePower -> if (a.on) R.string.x_device_on else R.string.x_device_off
        is Action.RunScene -> R.string.x_scene
        is Action.SetDeviceValue -> R.string.x_device_value
        is Action.Webhook -> R.string.x_webhook
        is Action.ToggleWifi -> R.string.x_wifi
        is Action.ToggleBluetooth -> R.string.x_bluetooth
    }

    @StringRes fun template(key: String): Int = when (key) {
        "car_mode" -> R.string.tpl_car_mode
        "car_off" -> R.string.tpl_car_off
        "sleep_mode" -> R.string.tpl_sleep_mode
        "wake_up" -> R.string.tpl_wake_up
        "arrived_home" -> R.string.tpl_arrived_home
        "reading_mode" -> R.string.tpl_reading_mode
        "low_battery" -> R.string.tpl_low_battery
        "charging_lights" -> R.string.tpl_charging_lights
        "sunset_lights" -> R.string.tpl_sunset_lights
        "walk" -> R.string.tpl_walk
        "work_start" -> R.string.tpl_work_start
        "arrived_work" -> R.string.tpl_arrived_work
        "leave_home" -> R.string.tpl_leave_home
        "night_charge" -> R.string.tpl_night_charge
        "charge_full" -> R.string.tpl_charge_full
        "gaming" -> R.string.tpl_gaming
        "video_time" -> R.string.tpl_video_time
        "nfc_desk" -> R.string.tpl_nfc_desk
        "rest_reminder" -> R.string.tpl_rest_reminder
        "sunrise_off" -> R.string.tpl_sunrise_off
        else -> R.string.tpl_presentation
    }

    /** تفصيل قصير لا يحتاج ترجمة (وقت، نسبة، اسم)، أو null إن لم يوجد. */
    fun detail(t: Trigger): String? = when (t) {
        is Trigger.TimeOfDay -> String.format(Locale.US, "%02d:%02d", t.hour, t.minute)
        is Trigger.BluetoothDevice -> t.name
        is Trigger.WifiNetwork -> t.ssid
        is Trigger.Battery -> "${t.percent}%"
        else -> null
    }?.takeIf { it.isNotBlank() }

    fun detail(a: Action): String? = when (a) {
        is Action.SetVolume -> "${a.percent}%"
        is Action.OpenUrl -> a.url
        is Action.Webhook -> a.url
        is Action.Speak -> a.text
        is Action.ShowNotification -> a.title
        is Action.CopyText -> a.text
        else -> null
    }?.takeIf { it.isNotBlank() }

    /** القالب يترك ما يخص المستخدم فارغًا (جهازه، شبكته، تطبيقه)، فنطلب إكماله. */
    fun missing(t: Trigger): Boolean = when (t) {
        is Trigger.BluetoothDevice -> t.address.isBlank()
        is Trigger.WifiNetwork -> t.ssid.isBlank()
        is Trigger.AppEvent -> t.packageName.isBlank()
        is Trigger.NotificationFrom -> t.packageName.isBlank()
        is Trigger.DeviceState -> t.deviceId.isBlank()
        is Trigger.BleProximity -> t.beaconId.isBlank()
        else -> false
    }

    fun missing(a: Action): Boolean = when (a) {
        is Action.OpenApp -> a.packageName.isBlank()
        is Action.DevicePower -> a.deviceId.isBlank()
        is Action.SetDeviceValue -> a.deviceId.isBlank()
        is Action.RunScene -> a.sceneId.isBlank()
        else -> false
    }

    @StringRes fun reason(r: RunReason): Int = when (r) {
        RunReason.NONE -> R.string.r_none
        RunReason.PAUSED -> R.string.r_paused
        RunReason.DISABLED -> R.string.r_disabled
        RunReason.COOLDOWN -> R.string.r_cooldown
        RunReason.ALREADY_RAN_TODAY -> R.string.r_once
        RunReason.CONDITIONS_NOT_MET -> R.string.r_condition
        RunReason.NO_TOKENS -> R.string.r_no_tokens
        RunReason.PERMISSION_MISSING -> R.string.r_permission
        RunReason.DEVICE_UNREACHABLE -> R.string.r_device
        RunReason.NETWORK -> R.string.r_network
        RunReason.URL_NOT_ALLOWED -> R.string.r_url
        RunReason.ACCOUNT_RELINK -> R.string.r_relink
        RunReason.SHIZUKU_REQUIRED -> R.string.r_shizuku
        RunReason.BACKGROUND_START_BLOCKED -> R.string.r_background
        RunReason.UNKNOWN -> R.string.r_unknown
    }
}
