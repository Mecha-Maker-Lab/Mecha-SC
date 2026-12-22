package com.mmlab.supercontroller.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.mmlab.supercontroller.designsystem.theme.CardShape
import com.mmlab.supercontroller.designsystem.theme.Depth
import com.mmlab.supercontroller.designsystem.theme.Oz
import com.mmlab.supercontroller.designsystem.theme.OzColors
import com.mmlab.supercontroller.designsystem.theme.Rivet

/**
 * لوح درع: سطح معدني بتدرج خفيف، حافة عليا مضيئة، حافة داكنة، وسماكة سفلية [depth].
 * [press] من 0 إلى 1 يغمر اللوح في سماكته. [rivets] برغيان في الزاويتين غير المقطوعتين.
 */
fun Modifier.armorPlate(
    c: OzColors,
    fill: Color = c.surface,
    shape: Shape = CardShape,
    depth: Dp = Depth.plate,
    press: Float = 0f,
    rivets: Boolean = false,
): Modifier = drawWithCache {
    val outline = shape.createOutline(size, layoutDirection, this)
    val path = Path().apply { addOutline(outline) }
    val metal = Brush.verticalGradient(
        0f to lerp(fill, c.edgeLight, HIGHLIGHT),
        0.45f to fill,
        1f to lerp(fill, c.edgeDark, SHADE),
    )
    val base = lerp(fill, c.edgeDark, BASE_SHADE)
    val edge = Brush.verticalGradient(0f to c.edgeLight.copy(alpha = 0.9f), 0.35f to c.edgeLight.copy(alpha = 0.15f), 1f to Color.Transparent)
    val thick = depth.toPx()
    val outer = Stroke(1.5.dp.toPx())
    val inner = Stroke(1.dp.toPx())
    val rtl = layoutDirection == LayoutDirection.Rtl
    onDrawBehind {
        translate(0f, thick) {
            drawPath(path, base)
            drawPath(path, c.edgeDark, style = outer)
        }
        translate(0f, thick * press) {
            drawPath(path, metal)
            translate(0f, inner.width) { drawPath(path, edge, style = inner) }
            drawPath(path, c.edgeDark, style = outer)
            if (rivets) {
                val i = Rivet.inset.toPx()
                val start = if (rtl) size.width - i else i
                val end = if (rtl) i else size.width - i
                drawRivet(Offset(start, i), c)
                drawRivet(Offset(end, size.height - i), c)
            }
        }
    }
}

/** برغي معدني صغير بضوء من الأعلى. */
fun DrawScope.drawRivet(at: Offset, c: OzColors, radius: Float = Rivet.diameter.toPx() / 2) {
    drawCircle(c.edgeDark, radius * 1.35f, at)
    drawCircle(if (c.isDark) BOLT else lerp(BOLT, Color.White, 0.2f), radius, at)
    drawCircle(Color.White.copy(alpha = 0.7f), radius * 0.35f, at - Offset(radius * 0.3f, radius * 0.35f))
}

/** ضوء حالة: داخل فتحة داكنة، أصفر حين يعمل ومطفأ حين يقف. لا يُعتمد عليه وحده؛ يصاحبه نص دائمًا. */
@Composable
fun PowerLed(on: Boolean, modifier: Modifier = Modifier, color: Color = Oz.colors.power) {
    val c = Oz.colors
    Canvas(modifier.size(width = 22.dp, height = 10.dp)) {
        val r = CornerRadius(size.height / 2)
        drawRoundRect(c.slot, cornerRadius = r)
        val pad = size.height * 0.26f
        val s = Size(size.width - pad * 2, size.height - pad * 2)
        if (on) drawRoundRect(color.copy(alpha = 0.35f), Offset(pad / 3, pad / 3), Size(size.width - pad / 1.5f, size.height - pad / 1.5f), r)
        drawRoundRect(if (on) color else c.edgeSteelOff(), Offset(pad, pad), s, CornerRadius(s.height / 2))
    }
}

private fun OzColors.edgeSteelOff() = Color(0xFF2A364D)

