package com.mmlab.supercontroller.designsystem.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.mmlab.supercontroller.designsystem.R
import com.mmlab.supercontroller.designsystem.theme.LocalMechaFeedback
import com.mmlab.supercontroller.designsystem.theme.Motion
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

/** عنوان قسم: شق عنابي مائل قبل النص كعلامات ألواح الدرع. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    val c = Oz.colors
    Row(modifier.padding(top = Spacing.md, bottom = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(width = 20.dp, height = 14.dp)) {
            val slant = size.height * 0.4f
            val w = size.width * 0.3f
            repeat(2) { i ->
                val x = i * (w + 3.dp.toPx())
                val p = Path().apply {
                    moveTo(x + slant, 0f)
                    lineTo(x + slant + w, 0f)
                    lineTo(x + w, size.height)
                    lineTo(x, size.height)
                    close()
                }
                drawPath(p, if (c.isDark) MAROON_BRIGHT else c.plate)
            }
        }
        Text(
            text,
            style = MaterialTheme.typography.titleMedium,
            color = c.ink,
            modifier = Modifier.padding(start = Spacing.sm).semantics { heading() },
        )
    }
}

private val MAROON_BRIGHT = Color(0xFFB04762)

/** صف بمفتاح تشغيل: الصف كله قابل للنقر ويُقرأ كمفتاح واحد. */
@Composable
fun SwitchRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, subtitle: String? = null) {
    val c = Oz.colors
    val feedback = LocalMechaFeedback.current
    Row(
        modifier.fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = {
                feedback.click()
                onCheckedChange(it)
            })
            .defaultMinSize(minHeight = Spacing.touch)
            .padding(vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = c.ink)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
        }
        LeverSwitch(checked)
    }
}

/** ذراع معدني داخل فتحة: ينزلق نحو جهة النهاية ويضيء خطًا أصفر حين يعمل. للعرض فقط؛ النقر على الصف. */
@Composable
fun LeverSwitch(checked: Boolean, modifier: Modifier = Modifier) {
    val c = Oz.colors
    val t by animateFloatAsState(if (checked) 1f else 0f, Motion.short(), label = "lever")
    Canvas(modifier.size(width = 58.dp, height = 32.dp)) {
        val cut = size.height * 0.24f
        fun cutBox(o: Offset, s: Size, k: Float) = Path().apply {
            moveTo(o.x + k, o.y)
            lineTo(o.x + s.width - k, o.y)
            lineTo(o.x + s.width, o.y + k)
            lineTo(o.x + s.width, o.y + s.height - k)
            lineTo(o.x + s.width - k, o.y + s.height)
            lineTo(o.x + k, o.y + s.height)
            lineTo(o.x, o.y + s.height - k)
            lineTo(o.x, o.y + k)
            close()
        }
        val track = cutBox(Offset.Zero, size, cut)
        drawPath(track, c.slot)
        drawPath(track, lerp(c.border, c.power, t), style = Stroke(1.5.dp.toPx()))
        // خط الضوء في الفتحة خلف الذراع
        val pad = 7.dp.toPx()
        val y = size.height / 2
        if (t > 0f) {
            drawLine(c.power.copy(alpha = 0.3f * t), Offset(pad, y), Offset(size.width - pad, y), 10.dp.toPx(), StrokeCap.Round)
            drawLine(c.power.copy(alpha = t), Offset(pad, y), Offset(size.width - pad, y), 3.dp.toPx(), StrokeCap.Round)
        }
        val m = 3.dp.toPx()
        val knob = Size(24.dp.toPx(), size.height - m * 2)
        val travel = size.width - knob.width - m * 2
        val x = m + travel * if (layoutDirection == LayoutDirection.Rtl) 1f - t else t
        val body = cutBox(Offset(x, m), knob, cut * 0.8f)
        drawPath(body, Brush.verticalGradient(listOf(Color(0xFFE3E8F0), Color(0xFF9AA6BA), Color(0xFF66738B)), m, m + knob.height))
        drawPath(body, c.edgeDark, style = Stroke(1.5.dp.toPx()))
        listOf(-1, 0, 1).forEach { i ->
            val gx = x + knob.width / 2 + i * 4.5.dp.toPx()
            drawLine(Color(0xFF3C475B), Offset(gx, m + knob.height * 0.28f), Offset(gx, m + knob.height * 0.72f), 1.5.dp.toPx())
        }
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
