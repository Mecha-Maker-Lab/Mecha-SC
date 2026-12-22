package com.mmlab.supercontroller.feature.devices.pad

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mmlab.supercontroller.core.devices.ble.BlePermissions
import com.mmlab.supercontroller.core.devices.hid.HidState
import com.mmlab.supercontroller.core.devices.pad.PadPart
import com.mmlab.supercontroller.core.devices.pad.PadProfile
import com.mmlab.supercontroller.core.devices.pad.PadStyle
import com.mmlab.supercontroller.designsystem.R as DsR
import com.mmlab.supercontroller.designsystem.component.MechaChip
import com.mmlab.supercontroller.designsystem.component.OzTopBar
import com.mmlab.supercontroller.designsystem.component.PillButton
import com.mmlab.supercontroller.designsystem.component.PlainItem
import com.mmlab.supercontroller.designsystem.component.PowerLed
import com.mmlab.supercontroller.designsystem.component.RivetedCard
import com.mmlab.supercontroller.designsystem.component.SectionTitle
import com.mmlab.supercontroller.designsystem.component.StatusLine
import com.mmlab.supercontroller.designsystem.component.SwitchRow
import com.mmlab.supercontroller.designsystem.theme.Oz
import com.mmlab.supercontroller.designsystem.theme.Spacing
import com.mmlab.supercontroller.feature.devices.PC_PERMISSIONS
import com.mmlab.supercontroller.feature.devices.R
import com.mmlab.supercontroller.feature.devices.VISIBLE_SECONDS

/** يد الألعاب: صفحة الاختيار، ثم اليد على الشاشة كلها. [onPhysical] يفتح ضبط اليد الحقيقية. */
@Composable
fun PadRoute(onBack: () -> Unit, onPhysical: () -> Unit, viewModel: PadViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { viewModel.refresh() }
    val visible = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { viewModel.refresh() }
    val refresh = { if (BlePermissions.granted(context, PC_PERMISSIONS)) viewModel.refresh() else permission.launch(PC_PERMISSIONS) }
    // لا نسأل عن إذن Bluetooth عند الفتح؛ نقرأ الأجهزة فقط إن كان ممنوحًا
    LaunchedEffect(Unit) { if (BlePermissions.granted(context, PC_PERMISSIONS)) viewModel.refresh() }
    DisposableEffect(Unit) { onDispose { viewModel.play(false) } }
    val actions = PadActions(
        viewModel::update,
        viewModel::select,
        viewModel::add,
        viewModel::delete,
        refresh,
        {
            if (BlePermissions.granted(context, PC_PERMISSIONS)) {
                val ask = Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, VISIBLE_SECONDS)
                runCatching { visible.launch(ask) }
            } else {
                permission.launch(PC_PERMISSIONS)
            }
        },
        viewModel::connect,
        viewModel::play,
        viewModel::touch,
    )
    if (state.playing) PadPlay(state, actions) else PadHub(state, actions, onBack, onPhysical)
}

@Composable
fun PadHub(state: PadUiState, actions: PadActions, onBack: () -> Unit, onPhysical: () -> Unit) {
    val profile = state.data.profile
    Column(Modifier.fillMaxSize()) {
        OzTopBar(stringResource(R.string.pad_title), onBack = onBack)
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(Spacing.screen),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = Spacing.contentMaxWidth), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    PadStyle.entries.forEach { s -> StyleCard(s, s == profile.style, Modifier.weight(1f)) { actions.update(profile.copy(style = s)) } }
                }
                Text(stringResource(R.string.pad_unaffiliated), color = Oz.colors.inkMuted, style = MaterialTheme.typography.bodySmall)
                Profiles(state, actions)
                Computer(state, actions)
                SectionTitle(stringResource(R.string.pad_options))
                RivetedCard(Modifier.fillMaxWidth()) {
                    SwitchRow(
                        stringResource(R.string.pad_mode_keys),
                        profile.keyboard,
                        { actions.update(profile.copy(keyboard = it, map = emptyMap())) },
                        subtitle = stringResource(R.string.pad_mode_keys_sub),
                    )
                    val tilt = { on: Boolean -> actions.update(profile.copy(tilt = on)) }
                    SwitchRow(stringResource(R.string.pad_tilt), profile.tilt, tilt, subtitle = stringResource(R.string.pad_tilt_sub))
                    SwitchRow(stringResource(R.string.pad_vibrate), profile.vibrate, { actions.update(profile.copy(vibrate = it)) })
                }
                RivetedCard(Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.pad_physical_title), style = MaterialTheme.typography.titleMedium, color = Oz.colors.ink)
                    Text(stringResource(R.string.pad_physical_body), color = Oz.colors.inkMuted)
                    PillButton(stringResource(R.string.pad_physical_open), onPhysical, Modifier.padding(top = Spacing.sm), filled = false)
                }
                RivetedCard(Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.pad_console_title), style = MaterialTheme.typography.titleMedium, color = Oz.colors.ink)
                    Text(stringResource(R.string.pad_console_body), color = Oz.colors.inkMuted)
                }
            }
        }
        PillButton(
            stringResource(R.string.pad_play),
            { actions.play(true) },
            Modifier.fillMaxWidth().padding(horizontal = Spacing.screen, vertical = Spacing.sm),
            icon = DsR.drawable.ic_gamepad,
        )
    }
}

