package com.mmlab.supercontroller.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.mmlab.supercontroller.designsystem.theme.Oz
import com.mmlab.supercontroller.designsystem.theme.Palette

/** شريط قيمة ميكانيكي: مجرى غائر يمتلئ بضوء الطاقة، ومقبض معدني بثلاثة أسنان. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MechaSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    range: ClosedFloatingPointRange<Float> = 0f..1f,
    onDone: (() -> Unit)? = null,
) {
    val c = Oz.colors
    val state = remember(range) { SliderState(value.coerceIn(range), 0, range) }
    state.value = value.coerceIn(range)
    Slider(
        state = state,
        onValueChange = onValueChange,
        modifier = modifier,
        onValueChangeFinished = onDone,
        thumb = {
            Canvas(Modifier.size(width = 26.dp, height = 30.dp)) {
                val r = CornerRadius(5.dp.toPx())
                drawRoundRect(Palette.EdgeSteel, cornerRadius = r)
                drawRoundRect(Palette.Steel, Offset(1.5f.dp.toPx(), 1.5f.dp.toPx()), Size(size.width - 3.dp.toPx(), size.height - 5.dp.toPx()), r)
                for (i in -1..1) {
                    val x = center.x + i * 5.dp.toPx()
                    drawLine(Palette.EdgeSteel, Offset(x, size.height * 0.28f), Offset(x, size.height * 0.66f), 1.5f.dp.toPx())
                }
            }
        },
        track = { s ->
            val part = s.coercedValueAsFraction
            Canvas(Modifier.fillMaxWidth().height(10.dp)) {
                val r = CornerRadius(3.dp.toPx())
                drawRoundRect(Palette.Slot, cornerRadius = r)
                val inset = 3.dp.toPx()
                val w = (size.width - inset * 2) * part
                val x = if (layoutDirection == LayoutDirection.Rtl) size.width - inset - w else inset
                drawRoundRect(c.power, Offset(x, inset), Size(w, size.height - inset * 2), CornerRadius(1.dp.toPx()))
            }
        },
    )
}

/** زر اختيار واحد من عدة؛ الضوء الأصفر للمختار. */
@Composable
fun MechaRadio(selected: Boolean) = RadioButton(
    selected = selected,
    onClick = null,
    colors = RadioButtonDefaults.colors(selectedColor = if (Oz.colors.isDark) Oz.colors.power else Oz.colors.accent, unselectedColor = Oz.colors.inkMuted),
)
