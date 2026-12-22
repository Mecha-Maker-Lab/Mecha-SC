package com.mmlab.supercontroller.feature.devices

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.mmlab.supercontroller.core.devices.hid.HidState
import com.mmlab.supercontroller.core.devices.hid.MediaKey
import com.mmlab.supercontroller.core.devices.hid.MouseButton
import com.mmlab.supercontroller.core.devices.hid.PcCommand
import com.mmlab.supercontroller.core.devices.hid.PcKey
import com.mmlab.supercontroller.core.devices.hid.PcShortcut
import com.mmlab.supercontroller.designsystem.R as DsR
import com.mmlab.supercontroller.designsystem.component.MechaChip
import com.mmlab.supercontroller.designsystem.component.PillButton
import com.mmlab.supercontroller.designsystem.component.PlainItem
import com.mmlab.supercontroller.designsystem.component.StatusLine
import com.mmlab.supercontroller.designsystem.theme.Oz
import com.mmlab.supercontroller.designsystem.theme.Spacing

/** اختيار الكمبيوتر من الأجهزة المقترنة، مع زر يجعل الهاتف مرئيًا لأول اقتران. */
@Composable
internal fun PcPairDialog(s: Setup.PcPair, state: HidState, error: SetupError?, onEvent: (DevicesEvent) -> Unit) {
    AlertDialog(
        onDismissRequest = { onEvent(DevicesEvent.Dismiss) },
        title = { Text(stringResource(R.string.dv_p_pc)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(stringResource(R.string.dv_g_pc), color = Oz.colors.inkMuted)
                if (state == HidState.Unavailable) StatusLine(DsR.drawable.ic_warning, stringResource(R.string.dv_pc_unavailable), Oz.colors.error)
                PillButton(stringResource(R.string.dv_pc_visible), { onEvent(DevicesEvent.PcVisible) }, filled = false)
                if (s.bonded.isEmpty()) Text(stringResource(R.string.dv_pc_none), color = Oz.colors.ink)
                s.bonded.forEach { c ->
                    PlainItem(Modifier.fillMaxWidth(), onClick = { onEvent(DevicesEvent.PcChoose(c)) }) {
                        Text(c.name, color = if (c.isComputer) Oz.colors.ink else Oz.colors.inkMuted)
                    }
                }
                error?.let { StatusLine(DsR.drawable.ic_warning, stringResource(errorText(it)), Oz.colors.error) }
            }
        },
        confirmButton = { TextButton({ onEvent(DevicesEvent.PcRefresh) }) { Text(stringResource(R.string.dv_pc_refresh)) } },
        dismissButton = { TextButton({ onEvent(DevicesEvent.Dismiss) }) { Text(stringResource(R.string.dv_cancel)) } },
    )
}

/** لوحة الكمبيوتر: حالة الاتصال، ثم لوحة اللمس أو لوحة المفاتيح أو الريموت. */
@Composable
internal fun PcDialog(s: Setup.Pc, state: HidState, skipped: String, onEvent: (DevicesEvent) -> Unit) {
    AlertDialog(
        onDismissRequest = { onEvent(DevicesEvent.Dismiss) },
        title = { Text(s.device.name) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                PcStatus(state, onEvent)
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    PcTab.entries.forEach { t ->
                        MechaChip(s.tab == t, { onEvent(DevicesEvent.PcShowTab(t)) }, label = { Text(stringResource(tabLabel(t))) })
                    }
                }
                when (s.tab) {
                    PcTab.TOUCHPAD -> Touchpad(onEvent)
                    PcTab.KEYBOARD -> Keyboard(skipped, onEvent)
                    PcTab.REMOTE -> PcRemote(onEvent)
                }
            }
        },
        confirmButton = { TextButton({ onEvent(DevicesEvent.Dismiss) }) { Text(stringResource(R.string.dv_close)) } },
        dismissButton = { TextButton({ onEvent(DevicesEvent.Open(s.device)) }) { Text(stringResource(R.string.dv_edit)) } },
    )
}

