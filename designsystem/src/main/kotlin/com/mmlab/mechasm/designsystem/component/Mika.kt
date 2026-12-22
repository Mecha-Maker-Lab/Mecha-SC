package com.mmlab.mechasm.designsystem.component

import androidx.compose.runtime.getValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.mmlab.mechasm.designsystem.theme.Palette
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** مواضع العينين في رسم الوجه المعتمد (نسبة من العرض والارتفاع). */
object MikaEyes {
    val left = Offset(0.354f, 0.494f)
    val right = Offset(0.640f, 0.492f)
    const val RADIUS = 0.045f
}

/** توهج دائري ناعم حول العين. */
fun DrawScope.drawEyeGlow(eye: Offset, color: Color, alpha: Float) {
    val c = Offset(eye.x * size.width, eye.y * size.height)
    val r = size.minDimension * MikaEyes.RADIUS * 2.2f
    drawCircle(Brush.radialGradient(listOf(color.copy(alpha = alpha.coerceIn(0f, 1f)), Color.Transparent), c, r), r, c)
}

/** شرر كهربائي متقطع حول العين المكسورة: خطوط متكسّرة صفراء تتبدّل كل إطار. */
fun DrawScope.drawCrackle(eye: Offset, frame: Int, alpha: Float) {
    val c = Offset(eye.x * size.width, eye.y * size.height)
    val r = size.minDimension * MikaEyes.RADIUS
    drawCircle(Color.Red.copy(alpha = 0.55f * alpha), r * 0.5f, c)
    val rnd = Random(frame)
    repeat(3) {
        val angle = rnd.nextFloat() * 6.283f
        val path = Path().apply {
            moveTo(c.x, c.y)
            var x = c.x
            var y = c.y
            repeat(4) { i ->
                val step = r * (0.5f + rnd.nextFloat() * 0.5f)
                val a = angle + (rnd.nextFloat() - 0.5f) * 1.2f
                x += cos(a) * step
                y += sin(a) * step
                lineTo(x, y)
            }
        }
        drawPath(path, Palette.MikaYellow.copy(alpha = alpha), style = Stroke(r * 0.12f, cap = StrokeCap.Round))
    }
}
