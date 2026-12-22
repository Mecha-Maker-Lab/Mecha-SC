package com.mmlab.supercontroller.designsystem.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mmlab.supercontroller.designsystem.theme.Borders
import com.mmlab.supercontroller.designsystem.theme.CardShape
import com.mmlab.supercontroller.designsystem.theme.Depth
import com.mmlab.supercontroller.designsystem.theme.FieldShape
import com.mmlab.supercontroller.designsystem.theme.KeyShape
import com.mmlab.supercontroller.designsystem.theme.LocalMechaFeedback
import com.mmlab.supercontroller.designsystem.theme.Motion
import com.mmlab.supercontroller.designsystem.theme.Oz
import com.mmlab.supercontroller.designsystem.theme.Spacing

/** حالة ضغط عنصر آلي: مقدار الانضغاط، وإطار التركيز (لوحة المفاتيح والتلفاز). */
class PressState internal constructor(val source: MutableInteractionSource, val amount: Float, val focused: Boolean)

@Composable
fun rememberPress(): PressState {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val focused by source.collectIsFocusedAsState()
    val amount by animateFloatAsState(if (pressed) 1f else 0f, Motion.short(), label = "press")
    return PressState(source, amount, focused)
}

/** نقر آلي: بلا تموّج، مع النقرة الميكانيكية (اهتزاز وصوت حسب الإعدادات). */
@Composable
fun Modifier.mechaClick(press: PressState, shape: Shape, enabled: Boolean = true, label: String? = null, onClick: () -> Unit): Modifier {
    val feedback = LocalMechaFeedback.current
    return this
        .then(if (press.focused) Modifier.border(Borders.focus, Oz.colors.focus, shape) else Modifier)
        .clip(shape)
        .clickable(press.source, indication = null, enabled = enabled, onClickLabel = label, role = Role.Button) {
            feedback.click()
            onClick()
        }
}

/**
 * بطاقة اللوح المدرّع: زوايا مقطوعة، برغيان، وحافة مضيئة. إن كانت قابلة للنقر تنضغط في سماكتها.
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
    val press = rememberPress()
    Column(
        modifier
            .padding(bottom = Depth.plate)
            .armorPlate(c, press = press.amount, rivets = true)
            .graphicsLayer { translationY = Depth.plate.toPx() * press.amount }
            .then(if (onClick != null) Modifier.mechaClick(press, CardShape, label = onClickLabel, onClick = onClick) else Modifier.clip(CardShape))
            .padding(contentPadding),
        content = content,
    )
}

/** عنصر قائمة: لوح رفيع بلا براغٍ. */
@Composable
fun PlainItem(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable RowScope.() -> Unit) {
    val c = Oz.colors
    val press = rememberPress()
    Row(
        modifier
            .padding(bottom = Borders.thick)
            .armorPlate(c, shape = FieldShape, depth = Borders.thick, press = press.amount)
            .graphicsLayer { translationY = Borders.thick.toPx() * press.amount }
            .then(if (onClick != null) Modifier.mechaClick(press, FieldShape, onClick = onClick) else Modifier.clip(FieldShape))
            .defaultMinSize(minHeight = Spacing.touch)
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/**
 * المفتاح الآلي: لوح عنابي (أو كحلي حين [filled] = false) بسماكة ينضغط فيها بعمق.
 * [icon] معرّف مورد أيقونة اختيارية.
 */
@Composable
fun PillButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, icon: Int? = null, filled: Boolean = true) {
    val c = Oz.colors
    val press = rememberPress()
    val container = when {
        !enabled -> c.surfaceMuted
        filled -> c.plate
        else -> c.surfaceMuted
    }
    val content = when {
        !enabled -> c.disabled
        filled -> c.onPlate
        else -> c.ink
    }
    Box(
        modifier
            .padding(bottom = Depth.key)
            .armorPlate(c, container, KeyShape, if (enabled) Depth.key else Borders.thin, press.amount)
            .graphicsLayer { translationY = Depth.key.toPx() * press.amount }
            .mechaClick(press, KeyShape, enabled, onClick = onClick)
            .defaultMinSize(minHeight = Spacing.touch, minWidth = Spacing.touch)
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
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
