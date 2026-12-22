@file:Suppress("MagicNumber")

package com.mmlab.supercontroller.feature.devices.pad

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.mmlab.supercontroller.core.devices.hid.MouseButton
import com.mmlab.supercontroller.core.devices.pad.PadButton
import com.mmlab.supercontroller.core.devices.pad.PadPart
import com.mmlab.supercontroller.core.devices.pad.PadProfile
import com.mmlab.supercontroller.core.devices.pad.PadStyle
import com.mmlab.supercontroller.core.devices.pad.PadTarget
import com.mmlab.supercontroller.designsystem.R as DsR
import com.mmlab.supercontroller.designsystem.component.PillButton
import com.mmlab.supercontroller.designsystem.component.PlainItem
import com.mmlab.supercontroller.designsystem.component.PowerLed
import com.mmlab.supercontroller.designsystem.component.RivetedCard
import com.mmlab.supercontroller.designsystem.theme.Borders
import com.mmlab.supercontroller.designsystem.theme.Oz
import com.mmlab.supercontroller.designsystem.theme.Spacing
import com.mmlab.supercontroller.feature.devices.R

/** اليد على الشاشة كلها، بالطول أو بالعرض. زر التعديل يحوّل الصورة نفسها إلى محرر. */
@Composable
fun PadPlay(state: PadUiState, actions: PadActions, editing: Boolean = false) {
    val profile = state.data.profile
    var edit by remember { mutableStateOf(editing) }
    var chosen by remember { mutableStateOf<PadButton?>(null) }
    var selected by remember { mutableStateOf<PadPart?>(if (editing) PadPart.FACE else null) }
    val touches = remember { mutableStateMapOf<PadPart, PartTouch>() }
    val tilt = if (profile.tilt && !edit) rememberTilt() else null
    val now = if (edit) merge(emptyMap(), null) else merge(touches, tilt)
    SideEffect { actions.touch(now) }
    FullScreen()
    BackHandler { if (edit) edit = false else actions.play(false) }
    // مواقع اليد فعلية على الشاشة، فلا تنعكس في الواجهة العربية
    val outside = LocalLayoutDirection.current
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth > maxHeight
            val unit = if (wide) maxHeight else maxWidth
            val ink = PadInk(Oz.colors, profile.style, rememberTextMeasurer(), MaterialTheme.typography.titleMedium)
            profile.spots(wide).forEach { (part, spot) ->
                val box = baseSize(part, unit) * spot.scale
                val place = Modifier.offset(maxWidth * spot.x - box.width / 2, maxHeight * spot.y - box.height / 2).size(box)
                if (edit) {
                    EditablePart(part, ink, place, part == selected, maxWidth to maxHeight, { dx, dy ->
                        actions.update(profile.withSpot(wide, part, spot.moved(dx, dy)))
                    }) { selected = part }
                } else {
                    PlayPart(part, ink, place, profile.vibrate) { touches[part] = it }
                }
            }
            if (edit) {
                CompositionLocalProvider(LocalLayoutDirection provides outside) {
                    EditPanel(profile, wide, selected, actions.update, { chosen = it }) { edit = false }
                }
            } else {
                TopKeys(state.connected, onEdit = { edit = true }, onExit = { actions.play(false) })
            }
        }
    }
    chosen?.let { b ->
        TargetDialog(b, profile, onPick = { t ->
            actions.update(profile.copy(map = if (t == null) profile.map - b else profile.map + (b to t.code)))
            chosen = null
        }) { chosen = null }
    }
}

private fun baseSize(part: PadPart, unit: Dp): DpSize = when (part) {
    PadPart.STICK_L, PadPart.STICK_R, PadPart.DPAD -> DpSize(unit * 0.38f, unit * 0.38f)
    PadPart.FACE -> DpSize(unit * 0.44f, unit * 0.44f)
    PadPart.L1, PadPart.L2, PadPart.R1, PadPart.R2 -> DpSize(unit * 0.27f, unit * 0.14f)
    else -> DpSize(unit * 0.13f, unit * 0.13f)
}