@Composable
private fun PcStatus(state: HidState, onEvent: (DevicesEvent) -> Unit) {
    when (state) {
        is HidState.Connected -> StatusLine(DsR.drawable.ic_check_circle, stringResource(R.string.dv_pc_connected), Oz.colors.ink)

        is HidState.Connecting, HidState.Starting -> StatusLine(DsR.drawable.ic_info, stringResource(R.string.dv_pc_connecting), Oz.colors.ink)

        HidState.NeedsPermission -> StatusLine(DsR.drawable.ic_warning, stringResource(R.string.dv_e_ble_permission), Oz.colors.error)

        HidState.Unavailable -> StatusLine(DsR.drawable.ic_warning, stringResource(R.string.dv_pc_unavailable), Oz.colors.error)

        HidState.Ready -> {
            StatusLine(DsR.drawable.ic_info, stringResource(R.string.dv_pc_disconnected), Oz.colors.inkMuted)
            PillButton(stringResource(R.string.dv_pc_connect), { onEvent(DevicesEvent.PcConnect) }, filled = false)
        }
    }
}

/** لوحة اللمس: الحركة تحرّك المؤشر، النقر نقرة يسرى، الضغط المطوّل نقرة يمنى، والشريط الجانبي للتمرير. */
@Composable
private fun Touchpad(onEvent: (DevicesEvent) -> Unit) {
    // الكسور المتبقية من الحركة حتى لا تضيع الحركات البطيئة
    var restX by remember { mutableFloatStateOf(0f) }
    var restY by remember { mutableFloatStateOf(0f) }
    var restScroll by remember { mutableFloatStateOf(0f) }
    val pad = stringResource(R.string.dv_pc_touchpad)
    Text(stringResource(R.string.dv_pc_pad_hint), color = Oz.colors.inkMuted, style = MaterialTheme.typography.bodySmall)
    // المحاور فعلية على الشاشة، فلا تنعكس في الواجهة العربية
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(Modifier.fillMaxWidth().height(PAD_HEIGHT), horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Box(
                Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(Spacing.md)).background(Oz.colors.surfaceMuted)
                    .semantics { contentDescription = pad }
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { onEvent(DevicesEvent.Pc(PcCommand.Click(MouseButton.LEFT))) },
                            onLongPress = { onEvent(DevicesEvent.Pc(PcCommand.Click(MouseButton.RIGHT))) },
                        )
                    }
                    .pointerInput(Unit) {
                        detectDragGestures { change, drag ->
                            change.consume()
                            val x = restX + drag.x * SPEED
                            val y = restY + drag.y * SPEED
                            val dx = x.toInt()
                            val dy = y.toInt()
                            restX = x - dx
                            restY = y - dy
                            if (dx != 0 || dy != 0) onEvent(DevicesEvent.Pc(PcCommand.Move(dx, dy)))
                        }
                    },
            )
            Box(
                Modifier.width(SCROLL_WIDTH).fillMaxHeight().clip(RoundedCornerShape(Spacing.md)).background(Oz.colors.surfaceMuted)
                    .pointerInput(Unit) {
                        detectVerticalDragGestures { change, dy ->
                            change.consume()
                            // السحب للأعلى يمرّر للأعلى
                            val v = restScroll - dy / SCROLL_STEP
                            val steps = v.toInt()
                            restScroll = v - steps
                            if (steps != 0) onEvent(DevicesEvent.Pc(PcCommand.Scroll(steps)))
                        }
                    },
            )
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        PillButton(stringResource(R.string.dv_pc_left), { onEvent(DevicesEvent.Pc(PcCommand.Click(MouseButton.LEFT))) }, filled = false)
        PillButton(stringResource(R.string.dv_pc_right), { onEvent(DevicesEvent.Pc(PcCommand.Click(MouseButton.RIGHT))) }, filled = false)
    }
}

