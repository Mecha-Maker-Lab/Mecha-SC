package com.mmlab.supercontroller.core.devices

import com.mmlab.supercontroller.core.devices.ble.BleConnector
import com.mmlab.supercontroller.core.devices.ble.BleScanner
import com.mmlab.supercontroller.core.devices.ir.IrConnector
import javax.inject.Inject
import javax.inject.Singleton

/** ما يعمل من الهاتف نفسه بلا شبكة: الأشعة تحت الحمراء وBluetooth LE (لا يحتاج إذن الشبكة المحلية). */
@Singleton
class PhoneConnectors @Inject constructor(val ir: IrConnector, val ble: BleConnector, val scanner: BleScanner) {
    val connectors: List<Connector> get() = listOf(ir, ble)
}
