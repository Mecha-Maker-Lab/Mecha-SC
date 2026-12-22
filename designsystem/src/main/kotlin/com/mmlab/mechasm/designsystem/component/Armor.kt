package com.mmlab.mechasm.designsystem.component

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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mmlab.mechasm.designsystem.theme.CardShape
import com.mmlab.mechasm.designsystem.theme.Depth
import com.mmlab.mechasm.designsystem.theme.Oz
import com.mmlab.mechasm.designsystem.theme.OzColors

/**
 * لوح درع: سطح معدني بتدرج خفيف، حافة عليا مضيئة، حافة داكنة، وسماكة سفلية [depth].
 * [press] من 0 إلى 1 يغمر اللوح في سماكته.
 */
fun Modifier.armorPlate(c: OzColors, fill: Color = c.surface, shape: Shape = CardShape, depth: Dp = Depth.plate, press: Float = 0f): Modifier = drawWithCache {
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
    onDrawBehind {
        translate(0f, thick) {
            drawPath(path, base)
            drawPath(path, c.edgeDark, style = outer)
        }
        translate(0f, thick * press) {
            drawPath(path, metal)
            translate(0f, inner.width) { drawPath(path, edge, style = inner) }
            drawPath(path, c.edgeDark, style = outer)
        }
    }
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
 * خلفية التطبيق كله: سطح هادئ بضوء خافت من الأعلى وثلاثة فواصل ألواح مائلة لا تزاحم المحتوى.
 * ثابتة (بلا حركة) وتُحسب مرة لكل مقاس كي لا تبطئ التمرير.
 */
@Composable
fun ArmorBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val c = Oz.colors
    Box(
        modifier.drawWithCache {
            val base = Brush.verticalGradient(0f to lerp(c.background, c.edgeLight, 0.1f), 0.4f to c.background)
            val seam = c.edgeDark.copy(alpha = if (c.isDark) 0.45f else 0.1f)
            val width = 2.dp.toPx()
            val cut = 28.dp.toPx()
            val seams = SEAMS.map { (at, bend) ->
                val y = size.height * at
                val x = size.width * bend
                Path().apply {
                    moveTo(0f, y)
                    lineTo(x, y)
                    lineTo(x + cut, y + cut)
                    lineTo(size.width, y + cut)
                }
            }
            onDrawBehind {
                drawRect(base)
                seams.forEach { drawPath(it, seam, style = Stroke(width)) }
            }
        },
        content = content,
    )
}

private const val HIGHLIGHT = 0.08f
private const val SHADE = 0.1f
private const val BASE_SHADE = 0.62f

/** موضع كل فاصل من ارتفاع الشاشة، وموضع انكساره من عرضها. */
private val SEAMS = listOf(0.18f to 0.62f, 0.52f to 0.24f, 0.84f to 0.7f)
