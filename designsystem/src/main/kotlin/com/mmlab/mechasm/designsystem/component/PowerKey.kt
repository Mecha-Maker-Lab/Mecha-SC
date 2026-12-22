package com.mmlab.mechasm.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.mmlab.mechasm.designsystem.R
import com.mmlab.mechasm.designsystem.theme.CardShape
import com.mmlab.mechasm.designsystem.theme.Depth
import com.mmlab.mechasm.designsystem.theme.Oz

/** المفتاح الرئيسي الكبير: يشغّل التحكم كله أو يوقفه. [state] نص الحالة لقارئ الشاشة. */
@Composable
fun PowerKey(on: Boolean, label: String, state: String, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val c = Oz.colors
    val press = rememberPress()
    Box(
        modifier
            .padding(bottom = Depth.key)
            .size(128.dp)
            .armorPlate(c, c.plate, CardShape, Depth.key, press.amount)
            .graphicsLayer { translationY = Depth.key.toPx() * press.amount }
            .mechaClick(press, CardShape) { onChange(!on) }
            .semantics {
                role = Role.Switch
                contentDescription = label
                stateDescription = state
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(96.dp)) {
            drawCircle(c.slot)
            if (on) drawCircle(Brush.radialGradient(listOf(c.power.copy(alpha = GLOW), Color.Transparent)), size.minDimension * GLOW_SIZE)
            drawCircle(if (on) c.power else c.border, size.minDimension / 2, style = Stroke(4.dp.toPx()))
        }
        Icon(painterResource(R.drawable.ic_power), null, Modifier.size(52.dp), tint = if (on) c.power else c.disabled)
    }
}

private const val GLOW = 0.55f
private const val GLOW_SIZE = 0.62f
