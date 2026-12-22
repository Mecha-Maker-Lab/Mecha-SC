@file:Suppress("MagicNumber")

package com.mmlab.supercontroller.feature.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mmlab.supercontroller.core.domain.repo.QuickMode
import com.mmlab.supercontroller.designsystem.R as DsR
import com.mmlab.supercontroller.designsystem.component.MechaChip
import com.mmlab.supercontroller.designsystem.component.PillButton
import com.mmlab.supercontroller.designsystem.component.PowerLed
import com.mmlab.supercontroller.designsystem.component.RivetedCard
import com.mmlab.supercontroller.designsystem.component.SectionTitle
import com.mmlab.supercontroller.designsystem.component.armorPlate
import com.mmlab.supercontroller.designsystem.component.mechaClick
import com.mmlab.supercontroller.designsystem.component.rememberPress
import com.mmlab.supercontroller.designsystem.theme.CardShape
import com.mmlab.supercontroller.designsystem.theme.Depth
import com.mmlab.supercontroller.designsystem.theme.LocalMechaFeedback
import com.mmlab.supercontroller.designsystem.theme.Oz
import com.mmlab.supercontroller.designsystem.theme.OzColors
import com.mmlab.supercontroller.designsystem.theme.Spacing
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** شبكة المتحكمات: لمسة تفتح إعداد البطاقة، و«رتّب» يُظهر أزرار النقل والتثبيت. */
@Composable
internal fun ControllerGrid(state: HomeUiState, onEvent: (HomeEvent) -> Unit, nav: HomeNav) {
    var arranging by rememberSaveable { mutableStateOf(false) }
    val cards = remember(state.cardOrder, state.pinned) { HomeCards.arrange(state.cardOrder, state.pinned) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        SectionTitle(stringResource(R.string.home_methods), Modifier.weight(1f))
        MechaChip(arranging, {
            arranging = !arranging
        }, { Text(stringResource(if (arranging) R.string.home_arrange_done else R.string.home_arrange)) }, showLed = false)
    }
    BoxWithConstraints {
        val columns = if (maxWidth >= 560.dp) 3 else 2
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            cards.chunked(columns).forEach { row ->
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    row.forEach { card ->
                        val open = {
                            when {
                                card.method != null -> nav.onMethod(card.method)
                                card.key == HomeCards.GAMEPAD -> nav.onGamepad()
                                else -> nav.onUnderZero()
                            }
                        }
                        ControllerCard(card, state, if (arranging) null else open, onEvent, Modifier.weight(1f).fillMaxHeight())
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun ControllerCard(card: CardSpec, state: HomeUiState, onOpen: (() -> Unit)?, onEvent: (HomeEvent) -> Unit, modifier: Modifier) {
    val c = Oz.colors
    val soon = card.key == HomeCards.UNDER_ZERO
    val on = card.method in state.methods
    val pinned = card.key in state.pinned
    // المطفأة تبقى في مكانها بلون أهدأ، والنص يبقى مقروءًا
    val ink = if (on || card.key == HomeCards.GAMEPAD) c.ink else c.inkMuted
    RivetedCard(modifier, onClick = onOpen) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(card.icon), null, Modifier.size(36.dp), tint = ink)
            Spacer(Modifier.weight(1f))
            if (pinned) Icon(painterResource(DsR.drawable.ic_pin), stringResource(R.string.card_pinned), Modifier.size(18.dp), tint = c.inkMuted)
            if (card.method != null) PowerLed(on, Modifier.padding(start = Spacing.xs))
        }
        Text(
            stringResource(card.title),
            style = MaterialTheme.typography.titleSmall,
            color = ink,
            modifier = Modifier.padding(top = Spacing.sm).weight(1f, fill = false),
        )
        Text(
            stringResource(
                when {
                    soon -> R.string.card_soon
                    card.method == null -> R.string.card_open
                    on -> R.string.card_on
                    else -> R.string.card_off
                },
            ),
            style = MaterialTheme.typography.bodySmall,
            color = c.inkMuted,
        )
        if (onOpen == null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                IconButton({
                    onEvent(HomeEvent.MoveCard(card.key, -1))
                }) { Icon(painterResource(DsR.drawable.ic_arrow_back), stringResource(R.string.card_earlier), tint = c.ink) }
                IconButton({ onEvent(HomeEvent.PinCard(card.key, !pinned)) }) {
                    Icon(
                        painterResource(DsR.drawable.ic_pin),
                        stringResource(if (pinned) R.string.card_unpin else R.string.card_pin),
                        tint = if (pinned) c.accent else c.ink,
                    )
                }
                IconButton({
                    onEvent(HomeEvent.MoveCard(card.key, 1))
                }) { Icon(painterResource(DsR.drawable.ic_chevron), stringResource(R.string.card_later), tint = c.ink) }
            }
        }
    }
}

