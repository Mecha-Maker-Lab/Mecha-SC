package com.mmlab.supercontroller.core.domain.automation

import com.mmlab.supercontroller.core.domain.control.ControlMethod
import java.time.DayOfWeek

/**
 * معرض القوالب (21 قالبًا). الأسماء مفاتيح تُترجم في الواجهة. القوالب التي تحتاج جهازًا أو شبكة
 * تُكمِل الواجهة فيها الحقول الناقصة (مثل اختيار جهاز السيارة) قبل الحفظ.
 */
data class Template(val key: String, val build: (id: String, name: String) -> Automation, val needs: Set<String> = emptySet())

object Templates {
    private val weekdays = setOf(DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY)

    val all: List<Template> = listOf(
        Template("car_mode", { id, n ->
            Automation(
                id,
                n,
                Trigger.BluetoothDevice("", "", connected = true),
                actions = listOf(
                    ActionStep(Action.ControlService(start = true)),
                    ActionStep(Action.EnableMethod(ControlMethod.BLUETOOTH_MEDIA, true)),
                    ActionStep(Action.SetVolume(VolumeStream.MEDIA, 70)),
                ),
            )
        }, needs = setOf("bluetooth_device")),
        Template("car_off", { id, n ->
            Automation(id, n, Trigger.BluetoothDevice("", "", connected = false), actions = listOf(ActionStep(Action.ControlService(start = false))))
        }, needs = setOf("bluetooth_device")),
        Template("sleep_mode", { id, n ->
            Automation(
                id,
                n,
                Trigger.TimeOfDay(23, 0),
                actions = listOf(
                    ActionStep(Action.DoNotDisturb(true)),
                    ActionStep(Action.SetVolume(VolumeStream.MEDIA, 10)),
                    ActionStep(Action.ControlService(start = false)),
                ),
            )
        }),
        Template("wake_up", { id, n ->
            Automation(id, n, Trigger.TimeOfDay(6, 30, weekdays), actions = listOf(ActionStep(Action.DoNotDisturb(false))))
        }),
        Template("arrived_home", { id, n ->
            Automation(id, n, Trigger.WifiNetwork("", joined = true), actions = listOf(ActionStep(Action.RunScene(""))), cooldownMinutes = 60)
        }, needs = setOf("wifi_ssid", "scene")),
        Template("reading_mode", { id, n ->
            Automation(
                id,
                n,
                Trigger.AppEvent("", opened = true),
                actions = listOf(
                    ActionStep(Action.EnableMethod(ControlMethod.VOLUME_BUTTONS, true)),
                    ActionStep(Action.DoNotDisturb(true)),
                ),
            )
        }, needs = setOf("app")),
        Template("low_battery", { id, n ->
            Automation(
                id,
                n,
                Trigger.Battery(below = true, percent = 20),
                actions = listOf(
                    ActionStep(Action.ShowNotification("", "")),
                    ActionStep(Action.ControlService(start = false)),
                ),
            )
        }),
        Template("charging_lights", { id, n ->
            Automation(
                id,
                n,
                Trigger.Charging(started = true),
                conditions = listOf(Condition.TimeWindow(21 * 60, 6 * 60)),
                actions = listOf(ActionStep(Action.DevicePower("", on = false))),
            )
        }, needs = setOf("device")),
        Template("sunset_lights", { id, n ->
            Automation(id, n, Trigger.Sun(SunEventType.SUNSET, "riyadh"), actions = listOf(ActionStep(Action.DevicePower("", on = true))))
        }, needs = setOf("device", "city")),
        Template("presentation", { id, n ->
            Automation(
                id,
                n,
                Trigger.AppEvent("com.google.android.apps.docs.editors.slides", opened = true),
                actions = listOf(
                    ActionStep(Action.ControlService(start = true)),
                    ActionStep(Action.DoNotDisturb(true)),
                ),
            )
        }),
        Template("walk", { id, n ->
            Automation(
                id,
                n,
                Trigger.BluetoothDevice("", "", connected = true),
                actions = listOf(
                    ActionStep(Action.EnableMethod(ControlMethod.BLUETOOTH_MEDIA, true)),
                    ActionStep(Action.SetVolume(VolumeStream.MEDIA, 50)),
                ),
            )
        }, needs = setOf("bluetooth_device")),
        Template("work_start", { id, n ->
            Automation(
                id,
                n,
                Trigger.TimeOfDay(8, 0, weekdays),
                actions = listOf(
                    ActionStep(Action.SetVolume(VolumeStream.RING, 30)),
                    ActionStep(Action.SetVolume(VolumeStream.MEDIA, 20)),
                ),
            )
        }),
        Template("arrived_work", { id, n ->
            Automation(
                id,
                n,
                Trigger.WifiNetwork("", joined = true),
                actions = listOf(
                    ActionStep(Action.SetVolume(VolumeStream.RING, 20)),
                ),
                cooldownMinutes = 60,
            )
        }, needs = setOf("wifi_ssid")),
        Template("leave_home", { id, n ->
            Automation(
                id,
                n,
                Trigger.WifiNetwork("", joined = false),
                actions = listOf(
                    ActionStep(Action.SetVolume(VolumeStream.RING, 100)),
                    ActionStep(Action.DevicePower("", on = false)),
                ),
                cooldownMinutes = 60,
            )
        }, needs = setOf("wifi_ssid", "device")),
        Template("night_charge", { id, n ->
            Automation(
                id,
                n,
                Trigger.Charging(started = true),
                conditions = listOf(Condition.TimeWindow(22 * 60, 6 * 60)),
                actions = listOf(
                    ActionStep(Action.DoNotDisturb(true)),
                ),
            )
        }),
        Template("charge_full", { id, n ->
            Automation(
                id,
                n,
                Trigger.Battery(below = false, percent = 90),
                actions = listOf(
                    ActionStep(Action.ShowNotification(n, "")),
                ),
            )
        }),
        Template("gaming", { id, n ->
            Automation(
                id,
                n,
                Trigger.AppEvent("", opened = true),
                actions = listOf(
                    ActionStep(Action.DoNotDisturb(true)),
                    ActionStep(Action.SetVolume(VolumeStream.MEDIA, 80)),
                ),
            )
        }, needs = setOf("app")),
        Template("video_time", { id, n ->
            Automation(
                id,
                n,
                Trigger.AppEvent("", opened = true),
                actions = listOf(
                    ActionStep(Action.ControlService(start = true)),
                    ActionStep(Action.SetVolume(VolumeStream.MEDIA, 60)),
                ),
            )
        }, needs = setOf("app")),
        Template("nfc_desk", { id, n ->
            Automation(
                id,
                n,
                Trigger.NfcTag(""),
                actions = listOf(
                    ActionStep(Action.ControlService(start = true)),
                    ActionStep(Action.DoNotDisturb(true)),
                ),
            )
        }, needs = setOf("nfc")),
        Template("rest_reminder", { id, n ->
            Automation(
                id,
                n,
                Trigger.Countdown(45),
                actions = listOf(
                    ActionStep(Action.Speak(n)),
                    ActionStep(Action.Vibrate(600)),
                ),
            )
        }),
        Template("sunrise_off", { id, n ->
            Automation(
                id,
                n,
                Trigger.Sun(SunEventType.SUNRISE, "riyadh"),
                actions = listOf(
                    ActionStep(Action.DevicePower("", on = false)),
                ),
            )
        }, needs = setOf("device", "city")),
    )

    fun byKey(key: String): Template? = all.firstOrNull { it.key == key }
}
