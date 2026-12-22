package com.mmlab.supercontroller.designsystem.component

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.mmlab.supercontroller.designsystem.theme.Oz
import com.mmlab.supercontroller.designsystem.theme.Palette
import kotlin.random.Random

/**
 * ميكا كهولوغرام: يتكوّن من الأسفل إلى الأعلى داخل شعاع ([rise] من 0 إلى 1)، بألوانه مع طبقة زرقاء وخطوط مسح،
 * ويتفكك إلى نقاط ضوء حين يختفي ([dissolve] من 0 إلى 1). مع إيقاف الحركة تبقى الطبقة الزرقاء فقط.
 */
@Composable
fun HoloMika(
    state: MikaState,
    modifier: Modifier = Modifier,
    description: String? = null,
    rise: Float = 1f,
    dissolve: Float = 0f,
    talk: Float = 0f,
    hear: Float = 0f,
) {
    val reduced = Oz.reducedMotion
    val t = rememberInfiniteTransition(label = "holo")
    val scan by t.animateFloat(0f, 1f, infiniteRepeatable(tween(SCAN_MS, easing = LinearEasing)), label = "scan")
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) { drawBeam((rise * 1.6f).coerceAtMost(1f) * (1f - dissolve)) }
        MikaFace(
            state,
            Modifier
                .graphicsLayer {
                    compositingStrategy = CompositingStrategy.Offscreen
                    alpha = (1f - dissolve * 1.5f).coerceIn(0f, 1f)
                    // ارتعاشة قصيرة أثناء التكوّن فقط
                    translationX = if (reduced || rise >= 1f) 0f else (Random((rise * 40).toInt()).nextFloat() - 0.5f) * 14f * (1f - rise)
                }
                .drawWithContent {
                    val edge = size.height * (1f - rise)
                    clipRect(top = edge) { this@drawWithContent.drawContent() }
                    drawRect(Palette.Holo.copy(alpha = 0.16f + 0.4f * (1f - rise)), blendMode = BlendMode.SrcAtop)
                    if (!reduced) drawScanLines(scan)
                    if (rise < 1f) {
                        drawRect(Palette.Holo, Offset(0f, edge), Size(size.width, 3.dp.toPx()), blendMode = BlendMode.SrcAtop)
                    }
                },
            description,
            talk,
            hear,
        )
        if (dissolve > 0f) Canvas(Modifier.fillMaxSize()) { drawSparks(dissolve) }
    }
}

/** خطوط مسح أفقية رفيعة، وشريط أفتح يصعد ببطء. */
fun DrawScope.drawScanLines(phase: Float) {
    val gap = 4.dp.toPx()
    var y = 0f
    while (y < size.height) {
        drawRect(Color.Black.copy(alpha = 0.16f), Offset(0f, y), Size(size.width, gap * 0.35f), blendMode = BlendMode.SrcAtop)
        y += gap
    }
    val band = size.height * 0.16f
    val top = size.height - phase * (size.height + band * 2) + band
    drawRect(
        Brush.verticalGradient(listOf(Color.Transparent, Palette.Holo.copy(alpha = 0.32f), Color.Transparent), top - band, top),
        Offset(0f, top - band),
        Size(size.width, band),
        blendMode = BlendMode.SrcAtop,
    )
}

/** الشعاع: مخروط ضوء من الأسفل مع قاعدة مضيئة. */
fun DrawScope.drawBeam(power: Float) {
    if (power <= 0f) return
    val cx = size.width / 2
    val foot = size.width * 0.16f
    val head = size.width * (0.18f + 0.36f * power)
    val top = size.height * (1f - power)
    val cone = Path().apply {
        moveTo(cx - foot, size.height)
        lineTo(cx - head, top)
        lineTo(cx + head, top)
        lineTo(cx + foot, size.height)
        close()
    }
    drawPath(cone, Brush.verticalGradient(listOf(Color.Transparent, Palette.Holo.copy(alpha = 0.34f * power)), top, size.height))
    val base = Size(foot * 3.4f, size.height * 0.05f)
    drawOval(
        Brush.radialGradient(
            listOf(Color.White.copy(alpha = 0.9f * power), Palette.Holo.copy(alpha = 0.5f * power), Color.Transparent),
            Offset(cx, size.height),
            base.width / 2,
        ),
        Offset(cx - base.width / 2, size.height - base.height / 2),
        base,
    )
}

/** نقاط ضوء تصعد وتخفت (مواضع ثابتة البذرة). */
private fun DrawScope.drawSparks(t: Float) {
    val rnd = Random(SPARK_SEED)
    repeat(SPARKS) { i ->
        val x = size.width * (0.15f + 0.7f * rnd.nextFloat())
        val y = size.height * (0.1f + 0.8f * rnd.nextFloat())
        val speed = 0.4f + rnd.nextFloat()
        val drift = (rnd.nextFloat() - 0.5f) * size.width * 0.3f
        val r = (1.2f + 2.2f * rnd.nextFloat()).dp.toPx()
        val color = if (i % 5 == 0) Palette.MikaYellow else Palette.Holo
        drawCircle(color.copy(alpha = (1f - t) * (t * 4f).coerceAtMost(1f)), r, Offset(x + drift * t, y - size.height * 0.5f * speed * t))
    }
}

private const val SCAN_MS = 2600
private const val SPARKS = 70
private const val SPARK_SEED = 7
