package com.mmlab.supercontroller.feature.automations

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mmlab.supercontroller.core.control.PairedDevice
import com.mmlab.supercontroller.designsystem.R as DsR
import com.mmlab.supercontroller.designsystem.component.OzTopBar
import com.mmlab.supercontroller.designsystem.component.PillButton
import com.mmlab.supercontroller.designsystem.component.RivetedCard
import com.mmlab.supercontroller.designsystem.component.SectionTitle
import com.mmlab.supercontroller.designsystem.component.StatusLine
import com.mmlab.supercontroller.designsystem.component.SwitchRow
import com.mmlab.supercontroller.designsystem.format.latinString
import com.mmlab.supercontroller.designsystem.theme.Oz
import com.mmlab.supercontroller.designsystem.theme.Spacing

/**
 * @param onSaved بعد الحفظ؛ isNew = أتمتة جديدة (يعرض التطبيق إعلانًا بينيًا بعدها وفق قواعد الإعلانات).
 */
@Composable
fun EditorRoute(onBack: () -> Unit, onSaved: (isNew: Boolean) -> Unit, pairedDevices: () -> List<PairedDevice>, viewModel: EditorViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val apps = remember { AppList.launchable(context) }
    val devices = remember { pairedDevices() }
    LaunchedEffect(viewModel) { viewModel.saved.collect { onSaved(it.isNew) } }
    EditorScreen(state, viewModel::onEvent, onBack, apps, devices)
}

