@file:Suppress("MagicNumber")

package com.mmlab.supercontroller.core.devices.pad

import com.mmlab.supercontroller.core.devices.hid.Hid
import com.mmlab.supercontroller.core.devices.hid.MouseButton
import com.mmlab.supercontroller.core.devices.hid.PcKey

/** المواقع الأصلية لكل تخطيط، وخريطة المفاتيح لوضع لوحة المفاتيح. */
object PadDefaults {
    private val keyboard: Map<PadButton, PadTarget> = mapOf(
        PadButton.SOUTH to key(PcKey.SPACE),
        PadButton.EAST to PadTarget.Key("CTRL", 0, Hid.CTRL),
        PadButton.WEST to letter('r'),
        PadButton.NORTH to letter('e'),
        PadButton.L1 to letter('q'),
        PadButton.R1 to letter('f'),
        PadButton.L2 to PadTarget.Mouse(MouseButton.RIGHT),
        PadButton.R2 to PadTarget.Mouse(MouseButton.LEFT),
        PadButton.SELECT to key(PcKey.TAB),
        PadButton.START to key(PcKey.ESCAPE),
        PadButton.HOME to letter('m'),
        PadButton.L3 to PadTarget.Key("SHIFT", 0, Hid.SHIFT),
        PadButton.R3 to letter('c'),
        PadButton.UP to key(PcKey.UP),
        PadButton.DOWN to key(PcKey.DOWN),
        PadButton.LEFT to key(PcKey.LEFT),
        PadButton.RIGHT to key(PcKey.RIGHT),
    )

    fun target(b: PadButton, keys: Boolean): PadTarget = if (keys) keyboard.getValue(b) else PadTarget.Pad(b)

    private fun key(k: PcKey) = PadTarget.Key(k.name, k.usage)

    private fun letter(c: Char) = PadTarget.Key(c.uppercase(), Hid.keyOf(c)?.first ?: 0)

    // المشترك بين التخطيطين: الأكتاف في الأعلى، وأزرار الوسط، والعصا اليمنى قرب المنتصف
    private val wide = mapOf(
        PadPart.L2 to PadSpot(0.12f, 0.12f),
        PadPart.L1 to PadSpot(0.29f, 0.12f),
        PadPart.R1 to PadSpot(0.71f, 0.12f),
        PadPart.R2 to PadSpot(0.88f, 0.12f),
        PadPart.SELECT to PadSpot(0.42f, 0.36f),
        PadPart.HOME to PadSpot(0.50f, 0.50f),
        PadPart.START to PadSpot(0.58f, 0.36f),
        PadPart.L3 to PadSpot(0.455f, 0.66f),
        PadPart.R3 to PadSpot(0.545f, 0.66f),
        PadPart.FACE to PadSpot(0.86f, 0.45f),
        PadPart.STICK_R to PadSpot(0.67f, 0.74f),
    )
    private val tall = mapOf(
        PadPart.L2 to PadSpot(0.16f, 0.17f),
        PadPart.L1 to PadSpot(0.16f, 0.26f),
        PadPart.R2 to PadSpot(0.84f, 0.17f),
        PadPart.R1 to PadSpot(0.84f, 0.26f),
        PadPart.SELECT to PadSpot(0.38f, 0.22f),
        PadPart.START to PadSpot(0.62f, 0.22f),
        PadPart.HOME to PadSpot(0.50f, 0.30f),
        PadPart.L3 to PadSpot(0.40f, 0.58f),
        PadPart.R3 to PadSpot(0.60f, 0.58f),
        PadPart.FACE to PadSpot(0.76f, 0.44f),
        PadPart.STICK_R to PadSpot(0.76f, 0.74f),
    )

    // الفرق بينهما: مكان العصا اليسرى ومكان الأسهم
    fun spots(style: PadStyle, isWide: Boolean): Map<PadPart, PadSpot> {
        val top = if (isWide) PadSpot(0.14f, 0.45f) else PadSpot(0.24f, 0.44f)
        val low = if (isWide) PadSpot(0.33f, 0.74f) else PadSpot(0.24f, 0.74f)
        val stickTop = style == PadStyle.XBOX
        return (if (isWide) wide else tall) + mapOf(PadPart.STICK_L to if (stickTop) top else low, PadPart.DPAD to if (stickTop) low else top)
    }
}
