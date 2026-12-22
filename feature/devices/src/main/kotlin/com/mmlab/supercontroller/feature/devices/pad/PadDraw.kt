@file:Suppress("MagicNumber")

package com.mmlab.supercontroller.feature.devices.pad

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mmlab.supercontroller.core.devices.pad.PadButton
import com.mmlab.supercontroller.core.devices.pad.PadPart
import com.mmlab.supercontroller.core.devices.pad.PadStyle
import com.mmlab.supercontroller.designsystem.theme.OzColors
import com.mmlab.supercontroller.designsystem.theme.Palette

/** ألوان وأدوات رسم اليد. */
internal class PadInk(val c: OzColors, val style: PadStyle, val text: TextMeasurer, val font: TextStyle)

private val METAL_TOP = Color(0xFF3B4C6E)
private val METAL_LOW = Color(0xFF182338)
private val CAP = Color(0xFF7A2A40)
private val CAP_LOW = Color(0xFF41121F)

/** يرسم جزءًا واحدًا كقطعة آلية؛ المضغوط يغوص ويضيء. */
internal fun DrawScope.drawPart(part: PadPart, t: PartTouch, ink: PadInk) = when (part) {
    PadPart.STICK_L, PadPart.STICK_R -> drawStick(t, ink)
    PadPart.DPAD -> drawCross(t.pressed, ink)
    PadPart.FACE -> FACE_SPOTS.forEach { (b, at) -> drawFaceKey(b, Offset(at.x * size.width, at.y * size.height), b in t.pressed, ink) }
    else -> drawPlateKey(part, t.pressed.isNotEmpty(), ink)
}

private fun DrawScope.drawStick(t: PartTouch, ink: PadInk) {
    val r = size.minDimension / 2
    drawCircle(ink.c.edgeDark, r)
    drawCircle(Brush.verticalGradient(listOf(METAL_TOP, METAL_LOW)), r * 0.96f)
    drawCircle(Brush.radialGradient(listOf(Color.Black, Palette.Slot), center, r * 0.8f), r * 0.78f)
    val on = t.x != 0f || t.y != 0f
    if (on) drawCircle(Palette.MikaYellow.copy(alpha = 0.7f), r * 0.78f, style = Stroke(2.dp.toPx()))
    val at = center + Offset(t.x, t.y) * (r * 0.36f)
    drawCircle(Color.Black.copy(alpha = 0.45f), r * 0.52f, at + Offset(0f, r * 0.08f))
    drawCircle(Brush.verticalGradient(listOf(CAP, CAP_LOW), at.y - r * 0.5f, at.y + r * 0.5f), r * 0.5f, at)
    drawCircle(ink.c.edgeDark, r * 0.5f, at, style = Stroke(2.dp.toPx()))
    drawCircle(CAP_LOW, r * 0.3f, at)
    drawCircle(Color.White.copy(alpha = 0.18f), r * 0.3f, at, style = Stroke(1.5f.dp.toPx()))
}

private fun DrawScope.drawCross(pressed: Set<PadButton>, ink: PadInk) {
    val s = size.minDimension
    val a = s * 0.34f
    val b = s * 0.66f
    val e = s * 0.02f
    val f = s - e
    val cut = s * 0.05f
    val cross = Path().apply {
        moveTo(a + cut, e)
        lineTo(b - cut, e)
        lineTo(b, e + cut)
        lineTo(b, a)
        lineTo(f - cut, a)
        lineTo(f, a + cut)
        lineTo(f, b - cut)
        lineTo(f - cut, b)
        lineTo(b, b)
        lineTo(b, f - cut)
        lineTo(b - cut, f)
        lineTo(a + cut, f)
        lineTo(a, f - cut)
        lineTo(a, b)
        lineTo(e + cut, b)
        lineTo(e, b - cut)
        lineTo(e, a + cut)
        lineTo(e + cut, a)
        lineTo(a, a)
        lineTo(a, e + cut)
        close()
    }
    drawPath(cross, Brush.verticalGradient(listOf(METAL_TOP, METAL_LOW)))
    drawPath(cross, ink.c.edgeDark, style = Stroke(3.dp.toPx()))
    drawCircle(Palette.Slot, s * 0.07f, Offset(s / 2, s / 2))
    ARROWS.forEach { (button, d) ->
        val at = Offset(s / 2, s / 2) + d * (s * 0.33f)
        val side = Offset(-d.y, d.x) * (s * 0.07f)
        val tip = d * (s * 0.08f)
        val arrow = Path().apply {
            moveTo((at + tip).x, (at + tip).y)
            lineTo((at + side - tip).x, (at + side - tip).y)
            lineTo((at - side - tip).x, (at - side - tip).y)
            close()
        }
        if (button in pressed) drawCircle(Palette.MikaYellow.copy(alpha = 0.22f), s * 0.17f, at)
        drawPath(arrow, if (button in pressed) Palette.MikaYellow else Palette.Steel)
    }
}

private val ARROWS = mapOf(
    PadButton.UP to Offset(0f, -1f),
    PadButton.DOWN to Offset(0f, 1f),
    PadButton.LEFT to Offset(-1f, 0f),
    PadButton.RIGHT to Offset(1f, 0f),
)