@Composable
private fun StyleCard(style: PadStyle, selected: Boolean, modifier: Modifier, onClick: () -> Unit) = RivetedCard(modifier, onClick = onClick) {
    val ink = PadInk(Oz.colors, style, rememberTextMeasurer(), MaterialTheme.typography.titleMedium)
    PowerLed(selected)
    Canvas(Modifier.fillMaxWidth().aspectRatio(1.5f)) { drawMini(ink) }
    Text(
        stringResource(if (style == PadStyle.PLAYSTATION) R.string.pad_style_ps else R.string.pad_style_xbox),
        Modifier.fillMaxWidth().padding(top = Spacing.sm),
        style = MaterialTheme.typography.titleSmall,
        color = if (selected) Oz.colors.ink else Oz.colors.inkMuted,
        textAlign = TextAlign.Center,
    )
}

/** اليد مصغّرة: نفس المواقع والرسم المستعمل في اللعب. */
private fun DrawScope.drawMini(ink: PadInk) {
    val spots = PadProfile("", style = ink.style).spots(true)
    listOf(PadPart.STICK_L to MINI, PadPart.STICK_R to MINI, PadPart.DPAD to MINI, PadPart.FACE to MINI_FACE).forEach { (part, k) ->
        val s = spots.getValue(part)
        val w = size.width * k
        val x = (size.width * s.x - w / 2).coerceIn(0f, size.width - w)
        val y = (size.height * s.y - w / 2).coerceIn(0f, size.height - w)
        inset(x, y, size.width - w - x, size.height - w - y) {
            drawPart(part, PartTouch(), ink)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Profiles(state: PadUiState, actions: PadActions) {
    var naming by remember { mutableStateOf(false) }
    SectionTitle(stringResource(R.string.pad_profiles))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        val current = state.data.profile.id
        state.data.profiles.forEach { p ->
            MechaChip(p.id == current, { actions.select(p.id) }, { Text(p.name.ifBlank { stringResource(R.string.pad_profile_main) }) })
        }
        MechaChip(false, { naming = true }, { Text("+ " + stringResource(R.string.pad_profile_new)) })
        if (state.data.profiles.size > 1) MechaChip(false, { actions.delete(current) }, { Text(stringResource(R.string.pad_profile_delete)) })
    }
    if (!naming) return
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { naming = false },
        title = { Text(stringResource(R.string.pad_profile_new)) },
        text = { OutlinedTextField(name, { name = it.take(NAME_MAX) }, label = { Text(stringResource(R.string.pad_profile_name)) }, singleLine = true) },
        confirmButton = {
            TextButton({
                actions.add(name)
                naming = false
            }, enabled = name.isNotBlank()) { Text(stringResource(R.string.pad_done)) }
        },
        dismissButton = { TextButton({ naming = false }) { Text(stringResource(R.string.dv_cancel)) } },
    )
}

@Composable
private fun Computer(state: PadUiState, actions: PadActions) {
    val c = Oz.colors
    SectionTitle(stringResource(R.string.pad_computer))
    RivetedCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            when (state.link) {
                is HidState.Connected -> StatusLine(DsR.drawable.ic_check_circle, stringResource(R.string.dv_pc_connected), c.success)
                is HidState.Connecting, HidState.Starting -> StatusLine(DsR.drawable.ic_info, stringResource(R.string.dv_pc_connecting), c.ink)
                else -> Text(stringResource(R.string.pad_computer_hint), color = c.inkMuted)
            }
            state.computers.forEach { pc ->
                PlainItem(Modifier.fillMaxWidth(), onClick = { actions.connect(pc) }) {
                    PowerLed((state.link as? HidState.Connected)?.address == pc.address, Modifier.padding(end = Spacing.sm))
                    Text(pc.name, color = if (pc.isComputer) c.ink else c.inkMuted)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                PillButton(stringResource(R.string.dv_pc_visible), actions.visible, filled = state.computers.isEmpty())
                PillButton(stringResource(R.string.dv_pc_refresh), actions.refresh, filled = false)
            }
        }
    }
}

private const val MINI = 0.25f
private const val MINI_FACE = 0.3f
private const val NAME_MAX = 30
