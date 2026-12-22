package com.mmlab.mechasm.designsystem.component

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
import com.mmlab.mechasm.designsystem.R
import com.mmlab.mechasm.designsystem.theme.CardShape
import com.mmlab.mechasm.designsystem.theme.FieldShape
import com.mmlab.mechasm.designsystem.theme.Oz
import com.mmlab.mechasm.designsystem.theme.OzColors
import com.mmlab.mechasm.designsystem.theme.Palette
import com.mmlab.mechasm.designsystem.theme.Spacing
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** تبويب في لوحة القيادة. */
data class DeckTab(val label: String, val icon: Int, val selected: Boolean, val onClick: () -> Unit)

/** شريط التبويبات السفلي: لوح درع واحد. */
@Composable
fun BottomDeck(tabs: List<DeckTab>, modifier: Modifier = Modifier) {
    val c = Oz.colors
    Row(
        modifier.fillMaxWidth().drawBehind { drawDeck(c) }.navigationBarsPadding().padding(horizontal = Spacing.xs, vertical = Spacing.xs).selectableGroup(),
        verticalAlignment = Alignment.Bottom,
    ) {
        tabs.forEach { t -> DeckKey(t, Modifier.weight(1f)) }
    }
}

/** الشاشات العريضة: اللوحة نفسها عمودية على الجانب. */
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
        tabs.forEach { t -> DeckKey(t, Modifier.fillMaxWidth()) }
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

/** الاسم في سطر واحد: نحدّ تكبير الخط هنا فقط كي تبقى الكلمة كاملة. */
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

/** سهم الدخول إلى صفحة (ينعكس في RTL من المورد). */
@Composable
fun Chevron(modifier: Modifier = Modifier) = Icon(painterResource(R.drawable.ic_chevron), null, modifier.size(20.dp), tint = Oz.colors.inkMuted)

private const val MAX_LABEL_SCALE = 1.3f