private fun DrawScope.drawFaceKey(b: PadButton, at: Offset, on: Boolean, ink: PadInk) {
    val r = size.minDimension * 0.18f
    val low = if (on) 0f else r * 0.14f
    drawCircle(ink.c.edgeDark, r * 1.08f, at + Offset(0f, r * 0.14f))
    val top = at + Offset(0f, r * 0.14f - low)
    drawCircle(Brush.verticalGradient(listOf(METAL_TOP, METAL_LOW), top.y - r, top.y + r), r, top)
    drawCircle(if (on) Palette.MikaYellow else Color.White.copy(alpha = 0.16f), r * 0.94f, top, style = Stroke((if (on) 2.5f else 1.2f).dp.toPx()))
    val color = if (on) Palette.MikaYellow else Palette.PaperText
    if (ink.style == PadStyle.XBOX) label(XBOX.getValue(b), top, r * 0.95f, color, ink) else mark(b, top, r * 0.42f, color)
}

private val XBOX = mapOf(PadButton.NORTH to "Y", PadButton.SOUTH to "A", PadButton.WEST to "X", PadButton.EAST to "B")

// رموزنا الخاصة: سهم مزدوج للأعلى، شرطتا الدرع، قضيبان، ونقطة داخل حلقة مفتوحة
private fun DrawScope.mark(b: PadButton, at: Offset, u: Float, color: Color) {
    val w = u * 0.32f
    fun line(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(color, at + Offset(x1 * u, y1 * u), at + Offset(x2 * u, y2 * u), w, StrokeCap.Butt)
    when (b) {
        PadButton.NORTH -> listOf(-0.55f, 0.35f).forEach { y ->
            line(-0.9f, y + 0.55f, 0f, y - 0.3f)
            line(0.9f, y + 0.55f, 0f, y - 0.3f)
        }

        PadButton.SOUTH -> {
            line(-0.75f, 0.9f, 0f, -0.9f)
            line(0.1f, 0.9f, 0.85f, -0.9f)
        }

        PadButton.WEST -> {
            line(-0.85f, -0.45f, 0.85f, -0.45f)
            line(-0.85f, 0.45f, 0.85f, 0.45f)
        }

        else -> {
            drawCircle(color, u * 0.32f, at)
            listOf(30f, 210f).forEach { start -> drawArc(color, start, 120f, false, at - Offset(u, u), Size(u * 2, u * 2), style = Stroke(w * 0.9f)) }
        }
    }
}

private fun DrawScope.drawPlateKey(part: PadPart, on: Boolean, ink: PadInk) {
    val depth = size.height * 0.1f
    val r = CornerRadius(size.height * 0.22f)
    val body = Size(size.width, size.height - depth)
    val y = if (on) depth else 0f
    drawRoundRect(ink.c.edgeDark, Offset(0f, depth), body, r)
    val shoulder = part in SHOULDERS
    drawRoundRect(Brush.verticalGradient(if (shoulder) listOf(CAP, CAP_LOW) else listOf(METAL_TOP, METAL_LOW)), Offset(0f, y), body, r)
    val rim = if (on) Palette.MikaYellow else Color.White.copy(alpha = 0.18f)
    drawRoundRect(rim, Offset(1f, y + 1f), Size(body.width - 2f, body.height - 2f), r, Stroke((if (on) 2.5f else 1.2f).dp.toPx()))
    val at = Offset(center.x, y + body.height / 2)
    val color = if (on) Palette.MikaYellow else Palette.PaperText
    val u = body.height * 0.2f
    when (part) {
        PadPart.HOME -> drawCircle(Palette.MikaYellow, u, at)

        PadPart.START -> listOf(-1, 0, 1).forEach { i ->
            drawLine(color, at + Offset(-u * 1.2f, i * u * 0.9f), at + Offset(u * 1.2f, i * u * 0.9f), u * 0.4f)
        }

        PadPart.SELECT -> listOf(-1, 0, 1).forEach { i -> drawCircle(color, u * 0.32f, at + Offset(i * u, 0f)) }

        else -> label(padLabel(part, ink.style), at, body.height * 0.62f, color, ink)
    }
}

private val SHOULDERS = setOf(PadPart.L1, PadPart.L2, PadPart.R1, PadPart.R2)

/** الاسم القصير المكتوب على الزر. */
internal fun padLabel(part: PadPart, style: PadStyle): String = if (style == PadStyle.PLAYSTATION) {
    part.name
} else {
    when (part) {
        PadPart.L1 -> "LB"
        PadPart.R1 -> "RB"
        PadPart.L2 -> "LT"
        PadPart.R2 -> "RT"
        PadPart.L3 -> "LS"
        PadPart.R3 -> "RS"
        else -> part.name
    }
}

private fun DrawScope.label(s: String, at: Offset, height: Float, color: Color, ink: PadInk) {
    val style = ink.font.copy(color = color, fontSize = (height * 0.72f).toSp(), fontWeight = FontWeight.Bold)
    val l = ink.text.measure(s, style, maxLines = 1, softWrap = false)
    drawText(l, topLeft = at - Offset(l.size.width / 2f, l.size.height / 2f))
}