@Composable
private fun PlayPart(part: PadPart, ink: PadInk, modifier: Modifier, vibrate: Boolean, onTouch: (PartTouch) -> Unit) {
    var now by remember { mutableStateOf(PartTouch()) }
    val haptic = LocalHapticFeedback.current
    val send by rememberUpdatedState(onTouch)
    val buzz by rememberUpdatedState(vibrate)
    val name = partName(part, ink.style)
    Canvas(
        modifier.semantics { contentDescription = name }.pointerInput(part) {
            awaitPointerEventScope {
                while (true) {
                    val e = awaitPointerEvent()
                    val t = touchOf(part, e.changes.filter { it.pressed }.map { Offset(it.position.x / size.width, it.position.y / size.height) })
                    e.changes.forEach { it.consume() }
                    if (t == now) continue
                    if (buzz && (t.pressed - now.pressed).isNotEmpty()) haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                    now = t
                    send(t)
                }
            }
        },
    ) { drawPart(part, now, ink) }
}

@Composable
private fun EditablePart(
    part: PadPart,
    ink: PadInk,
    modifier: Modifier,
    selected: Boolean,
    screen: Pair<Dp, Dp>,
    onMove: (Float, Float) -> Unit,
    onSelect: () -> Unit,
) {
    val move by rememberUpdatedState(onMove)
    val name = partName(part, ink.style)
    Canvas(
        modifier
            .then(if (selected) Modifier.border(Borders.focus, Oz.colors.holo, MaterialTheme.shapes.small) else Modifier)
            .semantics { contentDescription = name }
            .pointerInput(part) { detectTapGestures { onSelect() } }
            .pointerInput(part, screen) {
                detectDragGestures(onDragStart = { onSelect() }) { change, d ->
                    change.consume()
                    move(d.x / screen.first.toPx(), d.y / screen.second.toPx())
                }
            },
    ) { drawPart(part, PartTouch(), ink) }
}

@Composable
private fun BoxScope.TopKeys(connected: Boolean, onEdit: () -> Unit, onExit: () -> Unit) {
    Row(Modifier.align(Alignment.TopCenter).padding(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onExit) { Icon(painterResource(DsR.drawable.ic_close), stringResource(R.string.pad_exit), tint = Oz.colors.inkMuted) }
        PowerLed(connected)
        IconButton(onEdit) { Icon(painterResource(DsR.drawable.ic_tune), stringResource(R.string.pad_edit), tint = Oz.colors.inkMuted) }
    }
}

/** لوحة التعديل في وسط الشاشة: الحجم، وما يرسله كل زر في الجزء المختار. */
@Composable
private fun BoxScope.EditPanel(p: PadProfile, wide: Boolean, part: PadPart?, update: (PadProfile) -> Unit, onButton: (PadButton) -> Unit, onDone: () -> Unit) {
    // اللوحة في الجهة المقابلة للجزء المختار حتى لا تغطيه
    val at = part?.let { p.spots(wide).getValue(it) }
    val place = when {
        at == null -> Modifier.align(Alignment.Center).widthIn(max = 300.dp)
        wide -> Modifier.align(if (at.x < 0.5f) AbsoluteAlignment.CenterRight else AbsoluteAlignment.CenterLeft).widthIn(max = 300.dp)
        else -> Modifier.align(if (at.y < 0.5f) Alignment.BottomCenter else Alignment.TopCenter).fillMaxWidth()
    }
    RivetedCard(place.padding(Spacing.sm)) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            if (part == null) {
                Text(stringResource(R.string.pad_edit_hint), color = Oz.colors.ink, style = MaterialTheme.typography.bodyMedium)
            } else {
                val spot = p.spots(wide).getValue(part)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(partName(part, p.style), Modifier.weight(1f), color = Oz.colors.ink, style = MaterialTheme.typography.titleSmall)
                    PillButton(
                        "−",
                        { update(p.withSpot(wide, part, spot.resized(-RESIZE))) },
                        Modifier.semanticsLabel(stringResource(R.string.pad_smaller)),
                        filled = false,
                    )
                    PillButton(
                        "+",
                        { update(p.withSpot(wide, part, spot.resized(RESIZE))) },
                        Modifier.padding(start = Spacing.xs).semanticsLabel(stringResource(R.string.pad_bigger)),
                        filled = false,
                    )
                }
                part.buttons.forEach { b ->
                    PlainItem(Modifier.fillMaxWidth(), onClick = { onButton(b) }) {
                        val arrow = if (LocalLayoutDirection.current == LayoutDirection.Rtl) "←" else "→"
                        val line = "${buttonName(b, p.style)}  $arrow  ${targetName(p.target(b), p.style)}"
                        Text(line, color = Oz.colors.ink, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                PillButton(stringResource(R.string.pad_done), onDone)
                PillButton(stringResource(R.string.pad_reset), {
                    update(p.copy(map = emptyMap(), portrait = if (wide) p.portrait else emptyMap(), landscape = if (wide) emptyMap() else p.landscape))
                }, filled = false)
            }
        }
    }
}