/**
 * خلفية التطبيق كله: جدار من ألواح درع كبيرة بفواصل محفورة وبراغٍ، وضوء خافت من الأعلى.
 * ثابتة (بلا حركة) وتُحسب مرة لكل مقاس كي لا تبطئ التمرير.
 */
@Composable
fun ArmorBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val c = Oz.colors
    Box(
        modifier.drawWithCache {
            val area = size
            val u = 132.dp.toPx()
            val cut = u * 0.16f
            val groove = Stroke(2.5.dp.toPx())
            val light = Stroke(1.dp.toPx())
            val base = Brush.verticalGradient(0f to lerp(c.background, c.edgeLight, 0.12f), 0.35f to c.background, 1f to lerp(c.background, c.edgeDark, 0.25f))
            // صفوف بألواح متفاوتة العرض: زوايا مقطوعة، وكل صف مزاح عن الذي قبله
            val plates = buildList<Triple<Offset, Size, Int>> {
                var y = -u * 0.3f
                var row = 0
                while (y < area.height) {
                    val h = u * ROW_HEIGHTS[row % ROW_HEIGHTS.size]
                    var x = -u * ROW_SHIFT[row % ROW_SHIFT.size]
                    var col = row
                    while (x < area.width) {
                        val w = u * COL_WIDTHS[col % COL_WIDTHS.size]
                        add(Triple(Offset(x, y), Size(w, h), (row * 3 + col) % 4))
                        x += w
                        col++
                    }
                    y += h
                    row++
                }
            }
            val shapes = plates.map { (o, s, tone) ->
                Path().apply {
                    moveTo(o.x + cut, o.y)
                    lineTo(o.x + s.width, o.y)
                    lineTo(o.x + s.width, o.y + s.height - cut)
                    lineTo(o.x + s.width - cut, o.y + s.height)
                    lineTo(o.x, o.y + s.height)
                    lineTo(o.x, o.y + cut)
                    close()
                } to tone
            }
            onDrawBehind {
                drawRect(base)
                shapes.forEach { (p, tone) ->
                    if (tone == 1) drawPath(p, c.edgeLight.copy(alpha = 0.05f))
                    if (tone == 3) drawPath(p, c.edgeDark.copy(alpha = if (c.isDark) 0.28f else 0.06f))
                    drawPath(p, c.edgeDark.copy(alpha = if (c.isDark) 0.75f else 0.22f), style = groove)
                    translate(light.width * 1.5f, light.width * 1.5f) {
                        drawPath(p, c.edgeLight.copy(alpha = if (c.isDark) 0.16f else 0.7f), style = light)
                    }
                }
                plates.forEach { (o, s, tone) ->
                    if (tone == 0) {
                        val i = cut * 0.9f
                        drawBackRivet(Offset(o.x + s.width - i, o.y + i), c)
                        drawBackRivet(Offset(o.x + i, o.y + s.height - i), c)
                    }
                }
            }
        },
        content = content,
    )
}

/** برغي الخلفية: أهدأ من براغي البطاقات حتى لا يزاحم المحتوى. */
private fun DrawScope.drawBackRivet(at: Offset, c: OzColors) {
    val r = 3.dp.toPx()
    drawCircle(c.edgeDark.copy(alpha = if (c.isDark) 0.8f else 0.3f), r, at)
    drawCircle(c.edgeLight.copy(alpha = 0.35f), r * 0.55f, at - Offset(r * 0.2f, r * 0.2f))
}

private val BOLT = Color(0xFFA59C8B)
private const val HIGHLIGHT = 0.16f
private const val SHADE = 0.28f
private const val BASE_SHADE = 0.62f
private val ROW_HEIGHTS = floatArrayOf(1.15f, 0.72f, 1.4f, 0.9f)
private val ROW_SHIFT = floatArrayOf(0.35f, 0.8f, 0.1f, 0.55f)
private val COL_WIDTHS = floatArrayOf(1.5f, 0.85f, 1.9f, 1.1f, 0.65f)
