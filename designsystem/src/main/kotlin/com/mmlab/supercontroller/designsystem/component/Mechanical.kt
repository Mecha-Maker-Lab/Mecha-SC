package com.mmlab.supercontroller.designsystem.component

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mmlab.supercontroller.designsystem.theme.Motion
import com.mmlab.supercontroller.designsystem.theme.Oz
import kotlin.math.floor
import kotlinx.coroutines.delay

/**
 * مؤشر التحميل الميكانيكي: ذراع بمفصلين تدور بخطوات "تكة" (لا حركة ناعمة ولا ترس).
 * لا يظهر إلا بعد 300 مللي ثانية حتى لا يومض في العمليات السريعة.
 */
@Composable
fun MechanicalLoader(description: String, modifier: Modifier = Modifier) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(Motion.LOADER_DELAY)
        visible = true
    }
    if (!visible) {
        Box(modifier.size(48.dp))
        return
    }
    val c = Oz.colors
    val reduced = Oz.reducedMotion
    val transition = rememberInfiniteTransition(label = "loader")
    val t by transition.animateFloat(0f, TICKS.toFloat(), infiniteRepeatable(tween(TICK_MS * TICKS, easing = LinearEasing)), label = "tick")
    val step = if (reduced) 0f else floor(t)
    Canvas(modifier.size(48.dp).semantics { contentDescription = description }) {
        val center = Offset(size.width / 2, size.height / 2)
        val arm = size.minDimension * 0.32f
        val w = size.minDimension * 0.09f
        rotate(step * (360f / TICKS), center) {
            val joint = center + Offset(arm, 0f)
            drawLine(c.ink, center, joint, w, StrokeCap.Round)
            rotate(45f, joint) { drawLine(c.accent, joint, joint + Offset(arm * 0.6f, 0f), w, StrokeCap.Round) }
            drawCircle(c.ink, w * 0.9f, joint)
            drawCircle(c.surface, w * 0.35f, joint)
        }
        drawCircle(c.ink, w * 1.2f, center)
        drawCircle(c.surface, w * 0.45f, center)
    }
}

/** شريط تقدم ميكانيكي: مسار مقسّم يمتلئ مقطعًا بمقطع. [progress] بين 0 و1. */
@Composable
fun SegmentedProgress(progress: Float, description: String, modifier: Modifier = Modifier, segments: Int = 10) {
    val c = Oz.colors
    val p = progress.coerceIn(0f, 1f)
    Canvas(
        modifier.fillMaxWidth().height(14.dp).semantics {
            contentDescription = description
            progressBarRangeInfo = ProgressBarRangeInfo(p, 0f..1f)
        },
    ) {
        val gap = 3.dp.toPx()
        val segW = (size.width - gap * (segments - 1)) / segments
        val filled = floor(p * segments).toInt()
        repeat(segments) { i ->
            // يمتلئ من بداية السطر: من اليمين في العربية
            val start = i * (segW + gap)
            val x = if (layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl) size.width - start - segW else start
            val tl = Offset(x, 0f)
            if (i < filled) drawRoundRect(c.accent, tl, Size(segW, size.height), CornerRadius(2.dp.toPx()))
            drawRoundRect(c.ink, tl, Size(segW, size.height), CornerRadius(2.dp.toPx()), style = Stroke(1.dp.toPx()))
        }
    }
}

private const val TICKS = 8
private const val TICK_MS = 140
