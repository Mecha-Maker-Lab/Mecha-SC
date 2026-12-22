@file:Suppress("MagicNumber")

package com.mmlab.supercontroller.core.devices.pad

import com.mmlab.supercontroller.core.devices.hid.Hid
import com.mmlab.supercontroller.core.devices.hid.HidReport
import kotlin.math.abs
import kotlin.math.sign

/**
 * يحوّل ما تمسكه الأصابع إلى تقارير HID. يُستدعى كل نبضة، ولا يعيد إلا ما تغيّر،
 * ما عدا الفأرة: حركتها نسبية فتتكرر ما دامت العصا مائلة.
 */
class PadMapper {
    private var pad: List<Byte>? = null
    private var keys: List<Byte>? = null
    private var mouse = 0

    fun next(p: PadProfile, s: PadState): List<HidReport> {
        val targets = s.pressed.map { p.target(it) }
        return buildList {
            if (!p.keyboard || pad != null || targets.any { it is PadTarget.Pad }) {
                val sticks = if (p.keyboard) PadState() else s
                val r = Hid.gamepad(sticks.copy(pressed = targets.filterIsInstance<PadTarget.Pad>().map { it.button }.toSet()))
                if (r.data.toList() != pad) add(r)
                pad = r.data.toList()
            }
            val held = targets.filterIsInstance<PadTarget.Key>() + if (p.keyboard) walk(s) else emptyList()
            val k = Hid.held(held.map { it.usage }.filter { it != 0 }, held.fold(0) { m, t -> m or t.mods })
            if (k.data.toList() != (keys ?: NO_KEYS)) add(k)
            keys = k.data.toList()
            val buttons = targets.filterIsInstance<PadTarget.Mouse>().fold(0) { m, t -> m or t.button.bit }
            val dx = if (p.keyboard) aim(s.rx) else 0
            val dy = if (p.keyboard) aim(s.ry) else 0
            if (buttons != mouse || dx != 0 || dy != 0) add(Hid.pointer(buttons, dx, dy))
            mouse = buttons
        }
    }

    /** إفلات كل شيء عند الخروج حتى لا يعلق زر على الكمبيوتر. */
    fun release(p: PadProfile): List<HidReport> = next(p, PadState())

    private fun walk(s: PadState) = listOfNotNull(
        W.takeIf { s.ly < -WALK },
        S.takeIf { s.ly > WALK },
        A.takeIf { s.lx < -WALK },
        D.takeIf { s.lx > WALK },
    )

    // منحنى تربيعي: دقة قرب المنتصف وسرعة عند الحافة
    private fun aim(v: Float): Int = if (abs(v) < DEAD) 0 else (sign(v) * (1 + v * v * AIM)).toInt()

    private companion object {
        const val WALK = 0.35f
        const val DEAD = 0.08f
        const val AIM = 17f
        val NO_KEYS = List<Byte>(8) { 0 }
        val W = PadTarget.keys.first { it.name == "W" }
        val A = PadTarget.keys.first { it.name == "A" }
        val S = PadTarget.keys.first { it.name == "S" }
        val D = PadTarget.keys.first { it.name == "D" }
    }
}
