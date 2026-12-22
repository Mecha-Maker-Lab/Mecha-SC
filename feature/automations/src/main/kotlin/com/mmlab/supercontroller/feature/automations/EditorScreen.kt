package com.mmlab.supercontroller.feature.automations

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mmlab.supercontroller.core.control.PairedDevice
import com.mmlab.supercontroller.core.domain.automation.ActionStep
import com.mmlab.supercontroller.core.domain.automation.AutomationLimits
import com.mmlab.supercontroller.core.domain.automation.Condition
import com.mmlab.supercontroller.core.domain.automation.Trigger
import com.mmlab.supercontroller.designsystem.R as DsR
import com.mmlab.supercontroller.designsystem.component.MechaSlider
import com.mmlab.supercontroller.designsystem.component.OzTopBar
import com.mmlab.supercontroller.designsystem.component.PillButton
import com.mmlab.supercontroller.designsystem.component.PlainItem
import com.mmlab.supercontroller.designsystem.component.PowerLed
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

/** ما يفتحه المحرر فوق الصفحة: قائمة أنواع، أو نموذج نوع محدد. */
private sealed interface Sheet {
    data object PickTrigger : Sheet
    data object PickCondition : Sheet
    data object PickAction : Sheet
    data class OfTrigger(val kind: TriggerKind) : Sheet
    data class OfCondition(val kind: ConditionKind) : Sheet

    /** [index] خطوة موجودة تُستبدل، أو null لخطوة جديدة. */
    data class OfAction(val kind: ActionKind, val index: Int?) : Sheet
}

/** المحرر صفحة واحدة من كتل: «عندما» ثم «نفّذ»، وبينهما «فقط إذا» لوضع المحترف. */
@Composable
fun EditorScreen(state: EditorUiState, onEvent: (EditorEvent) -> Unit, onBack: () -> Unit, apps: List<LaunchableApp>, devices: List<PairedDevice>) {
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    val suggested = suggestedName(state)
    Column(Modifier.fillMaxSize()) {
        OzTopBar(
            stringResource(if (state.isNew) R.string.ed_title_new else R.string.ed_title_edit),
            onBack = onBack,
            backLabel = stringResource(R.string.au_close),
        )
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(Spacing.screen),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = Spacing.contentMaxWidth).fillMaxWidth()) {
                WhenBlock(state.trigger) { sheet = it }
                Link()
                if (state.pro || state.conditions.isNotEmpty()) {
                    IfBlock(state.conditions, onEvent) { sheet = Sheet.PickCondition }
                    Link()
                }
                DoBlock(state.actions, onEvent) { sheet = it }
                Column(Modifier.padding(top = Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    OutlinedTextField(
                        state.name,
                        { onEvent(EditorEvent.Name(it)) },
                        label = { Text(stringResource(R.string.ed_name)) },
                        placeholder = { Text(suggested, maxLines = 1) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (state.pro) Advanced(state, onEvent)
                    state.errors.forEach { e -> StatusLine(DsR.drawable.ic_warning, errorText(e), Oz.colors.error) }
                }
            }
        }
        PillButton(
            stringResource(R.string.ed_save),
            {
                // الاسم الفارغ يأخذ الاسم المقترح بدل رفض الحفظ
                if (state.name.isBlank()) onEvent(EditorEvent.Name(suggested))
                onEvent(EditorEvent.Save)
            },
            Modifier.fillMaxWidth().padding(horizontal = Spacing.screen, vertical = Spacing.sm).navigationBarsPadding(),
            icon = DsR.drawable.ic_check_circle,
        )
    }
    Sheets(sheet, state, apps, devices, onEvent) { sheet = it }
}

@Composable
private fun suggestedName(s: EditorUiState): String {
    val t = s.trigger ?: return stringResource(R.string.ed_title_new)
    val first = s.actions.firstOrNull()?.let { " · " + stringResource(AutoLabels.action(it.action)) }.orEmpty()
    return stringResource(AutoLabels.trigger(t)) + first
}

/** كتلة بعنوان كبير وضوء يعمل متى امتلأت. */
@Composable
private fun Block(title: String, filled: Boolean, content: @Composable ColumnScope.() -> Unit) {
    RivetedCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            PowerLed(filled)
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge, color = Oz.colors.ink)
        }
        Column(Modifier.padding(top = Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.sm), content = content)
    }
}

