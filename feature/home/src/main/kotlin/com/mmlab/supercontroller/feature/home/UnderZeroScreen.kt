@file:Suppress("MagicNumber")

package com.mmlab.supercontroller.feature.home

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mmlab.supercontroller.designsystem.component.OzTopBar
import com.mmlab.supercontroller.designsystem.component.RivetedCard
import com.mmlab.supercontroller.designsystem.component.drawRivet
import com.mmlab.supercontroller.designsystem.theme.Oz
import com.mmlab.supercontroller.designsystem.theme.OzColors
import com.mmlab.supercontroller.designsystem.theme.Palette
import com.mmlab.supercontroller.designsystem.theme.Spacing

/** قسم Under Zero القادم: بوابة مدرّعة مغلقة يتسرب من شقها ضوء. لا يَعِد بتقنيات محددة. */
@Composable
fun UnderZeroScreen(onBack: () -> Unit) {
    val c = Oz.colors
    val loop = rememberInfiniteTransition(label = "gate")
    val pulse by loop.animateFloat(0.45f, 1f, infiniteRepeatable(tween(PULSE_MS), RepeatMode.Reverse), label = "gatePulse")
    val light = if (Oz.reducedMotion) 0.75f else pulse
    Column(Modifier.fillMaxSize()) {
        OzTopBar(stringResource(R.string.card_under_zero), onBack = onBack, backLabel = stringResource(R.string.back))
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.screen),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.lg),
        ) {
            Canvas(Modifier.widthIn(max = 420.dp).fillMaxWidth().aspectRatio(1.05f)) { drawGate(c, light) }
            Text(stringResource(R.string.card_soon), style = MaterialTheme.typography.displaySmall, color = c.ink, textAlign = TextAlign.Center)
            RivetedCard(Modifier.widthIn(max = Spacing.contentMaxWidth).fillMaxWidth()) {
                Text(stringResource(R.string.under_zero_body), style = MaterialTheme.typography.bodyLarge, color = c.ink)
            }
        }
    }
}

private fun DrawScope.drawGate(c: OzColors, light: Float) {
    val frame = size.minDimension * 0.06f
    drawRect(c.edgeDark)
    drawRect(
        Brush.verticalGradient(listOf(Color(0xFF55637D), Color(0xFF2A3650))),
        Offset(frame * 0.3f, frame * 0.3f),
        Size(
            size.width - frame * 0.6f,
            size.height - frame * 0.6f,
        ),
    )
    val inner = Size(size.width - frame * 2, size.height - frame * 2)
    drawRect(Color.Black, Offset(frame, frame), inner)
    // الضوء خلف الشق المائل
    val gap = size.width * 0.012f
    clipRect(frame, frame, size.width - frame, size.height - frame) {
        rotate(TILT) {
            drawRect(Palette.Holo.copy(alpha = light), Offset(center.x - gap * 2, -size.height), Size(gap * 4, size.height * 3))
            listOf(-1, 1).forEach { side ->
                val x = if (side < 0) center.x - gap - size.width else center.x + gap
                val metal = if (side < 0) listOf(Color(0xFF1B2740), Color(0xFF31405E)) else listOf(Color(0xFF31405E), Color(0xFF1B2740))
                drawRect(Brush.horizontalGradient(metal, x, x + size.width), Offset(x, -size.height), Size(size.width, size.height * 3))
                // أضلاع التقوية
                repeat(RIBS) { i ->
                    val rx = center.x + side * (gap + size.width * (0.12f + i * 0.11f))
                    drawLine(c.edgeDark, Offset(rx, -size.height), Offset(rx, size.height * 2), 4.dp.toPx())
                    drawLine(c.edgeLight.copy(alpha = 0.25f), Offset(rx + 3.dp.toPx(), -size.height), Offset(rx + 3.dp.toPx(), size.height * 2), 1.dp.toPx())
                }
            }
            drawRect(
                Brush.horizontalGradient(
                    listOf(Color.Transparent, Palette.Holo.copy(alpha = 0.35f * light), Color.Transparent),
                    center.x - gap * 14,
                    center.x + gap * 14,
                ),
                Offset(center.x - gap * 14, -size.height),
                Size(gap * 28, size.height * 3),
            )
        }
        // شريط عنابي عرضي وقفل في الوسط
        drawRect(Color(0xFF5E1226), Offset(frame, center.y - size.height * 0.07f), Size(inner.width, size.height * 0.14f))
        drawRect(c.edgeDark, Offset(frame, center.y - size.height * 0.07f), Size(inner.width, 3.dp.toPx()))
        drawRect(c.edgeDark, Offset(frame, center.y + size.height * 0.07f), Size(inner.width, 3.dp.toPx()))
    }
    val r = size.minDimension * 0.13f
    drawCircle(c.edgeDark, r * 1.12f)
    drawCircle(Brush.verticalGradient(listOf(Color(0xFF8A97AE), Color(0xFF3B475E)), center.y - r, center.y + r), r)
    drawCircle(Color(0xFF070B14), r * 0.62f)
    drawCircle(Brush.radialGradient(listOf(Palette.Holo.copy(alpha = light), Color.Transparent), center, r * 0.62f), r * 0.62f)
    listOf(
        Offset(frame / 2, frame / 2),
        Offset(size.width - frame / 2, frame / 2),
        Offset(frame / 2, size.height - frame / 2),
        Offset(
            size.width - frame / 2,
            size.height - frame / 2,
        ),
    )
        .forEach { drawRivet(it, c, 5.dp.toPx()) }
}

private const val PULSE_MS = 1900
private const val TILT = 14f
private const val RIBS = 4
