package com.mmlab.supercontroller.designsystem.component

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.mmlab.supercontroller.designsystem.R
import com.mmlab.supercontroller.designsystem.theme.CardShape
import com.mmlab.supercontroller.designsystem.theme.FieldShape
import com.mmlab.supercontroller.designsystem.theme.Oz
import com.mmlab.supercontroller.designsystem.theme.OzColors
import com.mmlab.supercontroller.designsystem.theme.Palette
import com.mmlab.supercontroller.designsystem.theme.Spacing
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** تبويب في لوحة القيادة. [magic] = زر البحث السحري الأكبر في الوسط. */
data class DeckTab(val label: String, val icon: Int, val selected: Boolean, val magic: Boolean = false, val onClick: () -> Unit)

/** شريط التبويبات السفلي: لوح درع واحد، والبحث في وسطه زر أكبر مرفوع بعدسة هولوغرام. */
@Composable
fun BottomDeck(tabs: List<DeckTab>, modifier: Modifier = Modifier) {
    val c = Oz.colors
    Row(
        modifier.fillMaxWidth().drawBehind { drawDeck(c) }.navigationBarsPadding().padding(horizontal = Spacing.xs, vertical = Spacing.xs).selectableGroup(),
        verticalAlignment = Alignment.Bottom,
    ) {
        tabs.forEach { t -> if (t.magic) MagicKey(t, Modifier.weight(1.1f)) else DeckKey(t, Modifier.weight(1f)) }
    }
}

/** الشاشات العريضة والتلفاز: اللوحة نفسها عمودية على الجانب، تعمل بالأسهم. */
@Composable
fun SideDeck(tabs: List<DeckTab>, modifier: Modifier = Modifier) {
    val c = Oz.colors
    Column(
        modifier.width(104.dp).fillMaxHeight().drawBehind {
            drawDeck(c)
        }.systemBarsPadding().verticalScroll(rememberScrollState()).padding(Spacing.xs).selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(Spacing.md, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        tabs.forEach { t -> if (t.magic) MagicKey(t, Modifier.fillMaxWidth()) else DeckKey(t, Modifier.fillMaxWidth()) }
    }
}

private fun DrawScope.drawDeck(c: OzColors) {
    drawRect(Brush.verticalGradient(listOf(lerp(c.surface, c.edgeLight, 0.14f), c.surface, lerp(c.surface, c.edgeDark, 0.45f))))
    drawLine(c.edgeDark, Offset.Zero, Offset(size.width, 0f), 3.dp.toPx())
    drawLine(c.edgeLight.copy(alpha = 0.6f), Offset(0f, 2.5.dp.toPx()), Offset(size.width, 2.5.dp.toPx()), 1.dp.toPx())
}

@Composable
private fun DeckKey(t: DeckTab, modifier: Modifier) {
    val c = Oz.colors
    val press = rememberPress()
    Column(
        modifier.mechaClick(press, FieldShape, onClick = t.onClick).semantics {
            selected = t.selected
        }.defaultMinSize(minHeight = 60.dp).padding(vertical = Spacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    ) {
        PowerLed(t.selected)
        Icon(painterResource(t.icon), null, Modifier.size(26.dp), tint = if (t.selected) c.ink else c.inkMuted)
        DeckLabel(t.label, if (t.selected) c.ink else c.inkMuted)
    }
}

/** خمسة أسماء في سطر واحد: نحدّ تكبير الخط هنا فقط كي تبقى الكلمة كاملة. */
@Composable
private fun DeckLabel(text: String, color: Color) {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(MAX_LABEL_SCALE))) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

/** زر البحث السحري: عدسة هولوغرام يتوهج إطارها كل بضع ثوانٍ وتنبعث منها شرارات. */
@Composable
private fun MagicKey(t: DeckTab, modifier: Modifier) {
    val c = Oz.colors
    val press = rememberPress()
    Column(modifier.semantics(mergeDescendants = true) { selected = t.selected }, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.offset(
                y = -LIFT.dp,
            ).size(MAGIC.dp).armorPlate(c, c.plate, CardShape, press = press.amount).mechaClick(press, CardShape, onClick = t.onClick).semantics {
                contentDescription =
                    t.label
            },
            contentAlignment = Alignment.Center,
        ) { MagicLens(Modifier.size(46.dp), strong = t.selected) }
        DeckLabel(t.label, if (t.selected) c.ink else c.inkMuted)
    }
}

@Composable
fun MagicLens(modifier: Modifier = Modifier, strong: Boolean = false) {
    val reduced = Oz.reducedMotion
    val loop = rememberInfiniteTransition(label = "magic")
    val phase by loop.animateFloat(0f, 1f, infiniteRepeatable(tween(MAGIC_MS, easing = LinearEasing)), label = "magicPhase")
    val t = if (reduced) 0.12f else phase
    Canvas(modifier) {
        // التوهج في أول الدورة فقط، ثم هدوء
        val glow = max(if (strong) 0.55f else 0.25f, sin((t / GLOW_PART).coerceIn(0f, 1f) * PI).toFloat())
        val r = size.minDimension * 0.27f
        val at = Offset(size.width * 0.45f, size.height * 0.45f)
        drawCircle(Brush.radialGradient(listOf(Palette.Holo.copy(alpha = 0.55f * glow), Color.Transparent), at, r * 2.1f), r * 2.1f, at)
        drawCircle(
            Brush.radialGradient(
                listOf(Color.White.copy(alpha = 0.75f), Palette.Holo.copy(alpha = 0.6f), Color(0xFF0E3A66)),
                at - Offset(r * 0.35f, r * 0.4f),
                r * 1.6f,
            ),
            r,
            at,
        )
        val w = size.minDimension * 0.075f
        drawCircle(Color.White, r, at, style = Stroke(w))
        val d = (r + w / 2) * 0.7071f
        val hold = size.minDimension * 0.2f
        drawLine(Color.White, at + Offset(d, d), at + Offset(d + hold, d + hold), w * 1.7f)
        // شرارات رباعية تدور حول العدسة
        repeat(SPARKS) { i ->
            val a = (t + i / SPARKS.toFloat()) * 2 * PI
            val far = r * (1.45f + 0.25f * sin(a * 2 + i).toFloat())
            val p = at + Offset((cos(a) * far).toFloat(), (sin(a) * far * 0.9f).toFloat())
            val s = size.minDimension * (0.05f + 0.05f * glow) * if (i % 2 == 0) 1f else 0.65f
            drawStar(p, s, if (i % 3 == 0) Palette.MikaYellow else Color.White)
        }
    }
}

private fun DrawScope.drawStar(at: Offset, r: Float, color: Color) {
    val k = r * 0.22f
    drawPath(
        Path().apply {
            moveTo(at.x, at.y - r)
            lineTo(at.x + k, at.y - k)
            lineTo(at.x + r, at.y)
            lineTo(at.x + k, at.y + k)
            lineTo(at.x, at.y + r)
            lineTo(at.x - k, at.y + k)
            lineTo(at.x - r, at.y)
            lineTo(at.x - k, at.y - k)
            close()
        },
        color,
    )
}

/** سهم الدخول إلى صفحة (ينعكس في RTL من المورد). */
@Composable
fun Chevron(modifier: Modifier = Modifier) = Icon(painterResource(R.drawable.ic_chevron), null, modifier.size(20.dp), tint = Oz.colors.inkMuted)

private const val LIFT = 12
private const val MAX_LABEL_SCALE = 1.3f
private const val MAGIC = 62
private const val MAGIC_MS = 5200
private const val GLOW_PART = 0.3f
private const val SPARKS = 5
