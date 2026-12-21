package com.mmlab.supercontroller.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mmlab.supercontroller.designsystem.theme.Motion
import com.mmlab.supercontroller.designsystem.theme.Oz
import com.mmlab.supercontroller.designsystem.theme.Spacing
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * شاشة البداية المتحركة (3.5 ثانية) بعد SplashScreen الرسمية وبنفس لون خلفيتها:
 * يظهر المختبر ← يتصاعد الدخان ← يشير Oz وترسم خطوط الليزر الرفيعة من عينيه رمز التطبيق ← يظهر توقيع by MMLab.
 * الليزر خطوط دقيقة فقط: بلا توهج ولا حواف مضيئة. مع إيقاف الحركة يظهر الرمز مرسومًا مباشرة.
 * النقر يتخطى الباقي فقط بعد ظهور التوقيع.
 */
@Composable
fun AnimatedSplash(description: String, onFinished: () -> Unit) {
    val c = Oz.colors
    val reduced = Oz.reducedMotion
    val finished by rememberUpdatedState(onFinished)
    val lab = remember { Animatable(if (reduced) 1f else 0f) }
    val smoke = remember { Animatable(if (reduced) 1f else 0f) }
    val laser = remember { Animatable(if (reduced) 1f else 0f) }
    val signature = remember { Animatable(if (reduced) 1f else 0f) }

    LaunchedEffect(Unit) {
        if (reduced) {
            delay(REDUCED_HOLD_MS)
        } else {
            lab.animateTo(1f, tween(PHASE_LAB, easing = Motion.OutCubic))
            launch { smoke.animateTo(1f, tween(PHASE_SMOKE * 2, easing = LinearEasing)) }
            delay(PHASE_SMOKE.toLong())
            laser.animateTo(1f, tween(PHASE_LASER, easing = LinearEasing))
            signature.animateTo(1f, tween(PHASE_SIGNATURE, easing = Motion.OutCubic))
            delay(HOLD_MS)
        }
        finished()
    }
    val skip = Modifier.clickable(remember { MutableInteractionSource() }, null, enabled = signature.value >= 1f) { finished() }

    PatternBackground(Modifier.fillMaxSize().background(c.background).then(skip).semantics { contentDescription = description }) {
        Canvas(Modifier.fillMaxSize()) {
            val unit = minOf(size.width, size.height)
            // المختبر يرتفع من الأسفل
            val labW = unit * 0.42f
            val labOrigin = Offset(size.width * 0.5f - labW * 1.05f, size.height * 0.72f + (1f - lab.value) * unit * 0.2f)
            if (lab.value > 0f) drawLab(c, labOrigin, labW)
            // الدخان: دوائر مسطحة تتصاعد وتخفت
            val top = labChimneyTop(labOrigin, labW)
            repeat(SMOKE_PUFFS) { i ->
                val p = (smoke.value * SMOKE_PUFFS - i).coerceIn(0f, 1f)
                if (p >
                    0f
                ) {
                    drawCircle(
                        c.inkMuted.copy(alpha = 0.3f * (1f - p * 0.6f)),
                        labW * (0.05f + p * 0.05f),
                        top + Offset(p * labW * 0.15f, -p * labW * (0.3f + i * 0.12f)),
                    )
                }
            }
            // Oz يشير، والرمز فوق المختبر
            val ozH = unit * 0.42f
            val ozTopLeft = Offset(size.width * 0.5f + labW * 0.1f, size.height * 0.72f - ozH)
            val k = ozH / OzFrame.HEIGHT
            if (lab.value >= 1f || reduced) {
                withTransform({
                    translate(ozTopLeft.x, ozTopLeft.y)
                    scale(k, k, Offset.Zero)
                }) { drawOz(OzMood.POINTING, c) }
            }
            val symbolSize = unit * 0.3f
            val symbolTopLeft = Offset(size.width * 0.5f - symbolSize * 0.5f, size.height * 0.08f)
            if (laser.value > 0f) {
                // خطوط الليزر: من العينين إلى رأس القلم الذي يرسم الإطار الآن
                val pen = symbolTopLeft + Offset(symbolSize * (0.1f + 0.8f * laser.value), symbolSize * 0.14f)
                if (laser.value < 1f) {
                    listOf(OzFrame.leftEye, OzFrame.rightEye).forEach { eye ->
                        drawLine(c.accent, ozTopLeft + Offset(eye.x * k, eye.y * k), pen, 1.5.dp.toPx(), StrokeCap.Round)
                    }
                }
                translate(symbolTopLeft.x, symbolTopLeft.y) {
                    drawIntoSymbol(c, symbolSize, laser.value)
                }
            }
        }
        Box(Modifier.fillMaxSize().safeDrawingPadding().padding(bottom = Spacing.xl).alpha(signature.value), contentAlignment = Alignment.BottomCenter) {
            ByMmLab()
        }
    }
}

/** يرسم الرمز في مربع بالحجم المطلوب. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawIntoSymbol(
    c: com.mmlab.supercontroller.designsystem.theme.OzColors,
    s: Float,
    progress: Float,
) {
    val saved = drawContext.size
    drawContext.size = Size(s, s)
    drawAppSymbol(c, progress)
    drawContext.size = saved
}

private const val PHASE_LAB = 700
private const val PHASE_SMOKE = 600
private const val PHASE_LASER = 1300
private const val PHASE_SIGNATURE = 400
private const val HOLD_MS = 500L
private const val REDUCED_HOLD_MS = 1200L
private const val SMOKE_PUFFS = 4