/** المفتاح الرئيسي الكبير: يشغّل كل التحكم أو يوقفه. */
@Composable
internal fun PowerKey(on: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val c = Oz.colors
    val press = rememberPress()
    val label = stringResource(R.string.home_power)
    val value = stringResource(if (on) R.string.card_on else R.string.card_off)
    Box(
        modifier
            .size(88.dp)
            .armorPlate(c, c.plate, CardShape, Depth.key, press.amount)
            .graphicsLayer { translationY = Depth.key.toPx() * press.amount }
            .mechaClick(press, CardShape) { onChange(!on) }
            .semantics {
                role = Role.Switch
                contentDescription = label
                stateDescription = value
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(64.dp)) {
            drawCircle(c.slot)
            if (on) drawCircle(Brush.radialGradient(listOf(c.power.copy(alpha = 0.55f), Color.Transparent)), size.minDimension * 0.62f)
            drawCircle(if (on) c.power else c.border, size.minDimension / 2, style = Stroke(3.dp.toPx()))
        }
        Icon(painterResource(DsR.drawable.ic_power), null, Modifier.size(36.dp), tint = if (on) c.power else c.disabled)
    }
}

/** قرص الأوضاع السريعة: يُدار بالإصبع أو بلمس الاسم. الموضع الأول «بدون». */
@Composable
internal fun ModeDial(mode: QuickMode?, onPick: (QuickMode?) -> Unit, modifier: Modifier = Modifier) {
    val c = Oz.colors
    val feedback = LocalMechaFeedback.current
    val options: List<QuickMode?> = listOf(null) + QuickMode.entries
    val index = options.indexOf(mode)
    val pick by rememberUpdatedState(onPick)
    var drag by remember(mode) { mutableFloatStateOf(0f) }
    fun angleOf(i: Int) = DIAL_START + DIAL_SWEEP * i / (options.size - 1)
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
        Canvas(
            // القرص للّمس؛ قارئ الشاشة ولوحة المفاتيح يستخدمان الأزرار بجانبه
            Modifier.size(132.dp).aspectRatio(1f).clearAndSetSemantics { }
                .pointerInput(index) {
                    detectDragGestures(onDragEnd = {
                        val i = (index + drag / STEP).roundToInt().coerceIn(options.indices)
                        if (i != index) pick(options[i]) else drag = 0f
                    }) { change, _ ->
                        fun at(p: Offset) = atan2(p.y - size.height / 2f, p.x - size.width / 2f) * 180f / PI.toFloat()
                        val d = (at(change.position) - at(change.previousPosition) + 540f) % 360f - 180f
                        val before = (index + drag / STEP).roundToInt()
                        drag = (drag + d).coerceIn(-index * STEP, (options.lastIndex - index) * STEP)
                        if ((index + drag / STEP).roundToInt() != before) feedback.click()
                    }
                }
                .pointerInput(index) {
                    detectTapGestures {
                        feedback.click()
                        pick(options[(index + 1) % options.size])
                    }
                },
        ) { drawDial(c, options.indices.map(::angleOf), index, angleOf(index) + drag) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            options.forEach { m ->
                MechaChip(m == mode, { pick(m) }, { Text(stringResource(m?.let(Labels::mode) ?: R.string.q_none)) }, Modifier.fillMaxWidth())
            }
        }
    }
}

private fun DrawScope.drawDial(c: OzColors, ticks: List<Float>, selected: Int, angle: Float) {
    val r = min(size.width, size.height) / 2
    fun polar(a: Float, d: Float) = center + Offset(cos(a * PI / 180).toFloat() * d, sin(a * PI / 180).toFloat() * d)
    drawCircle(c.slot, r * 0.98f)
    ticks.forEachIndexed { i, a -> drawLine(if (i == selected) c.power else c.inkMuted, polar(a, r * 0.8f), polar(a, r * 0.94f), 3.dp.toPx()) }
    drawCircle(c.edgeDark, r * 0.74f)
    drawCircle(Brush.verticalGradient(listOf(Color(0xFF8A97AE), Color(0xFF4A566D), Color(0xFF2B364B)), center.y - r * 0.7f, center.y + r * 0.7f), r * 0.7f)
    rotate(angle) {
        // أسنان القبضة تدور معها، والمؤشر المضيء نحو الوضع
        repeat(GRIPS) { i -> rotate(i * 360f / GRIPS) { drawLine(c.edgeDark, center + Offset(r * 0.6f, 0f), center + Offset(r * 0.7f, 0f), 2.dp.toPx()) } }
        drawLine(c.power, center + Offset(r * 0.3f, 0f), center + Offset(r * 0.62f, 0f), 5.dp.toPx())
    }
    drawCircle(c.plate, r * 0.2f)
    drawCircle(c.edgeDark, r * 0.2f, style = Stroke(1.5.dp.toPx()))
}

private const val DIAL_START = -216f
private const val DIAL_SWEEP = 252f
private const val STEP = 63f
private const val GRIPS = 24
