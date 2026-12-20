package com.mmlab.supercontroller.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.mmlab.supercontroller.designsystem.R
import com.mmlab.supercontroller.designsystem.theme.Oz
import com.mmlab.supercontroller.designsystem.theme.Spacing

/**
 * الشريط العلوي: عنصر هيكلي بلون الحبر (هوية العائلة) ونص ورقي في الفاتح، وسطح داكن بحد سفلي في الداكن
 * (انظر [com.mmlab.supercontroller.designsystem.theme.OzColors.bar]). زر الرجوع ينعكس في RTL.
 */
@Composable
fun OzTopBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    backLabel: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val c = Oz.colors
    Row(
        modifier.fillMaxWidth().background(
            c.bar,
        ).then(if (c.isDark) Modifier.bottomBorder(c.border) else Modifier).statusBarsPadding().defaultMinSize(minHeight = TopBarHeight)
            .padding(horizontal = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) {
                Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = backLabel, tint = c.onBar)
            }
        } else {
            Spacer(Modifier.width(Spacing.md - Spacing.xs))
        }
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            color = c.onBar,
            modifier = Modifier.weight(1f).semantics { heading() },
            maxLines = 1,
        )
        actions()
    }
}

private val TopBarHeight = androidx.compose.ui.unit.Dp(56f)
private val BarBorder = androidx.compose.ui.unit.Dp(2f)

private fun Modifier.bottomBorder(color: androidx.compose.ui.graphics.Color) = drawBehind {
    val w = BarBorder.toPx()
    drawRect(color, topLeft = androidx.compose.ui.geometry.Offset(0f, size.height - w), size = androidx.compose.ui.geometry.Size(size.width, w))
}

/** عنوان قسم صغير داخل الشاشة. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = Oz.colors.inkMuted,
        modifier = modifier.padding(top = Spacing.md, bottom = Spacing.sm).semantics { heading() },
    )
}

/** صف بمفتاح تشغيل (Material 3 بألوان الرموز). الصف كله قابل للنقر ويُقرأ كمفتاح واحد. */
@Composable
fun SwitchRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, subtitle: String? = null) {
    val c = Oz.colors
    Row(
        modifier.fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .defaultMinSize(minHeight = Spacing.touch)
            .padding(vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = c.ink)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedTrackColor = c.accent,
                checkedThumbColor = c.onAccent,
                checkedBorderColor = c.border,
                uncheckedTrackColor = c.surfaceMuted,
                uncheckedThumbColor = c.inkMuted,
                uncheckedBorderColor = c.border,
            ),
        )
    }
}

/** شارة حالة: أيقونة + نص دائمًا (لا نعتمد على اللون وحده). */
@Composable
fun StatusLine(icon: Int, text: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), contentDescription = null, tint = color, modifier = Modifier.padding(end = Spacing.sm))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = color)
    }
}