/** ذراع معدني يصل الكتل ببعضها. */
@Composable
private fun Link() {
    val c = Oz.colors
    Canvas(Modifier.fillMaxWidth().height(LINK)) {
        val w = LINK.toPx() / 2
        listOf(size.width * 0.2f, size.width * 0.8f).forEach { x ->
            drawRect(c.edgeDark, Offset(x - w / 2, 0f), Size(w, size.height))
            drawRect(c.edgeLight, Offset(x - w / 2, 0f), Size(1.dp.toPx(), size.height))
        }
    }
}

@Composable
private fun WhenBlock(trigger: Trigger?, open: (Sheet) -> Unit) = Block(stringResource(R.string.ed_step_trigger), trigger != null) {
    if (trigger == null) {
        PillButton(stringResource(R.string.ed_pick_trigger), { open(Sheet.PickTrigger) }, icon = DsR.drawable.ic_add)
    } else {
        Step(stringResource(AutoLabels.trigger(trigger)), AutoLabels.detail(trigger), AutoLabels.missing(trigger), { open(Sheet.OfTrigger(kindOf(trigger))) })
        PillButton(stringResource(R.string.ed_change), { open(Sheet.PickTrigger) }, filled = false, icon = DsR.drawable.ic_refresh)
    }
}

@Composable
private fun IfBlock(list: List<Condition>, onEvent: (EditorEvent) -> Unit, add: () -> Unit) =
    Block(stringResource(R.string.ed_step_conditions), list.isNotEmpty()) {
        Text(stringResource(R.string.ed_conditions_hint), color = Oz.colors.inkMuted, style = MaterialTheme.typography.bodyMedium)
        list.forEachIndexed { i, cond ->
            Step(stringResource(AutoLabels.condition(cond)), null, false, null) {
                StepKey(DsR.drawable.ic_delete, R.string.au_delete) { onEvent(EditorEvent.RemoveCondition(i)) }
            }
        }
        PillButton(stringResource(R.string.ed_add_condition), add, filled = false, icon = DsR.drawable.ic_add)
    }

@Composable
private fun DoBlock(list: List<ActionStep>, onEvent: (EditorEvent) -> Unit, open: (Sheet) -> Unit) =
    Block(stringResource(R.string.ed_step_actions), list.isNotEmpty()) {
        val up = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -UP else UP
        list.forEachIndexed { i, st ->
            val wait = if (st.delaySeconds > 0) latinString(R.string.ed_delay, st.delaySeconds) else null
            Step(
                "${i + 1}. " + stringResource(AutoLabels.action(st.action)),
                listOfNotNull(AutoLabels.detail(st.action), wait).joinToString(" · ").ifBlank { null },
                AutoLabels.missing(st.action),
                { open(Sheet.OfAction(kindOf(st.action), i)) },
            ) {
                if (i > 0) StepKey(DsR.drawable.ic_chevron, R.string.ed_up, Modifier.rotate(up)) { onEvent(EditorEvent.MoveAction(i, i - 1)) }
                StepKey(DsR.drawable.ic_delete, R.string.au_delete) { onEvent(EditorEvent.RemoveAction(i)) }
            }
        }
        if (list.size < AutomationLimits.MAX_ACTIONS) {
            PillButton(stringResource(R.string.ed_add_action), { open(Sheet.PickAction) }, filled = list.isEmpty(), icon = DsR.drawable.ic_add)
        }
    }

/** سطر داخل كتلة: الاسم وتفصيله، والنقص بلون التحذير، والضغط يفتح النموذج. */
@Composable
private fun Step(title: String, detail: String?, missing: Boolean, onClick: (() -> Unit)?, keys: @Composable RowScope.() -> Unit = {}) {
    PlainItem(Modifier.fillMaxWidth(), onClick = onClick) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Oz.colors.ink, style = MaterialTheme.typography.titleSmall)
            if (detail != null) Text(detail, color = Oz.colors.inkMuted, style = MaterialTheme.typography.bodySmall)
            if (missing) Text(stringResource(R.string.ed_missing), color = Oz.colors.warning, style = MaterialTheme.typography.bodySmall)
        }
        keys()
    }
}

@Composable
private fun StepKey(icon: Int, label: Int, turn: Modifier = Modifier, onClick: () -> Unit) = IconButton(onClick) {
    Icon(painterResource(icon), stringResource(label), turn, tint = Oz.colors.inkMuted)
}

