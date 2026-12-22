@file:Suppress("MagicNumber")

package com.mmlab.supercontroller.feature.devices.pad

import androidx.compose.ui.geometry.Offset
import com.mmlab.supercontroller.core.devices.pad.PadButton
import com.mmlab.supercontroller.core.devices.pad.PadPart
import com.mmlab.supercontroller.core.devices.pad.PadState
import kotlin.math.abs
import kotlin.math.hypot

/** لمس جزء واحد: أزراره المضغوطة، أو ميل العصا. */
data class PartTouch(val pressed: Set<PadButton> = emptySet(), val x: Float = 0f, val y: Float = 0f)

/** مراكز أزرار الوجه الأربعة كنسبة من الجزء. */
internal val FACE_SPOTS = mapOf(
    PadButton.NORTH to Offset(0.5f, 0.2f),
    PadButton.SOUTH to Offset(0.5f, 0.8f),
    PadButton.WEST to Offset(0.2f, 0.5f),
    PadButton.EAST to Offset(0.8f, 0.5f),
)

/**
 * الأصابع [points] (نسب من الجزء 0..1) إلى لمس (خالص، يُختبر وحده). إصبع بين زرّي الوجه يضغطهما معًا،
 * والأسهم تقبل المائل، والعصا تُقاس من مركزها.
 */
internal fun touchOf(part: PadPart, points: List<Offset>): PartTouch = when {
    points.isEmpty() -> PartTouch()
    part == PadPart.STICK_L || part == PadPart.STICK_R -> stick(points.first())
    part == PadPart.DPAD -> PartTouch(points.flatMap { arrows(it) }.toSet())
    part == PadPart.FACE -> PartTouch(points.flatMap { p -> FACE_SPOTS.filterValues { hypot(p.x - it.x, p.y - it.y) < 0.24f }.keys }.toSet())
    else -> PartTouch(part.buttons.toSet())
}

private fun stick(p: Offset): PartTouch {
    val x = (p.x - 0.5f) / 0.36f
    val y = (p.y - 0.5f) / 0.36f
    val far = hypot(x, y)
    val k = if (far > 1f) 1f / far else 1f
    return PartTouch(x = x * k, y = y * k)
}

private fun arrows(p: Offset): Set<PadButton> {
    val x = p.x - 0.5f
    val y = p.y - 0.5f
    if (hypot(x, y) < 0.08f) return emptySet()
    // المحور الأصغر يُحسب فقط إن اقترب من الأكبر (اتجاه مائل)
    val h = abs(x) > abs(y) * 0.42f
    val v = abs(y) > abs(x) * 0.42f
    return buildSet {
        if (h) add(if (x > 0) PadButton.RIGHT else PadButton.LEFT)
        if (v) add(if (y > 0) PadButton.DOWN else PadButton.UP)
    }
}

/** يجمع لمس الأجزاء في حالة واحدة؛ [tilt] ميل الهاتف يقود العصا اليسرى حين لا يمسكها إصبع. */
internal fun merge(parts: Map<PadPart, PartTouch>, tilt: Float?): PadState {
    val l = parts[PadPart.STICK_L] ?: PartTouch()
    val r = parts[PadPart.STICK_R] ?: PartTouch()
    val free = l.x == 0f && l.y == 0f
    return PadState(parts.values.flatMap { it.pressed }.toSet(), if (free && tilt != null) tilt else l.x, l.y, r.x, r.y)
}

/** ميل الهاتف كمقود: من الجاذبية على محاور الجهاز ودوران الشاشة (0..3) إلى -1..1، مع منطقة هادئة في الوسط. */
internal fun steer(gx: Float, gy: Float, rotation: Int): Float {
    val side = when (rotation) {
        1 -> gy
        2 -> gx
        3 -> -gy
        else -> -gx
    }
    val v = (side / 5.5f).coerceIn(-1f, 1f)
    return if (abs(v) < 0.06f) 0f else v
}