@Composable
fun EditorScreen(state: EditorUiState, onEvent: (EditorEvent) -> Unit, onBack: () -> Unit, apps: List<LaunchableApp>, devices: List<PairedDevice>) {
    val c = Oz.colors
    val context = LocalContext.current
    var triggerForm by remember { mutableStateOf<TriggerKind?>(null) }
    var conditionForm by remember { mutableStateOf<ConditionKind?>(null) }
    var actionForm by remember { mutableStateOf<ActionKind?>(null) }
    Column(Modifier.fillMaxSize()) {
        OzTopBar(
            stringResource(if (state.isNew) R.string.ed_title_new else R.string.ed_title_edit),
            onBack = onBack,
            backLabel = stringResource(R.string.au_close),
        )
        // شريط الخطوات: يمكن الرجوع لأي خطوة
        Row(Modifier.fillMaxWidth().padding(Spacing.sm), horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            EditorStep.entries.forEach { s ->
                FilterChip(selected = state.step == s, onClick = { onEvent(EditorEvent.Go(s)) }, label = { Text(stringResource(stepLabel(s))) })
            }
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(Spacing.screen),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = Spacing.contentMaxWidth).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                when (state.step) {
                    EditorStep.TRIGGER -> {
                        state.trigger?.let { t ->
                            RivetedCard(Modifier.fillMaxWidth()) {
                                StatusLine(DsR.drawable.ic_check_circle, latinString(R.string.ed_when, context.getString(AutoLabels.trigger(t))), c.success)
                            }
                        }
                        listOf(R.string.ed_group_time, R.string.ed_group_connect, R.string.ed_group_apps, R.string.ed_group_home).forEachIndexed { g, title ->
                            SectionTitle(stringResource(title))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                                TriggerKind.entries.filter { it.group == g }.forEach { k ->
                                    FilterChip(selected = false, onClick = { triggerForm = k }, label = { Text(stringResource(k.label)) })
                                }
                            }
                        }
                    }

                    EditorStep.CONDITIONS -> {
                        Text(stringResource(R.string.ed_conditions_hint), color = c.inkMuted)
                        state.conditions.forEachIndexed { i, cond ->
                            RivetedCard(Modifier.fillMaxWidth()) {
                                Text(stringResource(AutoLabels.condition(cond)), color = c.ink)
                                PillButton(stringResource(R.string.au_delete), {
                                    onEvent(EditorEvent.RemoveCondition(i))
                                }, filled = false, icon = DsR.drawable.ic_delete)
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                            ConditionKind.entries.forEach { k ->
                                FilterChip(selected = false, onClick = { conditionForm = k }, label = { Text(stringResource(k.label)) })
                            }
                        }
                        PillButton(stringResource(R.string.ed_next), { onEvent(EditorEvent.Go(EditorStep.ACTIONS)) })
                    }

                    EditorStep.ACTIONS -> {
                        state.actions.forEachIndexed { i, st ->
                            RivetedCard(Modifier.fillMaxWidth()) {
                                Text("${i + 1}. " + stringResource(AutoLabels.action(st.action)), color = c.ink, style = MaterialTheme.typography.titleSmall)
                                if (st.delaySeconds > 0) Text(latinString(R.string.ed_delay, st.delaySeconds), color = c.inkMuted)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                                    if (i > 0) PillButton(stringResource(R.string.ed_up), { onEvent(EditorEvent.MoveAction(i, i - 1)) }, filled = false)
                                    PillButton(stringResource(R.string.au_delete), {
                                        onEvent(EditorEvent.RemoveAction(i))
                                    }, filled = false, icon = DsR.drawable.ic_delete)
                                }
                            }
                        }
                        listOf(R.string.ed_group_phone, R.string.ed_group_control, R.string.ed_group_home, R.string.ed_group_advanced).forEachIndexed {
                                g,
                                title,
                            ->
                            SectionTitle(stringResource(title))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                                ActionKind.entries.filter { it.group == g }.forEach { k ->
                                    FilterChip(selected = false, onClick = { actionForm = k }, label = { Text(stringResource(k.label)) })
                                }
                            }
                        }
                        PillButton(stringResource(R.string.ed_next), { onEvent(EditorEvent.Go(EditorStep.SAVE)) })
                    }

                    EditorStep.SAVE -> {
                        OutlinedTextField(
                            state.name,
                            { onEvent(EditorEvent.Name(it)) },
                            label = { Text(stringResource(R.string.ed_name)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            stringResource(R.string.ed_advanced),
                            style = MaterialTheme.typography.titleSmall,
                            color = c.ink,
                            modifier = Modifier.semantics {
                                heading()
                            },
                        )
                        SwitchRow(stringResource(R.string.ed_once), state.oncePerDay, { onEvent(EditorEvent.OncePerDay(it)) })
                        SwitchRow(stringResource(R.string.ed_notify), state.notifyOnRun, {
                            onEvent(EditorEvent.Notify(it))
                        }, subtitle = stringResource(R.string.ed_notify_sub))
                        Text(latinString(R.string.ed_cooldown, state.cooldownMinutes), color = c.ink)
                        androidx.compose.material3.Slider(
                            value = state.cooldownMinutes.toFloat(),
                            onValueChange = { onEvent(EditorEvent.Cooldown(it.toInt())) },
                            valueRange = 0f..240f,
                        )
                        state.errors.forEach { e -> StatusLine(DsR.drawable.ic_warning, errorText(e), c.error) }
                        PillButton(stringResource(R.string.ed_save), { onEvent(EditorEvent.Save) }, icon = DsR.drawable.ic_check_circle)
                    }
                }
            }
        }
    }
    triggerForm?.let { k ->
        TriggerForm(
            k,
            apps,
            devices,
            state.homeDevices,
            BeaconSearch(state.beacons, state.scanningBeacons) {
                onEvent(EditorEvent.ScanBeacons)
            },
            onDone = {
                onEvent(EditorEvent.SetTrigger(it))
                triggerForm = null
            },
            onDismiss = {
                onEvent(EditorEvent.StopBeacons)
                triggerForm = null
            },
        )
    }
    conditionForm?.let { k ->
        ConditionForm(k, devices, onDone = {
            onEvent(EditorEvent.AddCondition(it))
            conditionForm = null
        }, onDismiss = { conditionForm = null })
    }
    actionForm?.let { k ->
        ActionForm(k, apps, state.homeDevices, state.scenes, onDone = { a, d ->
            onEvent(EditorEvent.AddAction(a, d))
            actionForm = null
        }, onDismiss = { actionForm = null })
    }
}

private fun stepLabel(s: EditorStep): Int = when (s) {
    EditorStep.TRIGGER -> R.string.ed_step_trigger
    EditorStep.CONDITIONS -> R.string.ed_step_conditions
    EditorStep.ACTIONS -> R.string.ed_step_actions
    EditorStep.SAVE -> R.string.ed_step_save
}

@Composable
private fun errorText(key: String): String = stringResource(
    when (key) {
        "trigger" -> R.string.err_trigger
        "name_blank" -> R.string.err_name
        "no_actions" -> R.string.err_actions
        "bad_url" -> R.string.err_url
        "too_many_actions" -> R.string.err_too_many
        else -> R.string.err_generic
    },
)
