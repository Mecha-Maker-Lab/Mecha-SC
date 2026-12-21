// قيم وحدود واضحة في سياقها
@file:Suppress("CyclomaticComplexMethod")

package com.mmlab.supercontroller.core.domain.automation

/**
 * حدث من النظام يُطابَق مع المُشغِّلات. مصدره المستقبِلات والخدمات في طبقة Android.
 * أحداث الوقت والشروق/الغروب والعد التنازلي تحمل معرّف الأتمتة لأن المنبّه مسجّل لها بعينها.
 */
sealed interface TriggerEvent {
    data class Alarm(val automationId: String) : TriggerEvent
    data class BluetoothChanged(val address: String, val connected: Boolean) : TriggerEvent
    data class WifiChanged(val ssid: String, val joined: Boolean) : TriggerEvent
    data class ChargingChanged(val charging: Boolean) : TriggerEvent

    /** تغيّر نسبة البطارية: [previous] لنكتشف عبور الحد مرة واحدة فقط. */
    data class BatteryChanged(val previous: Int, val current: Int) : TriggerEvent
    data class NfcScanned(val tagId: String) : TriggerEvent
    data class AppChanged(val packageName: String, val opened: Boolean) : TriggerEvent
    data class NotificationPosted(val packageName: String) : TriggerEvent
    data class ScreenChanged(val on: Boolean) : TriggerEvent
    data object CallRinging : TriggerEvent
    data class DeviceStateChanged(val deviceId: String, val attribute: String, val value: String) : TriggerEvent
    data class BeaconChanged(val beaconId: String, val near: Boolean) : TriggerEvent
}

/** مطابقة مُشغِّل مع حدث (منطق خالص). */
object TriggerMatcher {
    fun matches(automationId: String, trigger: Trigger, event: TriggerEvent): Boolean = when (trigger) {
        is Trigger.TimeOfDay, is Trigger.Sun, is Trigger.Countdown -> event is TriggerEvent.Alarm && event.automationId == automationId

        is Trigger.BluetoothDevice ->
            event is TriggerEvent.BluetoothChanged &&
                event.address.equals(trigger.address, ignoreCase = true) && event.connected == trigger.connected

        is Trigger.WifiNetwork -> event is TriggerEvent.WifiChanged && event.ssid == trigger.ssid && event.joined == trigger.joined

        is Trigger.Charging -> event is TriggerEvent.ChargingChanged && event.charging == trigger.started

        is Trigger.Battery -> event is TriggerEvent.BatteryChanged && crosses(trigger, event)

        is Trigger.NfcTag -> event is TriggerEvent.NfcScanned && event.tagId == trigger.tagId

        is Trigger.AppEvent -> event is TriggerEvent.AppChanged && event.packageName == trigger.packageName && event.opened == trigger.opened

        is Trigger.NotificationFrom -> event is TriggerEvent.NotificationPosted && event.packageName == trigger.packageName

        is Trigger.Screen -> event is TriggerEvent.ScreenChanged && event.on == trigger.on

        Trigger.IncomingCall -> event is TriggerEvent.CallRinging

        is Trigger.DeviceState ->
            event is TriggerEvent.DeviceStateChanged && event.deviceId == trigger.deviceId &&
                event.attribute == trigger.attribute && event.value.equals(trigger.value, ignoreCase = true)

        is Trigger.BleProximity -> event is TriggerEvent.BeaconChanged && event.beaconId == trigger.beaconId && event.near == trigger.near
    }

    /** البطارية: يعمل مرة واحدة عند عبور الحد، لا مع كل تغيّر بعده. */
    private fun crosses(t: Trigger.Battery, e: TriggerEvent.BatteryChanged): Boolean =
        if (t.below) e.previous >= t.percent && e.current < t.percent else e.previous <= t.percent && e.current > t.percent
}
