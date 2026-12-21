package com.mmlab.supercontroller.designsystem.component

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.mmlab.supercontroller.designsystem.R
import com.mmlab.supercontroller.designsystem.theme.Oz
import com.mmlab.supercontroller.designsystem.theme.Palette
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** حالات ميكا: الوجه نفسه دائمًا (الرسم المعتمد)، والحركة طبقات فوقه فقط. */
enum class MikaState { IDLE, LISTENING, THINKING, SUCCESS, ERROR, WAVING }

/** مواضع العينين في رسم الوجه المعتمد (نسبة من العرض والارتفاع). */
object MikaEyes {
    val left = Offset(0.354f, 0.494f)
    val right = Offset(0.640f, 0.492f)
    const val RADIUS = 0.045f
}

/**
 * وجه ميكا المعتمد مع طبقات الحركة: نبض العين اليسرى الصفراء، وشرر العين المكسورة،
 * وحلقة الاستماع، وومضة التفكير، وتلوين النجاح أو الخطأ. مع إيقاف الحركة: الوجه ثابت.
 */
@Composable
fun MikaFace(state: MikaState, modifier: Modifier = Modifier, description: String? = null) {
    val reduced = Oz.reducedMotion
    val t = rememberInfiniteTransition(label = "mika")
    val pulse by t.animateFloat(0f, 1f, infiniteRepeatable(tween(PULSE_MS, easing = LinearEasing), RepeatMode.Reverse), label = "pulse")
    val tick by t.animateFloat(0f, 1f, infiniteRepeatable(tween(CRACKLE_MS, easing = LinearEasing)), label = "tick")
    Box(modifier.aspectRatio(1f).let { m -> if (description != null) m.semantics { contentDescription = description } else m }) {
        Image(painterResource(R.drawable.mika_face), contentDescription = null, modifier = Modifier.fillMaxSize())
        Canvas(Modifier.fillMaxSize()) {
            val p = if (reduced) 0.6f else pulse
            drawEyeGlow(MikaEyes.left, Palette.MikaYellow, 0.35f + 0.45f * p)
            drawCrackle(MikaEyes.right, if (reduced) 0 else (tick * FRAMES).toInt(), if (reduced) 0.5f else 0.4f + 0.6f * p)
            when (state) {
                MikaState.LISTENING -> drawCircle(
                    Palette.MikaYellow.copy(alpha = 0.5f * (1 - p)),
                    size.minDimension * (0.46f + 0.04f * p),
                    style = Stroke(size.minDimension * 0.012f),
                )

                MikaState.THINKING -> drawEyeGlow(MikaEyes.left, Color.White, 0.5f * p)

                MikaState.SUCCESS -> drawCircle(Color(0xFF9EE6B0).copy(alpha = 0.55f), size.minDimension * 0.47f, style = Stroke(size.minDimension * 0.014f))

                MikaState.ERROR -> drawEyeGlow(MikaEyes.right, Color.Red, 0.6f)

                MikaState.WAVING -> drawEyeGlow(MikaEyes.left, Palette.MikaYellow, 0.4f * p)

                MikaState.IDLE -> Unit
            }
        }
    }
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

private const val PULSE_MS = 1200
private const val CRACKLE_MS = 900
private const val FRAMES = 9f
