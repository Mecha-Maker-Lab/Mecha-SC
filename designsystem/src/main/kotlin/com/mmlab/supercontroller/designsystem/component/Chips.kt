package com.mmlab.supercontroller.designsystem.component

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.mmlab.supercontroller.designsystem.theme.Borders
import com.mmlab.supercontroller.designsystem.theme.FieldShape
import com.mmlab.supercontroller.designsystem.theme.LocalMechaFeedback
import com.mmlab.supercontroller.designsystem.theme.Oz
import com.mmlab.supercontroller.designsystem.theme.Spacing

/** خيار صغير: لوح يضيء مؤشره حين يُختار. */
@Composable
fun MechaChip(selected: Boolean, onClick: () -> Unit, label: @Composable () -> Unit, modifier: Modifier = Modifier, showLed: Boolean = true) {
    val c = Oz.colors
    val press = rememberPress()
    Row(
        modifier
            .padding(bottom = Borders.thick)
            .armorPlate(c, if (selected) c.plate else c.surfaceMuted, FieldShape, Borders.thick, press.amount)
            .mechaClick(press, FieldShape, onClick = onClick)
            .semantics { this.selected = selected }
            .defaultMinSize(minHeight = Spacing.touch)
            .padding(horizontal = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showLed && selected) PowerLed(true, Modifier.padding(end = Spacing.sm))
        CompositionLocalProvider(LocalContentColor provides if (selected) c.onPlate else c.ink) {
            ProvideTextStyle(MaterialTheme.typography.labelLarge) { label() }
        }
    }
}

/** مفتاح مستقل (خارج صف): الذراع نفسه مع هدف لمس كامل. */
@Composable
fun MechaSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val feedback = LocalMechaFeedback.current
    Row(
        modifier
            .toggleable(value = checked, enabled = enabled, role = Role.Switch) {
                feedback.click()
                onCheckedChange(it)
            }
            .defaultMinSize(minWidth = Spacing.touch, minHeight = Spacing.touch)
            .alpha(if (enabled) 1f else DISABLED),
        verticalAlignment = Alignment.CenterVertically,
    ) { LeverSwitch(checked) }
}

private const val DISABLED = 0.45f
