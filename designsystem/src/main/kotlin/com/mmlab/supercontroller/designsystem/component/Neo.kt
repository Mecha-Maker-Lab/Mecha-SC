package com.mmlab.supercontroller.designsystem.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.mmlab.supercontroller.designsystem.theme.Borders
import com.mmlab.supercontroller.designsystem.theme.HardShadow
import com.mmlab.supercontroller.designsystem.theme.Motion
import com.mmlab.supercontroller.designsystem.theme.Oz
import com.mmlab.supercontroller.designsystem.theme.PillShape
import com.mmlab.supercontroller.designsystem.theme.Radii
import com.mmlab.supercontroller.designsystem.theme.Rivet
import com.mmlab.supercontroller.designsystem.theme.Spacing
import kotlin.math.roundToInt

/**
 * الظل الصلب المزاح (النيو-بروتالية المنضبطة): نسخة من الشكل بلون الحد، بلا تمويه،
 * مزاحة 4dp للأسفل و4dp نحو جهة النهاية (تنعكس في RTL).
 * عند الضغط [pressed]=1 يتحرك العنصر فوق ظله فيختفي الظل، والظل نفسه يبقى في مكانه.
 */
fun Modifier.hardShadow(shape: Shape, color: Color, pressed: Float = 0f, offset: Dp = HardShadow.offset): Modifier = this
    .layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        val o = offset.toPx() * pressed
        val dx = if (layoutDirection == LayoutDirection.Rtl) -o else o
        layout(placeable.width, placeable.height) { placeable.place(dx.roundToInt(), o.roundToInt()) }
    }
    .drawBehind {
        val o = offset.toPx() * (1f - pressed)
        val dx = if (layoutDirection == LayoutDirection.Rtl) -o else o
        translate(dx, o) { drawOutline(shape.createOutline(size, layoutDirection, this), color) }
    }

/** يرسم برغيين صغيرين في الزاويتين العلويتين فقط (علامة بطاقات العائلة). */
fun Modifier.topRivets(color: Color): Modifier = drawWithContent {
    drawContent()
    val r = Rivet.diameter.toPx() / 2
    val inset = Rivet.inset.toPx()
    drawCircle(color, r, Offset(inset, inset))
    drawCircle(color, r, Offset(size.width - inset, inset))
}

/**
 * البطاقة المبرشمة: حد حبري 2dp، زوايا 8dp، ظل صلب مزاح، وبرغيان في الأعلى.
 * إن كانت قابلة للنقر تنضغط فوق ظلها.
 */
@Composable
fun RivetedCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    contentPadding: PaddingValues = PaddingValues(Spacing.md),
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Oz.colors
    val shape = RoundedCornerShape(Radii.card)
    val interaction = remember { MutableInteractionSource() }
    val isPressed by interaction.collectIsPressedAsState()
    val press by animateFloatAsState(if (isPressed) 1f else 0f, Motion.short(), label = "cardPress")
    val clickable = if (onClick != null) {
        Modifier.clickable(interaction, indication = null, onClickLabel = onClickLabel, role = Role.Button, onClick = onClick)
    } else {
        Modifier
    }
    Column(
        modifier
            .padding(end = HardShadow.offset, bottom = HardShadow.offset)
            .hardShadow(shape, c.border, press)
            .clip(shape)
            .background(c.surface)
            .border(Borders.thick, c.border, shape)
            .topRivets(c.ink)
            .then(clickable)
            .padding(contentPadding),
        content = content,
    )
}

/** عنصر قائمة صغير: حد 1dp، بلا ظل وبلا براغي. */
@Composable
fun PlainItem(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable RowScope.() -> Unit) {
    val c = Oz.colors
    val shape = RoundedCornerShape(Radii.field)
    val click = if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier
    Row(
        modifier
            .clip(shape)
            .background(c.surface)
            .border(Borders.thin, c.border, shape)
            .then(click)
            .defaultMinSize(minHeight = Spacing.touch)
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/**
 * الزر الأساسي: كبسولة باللون المميّز، حد حبري 2dp، وظل صلب ينضغط عليه العنصر.
 * [icon] معرّف مورد أيقونة اختيارية.
 */
@Composable
fun PillButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, icon: Int? = null, filled: Boolean = true) {
    val c = Oz.colors
    val interaction = remember { MutableInteractionSource() }
    val isPressed by interaction.collectIsPressedAsState()
    val press by animateFloatAsState(if (isPressed && enabled) 1f else 0f, Motion.short(), label = "pillPress")
    val container = when {
        !enabled -> c.surfaceMuted
        filled -> c.accent
        else -> c.surface
    }
    val content = when {
        !enabled -> c.disabled
        filled -> c.onAccent
        else -> c.ink
    }
    Box(
        modifier
            .padding(end = HardShadow.offset, bottom = HardShadow.offset)
            .then(if (enabled) Modifier.hardShadow(PillShape, c.border, press) else Modifier)
            .clip(PillShape)
            .background(container)
            .border(Borders.thick, if (enabled) c.border else c.disabled, PillShape)
            .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .defaultMinSize(minHeight = Spacing.touch, minWidth = Spacing.touch)
            .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides content) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(Spacing.sm))
                }
                Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, color = content)
            }
        }
    }
}