private fun Modifier.semanticsLabel(text: String) = semantics { contentDescription = text }

@Composable
private fun TargetDialog(b: PadButton, p: PadProfile, onPick: (PadTarget?) -> Unit, onDismiss: () -> Unit) {
    val pads = PadButton.entries.map { PadTarget.Pad(it) }
    val mice = MouseButton.entries.map { PadTarget.Mouse(it) }
    val all: List<PadTarget> = if (p.keyboard) mice + PadTarget.keys + pads else pads + mice + PadTarget.keys
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.pad_sends, buttonName(b, p.style))) },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                items(all, key = { it.code }) { t ->
                    PlainItem(Modifier.fillMaxWidth(), onClick = { onPick(t) }) {
                        if (p.target(b) == t) PowerLed(true, Modifier.padding(end = Spacing.sm))
                        Text(targetName(t, p.style), color = Oz.colors.ink)
                    }
                }
            }
        },
        confirmButton = { TextButton({ onPick(null) }) { Text(stringResource(R.string.pad_reset)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.dv_cancel)) } },
    )
}

@Composable
private fun partName(part: PadPart, style: PadStyle): String = when (part) {
    PadPart.STICK_L -> stringResource(R.string.pad_stick_left)
    PadPart.STICK_R -> stringResource(R.string.pad_stick_right)
    PadPart.DPAD -> stringResource(R.string.pad_arrows)
    PadPart.FACE -> stringResource(R.string.pad_face)
    else -> buttonName(part.buttons.first(), style)
}

@Composable
private fun buttonName(b: PadButton, style: PadStyle): String {
    val sony = style == PadStyle.PLAYSTATION
    return when (b) {
        PadButton.NORTH -> stringResource(R.string.pad_north, if (sony) stringResource(R.string.pad_triangle) else "Y")
        PadButton.SOUTH -> stringResource(R.string.pad_south, if (sony) stringResource(R.string.pad_cross) else "A")
        PadButton.WEST -> stringResource(R.string.pad_west, if (sony) stringResource(R.string.pad_square) else "X")
        PadButton.EAST -> stringResource(R.string.pad_east, if (sony) stringResource(R.string.pad_circle) else "B")
        PadButton.UP -> "↑"
        PadButton.DOWN -> "↓"
        PadButton.LEFT -> "←"
        PadButton.RIGHT -> "→"
        PadButton.SELECT -> "Select"
        PadButton.START -> "Start"
        PadButton.HOME -> "Home"
        else -> padLabel(PadPart.valueOf(b.name), style)
    }
}

@Composable
private fun targetName(t: PadTarget, style: PadStyle): String = when (t) {
    is PadTarget.Pad -> buttonName(t.button, style)

    is PadTarget.Key -> stringResource(R.string.pad_key, t.name.replace('_', ' '))

    is PadTarget.Mouse -> stringResource(
        when (t.button) {
            MouseButton.LEFT -> R.string.pad_mouse_left
            MouseButton.RIGHT -> R.string.pad_mouse_right
            MouseButton.MIDDLE -> R.string.pad_mouse_middle
        },
    )
}

/** يخفي أشرطة النظام ويبقي الشاشة مضاءة ما دامت اليد ظاهرة. */
@Composable
private fun FullScreen() {
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window) {
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars.hide(WindowInsetsCompat.Type.systemBars())
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            bars.show(WindowInsetsCompat.Type.systemBars())
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
}

/** ميل الهاتف كمقود، من مستشعر الجاذبية. */
@Composable
private fun rememberTilt(): Float {
    val context = LocalContext.current
    var value by remember { mutableFloatStateOf(0f) }
    DisposableEffect(context) {
        val sensors = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val gravity = sensors.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                value = steer(e.values[0], e.values[1], context.display.rotation)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (gravity != null) sensors.registerListener(listener, gravity, SensorManager.SENSOR_DELAY_GAME)
        onDispose { sensors.unregisterListener(listener) }
    }
    return value
}

private const val RESIZE = 0.1f