@Composable
private fun Advanced(state: EditorUiState, onEvent: (EditorEvent) -> Unit) = RivetedCard(Modifier.fillMaxWidth()) {
    Text(stringResource(R.string.ed_advanced), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall, color = Oz.colors.ink)
    SwitchRow(stringResource(R.string.ed_once), state.oncePerDay, { onEvent(EditorEvent.OncePerDay(it)) })
    SwitchRow(stringResource(R.string.ed_notify), state.notifyOnRun, { onEvent(EditorEvent.Notify(it)) }, subtitle = stringResource(R.string.ed_notify_sub))
    Text(latinString(R.string.ed_cooldown, state.cooldownMinutes), color = Oz.colors.ink)
    MechaSlider(state.cooldownMinutes.toFloat(), { onEvent(EditorEvent.Cooldown(it.toInt())) }, range = 0f..240f)
}

/** قائمة أنواع مقسّمة إلى مجموعات بعناوين؛ اختيار واحد يفتح نموذجه. */
@Composable
private fun <T> PickDialog(title: String, groups: List<Pair<Int?, List<T>>>, label: (T) -> Int, onPick: (T) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                groups.forEach { (head, kinds) ->
                    if (head != null) SectionTitle(stringResource(head))
                    kinds.forEach { k ->
                        PlainItem(Modifier.fillMaxWidth(), onClick = { onPick(k) }) { Text(stringResource(label(k)), color = Oz.colors.ink) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text(stringResource(R.string.au_close)) } },
    )
}

private val TRIGGER_GROUPS = listOf(R.string.ed_group_time, R.string.ed_group_connect, R.string.ed_group_apps, R.string.ed_group_home)
private val ACTION_GROUPS = listOf(R.string.ed_group_phone, R.string.ed_group_control, R.string.ed_group_home, R.string.ed_group_advanced)

@Composable
private fun Sheets(
    sheet: Sheet?,
    state: EditorUiState,
    apps: List<LaunchableApp>,
    devices: List<PairedDevice>,
    onEvent: (EditorEvent) -> Unit,
    show: (Sheet?) -> Unit,
) {
    val close = { show(null) }
    when (sheet) {
        null -> Unit

        Sheet.PickTrigger -> PickDialog(
            stringResource(R.string.ed_pick_trigger),
            TRIGGER_GROUPS.mapIndexed { g, title -> title to TriggerKind.entries.filter { it.group == g } },
            { it.label },
            { show(Sheet.OfTrigger(it)) },
            close,
        )

        Sheet.PickCondition -> PickDialog(
            stringResource(R.string.ed_add_condition),
            listOf(null to ConditionKind.entries.toList()),
            { it.label },
            { show(Sheet.OfCondition(it)) },
            close,
        )

        // الأوامر المتقدمة (Webhook وShizuku) لوضع المحترف فقط
        Sheet.PickAction -> PickDialog(
            stringResource(R.string.ed_add_action),
            ACTION_GROUPS.take(if (state.pro) ACTION_GROUPS.size else ACTION_GROUPS.size - 1)
                .mapIndexed { g, title -> title to ActionKind.entries.filter { it.group == g } },
            { it.label },
            { show(Sheet.OfAction(it, null)) },
            close,
        )

        is Sheet.OfTrigger -> TriggerForm(
            sheet.kind,
            apps,
            devices,
            state.homeDevices,
            BeaconSearch(state.beacons, state.scanningBeacons) { onEvent(EditorEvent.ScanBeacons) },
            onDone = {
                onEvent(EditorEvent.SetTrigger(it))
                close()
            },
            onDismiss = {
                onEvent(EditorEvent.StopBeacons)
                close()
            },
        )

        is Sheet.OfCondition -> ConditionForm(sheet.kind, devices, onDone = {
            onEvent(EditorEvent.AddCondition(it))
            close()
        }, onDismiss = close)

        is Sheet.OfAction -> ActionForm(sheet.kind, apps, state.homeDevices, state.scenes, onDone = { a, d ->
            onEvent(if (sheet.index == null) EditorEvent.AddAction(a, d) else EditorEvent.ReplaceAction(sheet.index, a, d))
            close()
        }, onDismiss = close)
    }
}

private val LINK = 18.dp

// السهم يشير لنهاية السطر، فندوّره للأعلى حسب اتجاه اللغة
private const val UP = -90f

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