/** لوحة المفاتيح: نص يُكتب أو يُملى صوتيًا، ومفاتيح خاصة، واختصارات. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Keyboard(skipped: String, onEvent: (DevicesEvent) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    Text(stringResource(R.string.dv_pc_layout), color = Oz.colors.inkMuted, style = MaterialTheme.typography.bodySmall)
    OutlinedTextField(text, { text = it }, label = { Text(stringResource(R.string.dv_pc_text)) }, modifier = Modifier.fillMaxWidth())
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
        PillButton(stringResource(R.string.dv_pc_send), {
            onEvent(DevicesEvent.PcType(text))
            text = ""
        }, enabled = text.isNotEmpty())
        PillButton(stringResource(R.string.dv_pc_voice), { onEvent(DevicesEvent.PcVoice) }, filled = false, icon = DsR.drawable.ic_mic)
    }
    if (skipped.isNotEmpty()) StatusLine(DsR.drawable.ic_warning, stringResource(R.string.dv_pc_skipped, skipped), Oz.colors.error)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        KEYS.forEach { (k, label) -> PillButton(stringResource(label), { onEvent(DevicesEvent.Pc(PcCommand.Key(k))) }, filled = false) }
    }
    Text(stringResource(R.string.dv_pc_shortcuts), style = MaterialTheme.typography.titleSmall, color = Oz.colors.ink)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        SHORTCUTS.forEach { (sc, label) -> PillButton(stringResource(label), { onEvent(DevicesEvent.Pc(PcCommand.Shortcut(sc))) }, filled = false) }
    }
}

/** ريموت العرض التقديمي والوسائط. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PcRemote(onEvent: (DevicesEvent) -> Unit) {
    val textDirection = LocalLayoutDirection.current
    Text(stringResource(R.string.dv_pc_slides), style = MaterialTheme.typography.titleSmall, color = Oz.colors.ink)
    // السابق يسارًا والتالي يمينًا كما على الكمبيوتر
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            CompositionLocalProvider(LocalLayoutDirection provides textDirection) {
                PillButton(stringResource(R.string.dv_pc_prev_slide), { onEvent(DevicesEvent.Pc(PcCommand.Key(PcKey.LEFT))) }, filled = false)
                PillButton(stringResource(R.string.dv_pc_next_slide), { onEvent(DevicesEvent.Pc(PcCommand.Key(PcKey.RIGHT))) })
            }
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        PillButton(stringResource(R.string.dv_pc_start_show), { onEvent(DevicesEvent.Pc(PcCommand.Key(PcKey.F5))) }, filled = false)
        PillButton(stringResource(R.string.dv_pc_end_show), { onEvent(DevicesEvent.Pc(PcCommand.Key(PcKey.ESCAPE))) }, filled = false)
        PillButton(stringResource(R.string.dv_pc_black), { onEvent(DevicesEvent.Pc(PcCommand.Key(PcKey.BLACK_SCREEN))) }, filled = false)
    }
    Text(stringResource(R.string.dv_pc_media), style = MaterialTheme.typography.titleSmall, color = Oz.colors.ink)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            MEDIA.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    row.forEach { (k, label) ->
                        CompositionLocalProvider(LocalLayoutDirection provides textDirection) {
                            PillButton(stringResource(label), { onEvent(DevicesEvent.Pc(PcCommand.Media(k))) }, filled = k == MediaKey.PLAY_PAUSE)
                        }
                    }
                }
            }
        }
    }
}

private fun tabLabel(t: PcTab) = when (t) {
    PcTab.TOUCHPAD -> R.string.dv_pc_touchpad
    PcTab.KEYBOARD -> R.string.dv_pc_keyboard
    PcTab.REMOTE -> R.string.dv_pc_remote
}

private val KEYS = listOf(
    PcKey.ENTER to R.string.dv_pc_k_enter,
    PcKey.BACKSPACE to R.string.dv_pc_k_backspace,
    PcKey.TAB to R.string.dv_pc_k_tab,
    PcKey.ESCAPE to R.string.dv_pc_k_esc,
    PcKey.DELETE to R.string.dv_pc_k_delete,
    PcKey.UP to R.string.dv_k_up,
    PcKey.DOWN to R.string.dv_k_down,
    PcKey.LEFT to R.string.dv_k_left,
    PcKey.RIGHT to R.string.dv_k_right,
)

private val SHORTCUTS = listOf(
    PcShortcut.COPY to R.string.dv_pc_s_copy,
    PcShortcut.PASTE to R.string.dv_pc_s_paste,
    PcShortcut.CUT to R.string.dv_pc_s_cut,
    PcShortcut.UNDO to R.string.dv_pc_s_undo,
    PcShortcut.SELECT_ALL to R.string.dv_pc_s_select_all,
    PcShortcut.SWITCH_WINDOW to R.string.dv_pc_s_switch,
    PcShortcut.CLOSE_WINDOW to R.string.dv_pc_s_close,
    PcShortcut.SHOW_DESKTOP to R.string.dv_pc_s_desktop,
    PcShortcut.LOCK to R.string.dv_pc_s_lock,
)

private val MEDIA = listOf(
    listOf(MediaKey.PREVIOUS to R.string.dv_pc_m_prev, MediaKey.PLAY_PAUSE to R.string.dv_k_play, MediaKey.NEXT to R.string.dv_pc_m_next),
    listOf(MediaKey.VOLUME_DOWN to R.string.dv_k_vol_down, MediaKey.MUTE to R.string.dv_k_mute, MediaKey.VOLUME_UP to R.string.dv_k_vol_up),
)

private val PAD_HEIGHT = 220.dp
private val SCROLL_WIDTH = 44.dp
private const val SPEED = 0.8f
private const val SCROLL_STEP = 24f
