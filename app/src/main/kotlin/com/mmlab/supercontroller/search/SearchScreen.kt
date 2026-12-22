package com.mmlab.supercontroller.search

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mmlab.supercontroller.R
import com.mmlab.supercontroller.core.domain.control.ControlMethod
import com.mmlab.supercontroller.core.domain.text.Fuzzy
import com.mmlab.supercontroller.designsystem.R as DsR
import com.mmlab.supercontroller.designsystem.component.Chevron
import com.mmlab.supercontroller.designsystem.component.MagicLens
import com.mmlab.supercontroller.designsystem.component.MechaChip
import com.mmlab.supercontroller.designsystem.component.PillButton
import com.mmlab.supercontroller.designsystem.component.PlainItem
import com.mmlab.supercontroller.designsystem.component.RivetedCard
import com.mmlab.supercontroller.designsystem.component.SectionTitle
import com.mmlab.supercontroller.designsystem.component.SwitchRow
import com.mmlab.supercontroller.designsystem.theme.FieldShape
import com.mmlab.supercontroller.designsystem.theme.Oz
import com.mmlab.supercontroller.designsystem.theme.Spacing
import com.mmlab.supercontroller.feature.home.Labels
import com.mmlab.supercontroller.feature.home.R as HomeR
import com.mmlab.supercontroller.feature.settings.SettingsPage
import com.mmlab.supercontroller.mika.HearFailure
import com.mmlab.supercontroller.mika.MikaEar
import com.mmlab.supercontroller.mika.MikaSounds

/** أقسام النتائج بترتيب ظهورها. */
private enum class Group(val title: Int) {
    CONTROLLERS(R.string.tab_control),
    AUTOMATIONS(R.string.tab_automations),
    SCREENS(R.string.search_group_screens),
    SETTINGS(R.string.tab_settings),
}

/** نتيجة: عنوان مقروء + أيقونة + وجهة (أو إعداد يُبدَّل في مكانه). */
private data class SearchItem(val title: String, val group: Group, val icon: Int, val target: SearchTarget? = null, val setting: QuickSetting? = null)

/** إجراءات البحث الصادرة من الواجهة. */
data class SearchActions(
    val onQuery: (String) -> Unit = {},
    val onMic: () -> Unit = {},
    val onOpen: (SearchTarget) -> Unit = {},
    val onRun: (String) -> Unit = {},
    val onToggle: (QuickSetting, Boolean) -> Unit = { _, _ -> },
    val onClearRecent: () -> Unit = {},
)

/**
 * البحث الشامل: المتحكمات والأتمتات والشاشات والإعدادات بمطابقة تتسامح مع الأخطاء وتوحّد العربية،
 * وكتابةً أو صوتًا. الجملة التي يفهمها ميكا أمرًا تظهر أولًا بزر «نفّذ».
 */
@Composable
fun SearchRoute(onOpen: (SearchTarget) -> Unit, onRun: (String) -> Unit, viewModel: SearchViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val sounds = remember { MikaSounds(context) }
    val ear = remember { MikaEar(context, viewModel, sounds::listen) }
    DisposableEffect(Unit) {
        onDispose {
            ear.release()
            sounds.release()
        }
    }
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) ear.listen() else viewModel.failedToHear(HearFailure.NO_PERMISSION)
    }
    SearchScreen(
        state,
        SearchActions(
            onQuery = viewModel::onQuery,
            onMic = {
                when {
                    state.listening -> ear.stop()
                    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED -> ear.listen()
                    else -> mic.launch(Manifest.permission.RECORD_AUDIO)
                }
            },
            onOpen = {
                viewModel.remember()
                onOpen(it)
            },
            onRun = {
                viewModel.remember()
                onRun(it)
            },
            onToggle = viewModel::toggle,
            onClearRecent = viewModel::clearRecent,
        ),
    )
}

@Composable
fun SearchScreen(state: SearchUiState, actions: SearchActions) {
    val c = Oz.colors
    val res = LocalResources.current
    val all = remember(state.automations, res) { index({ res.getString(it) }, state.automations.map { it.id to it.name }) }
    val results = remember(state.query, all) { if (state.query.isBlank()) emptyList() else Fuzzy.search(state.query, all, THRESHOLD) { it.title } }
    Column(Modifier.fillMaxSize().statusBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        SearchField(state, actions, Modifier.widthIn(max = Spacing.contentMaxWidth).fillMaxWidth().padding(Spacing.screen))
        state.message?.let {
            Text(stringResource(it), style = MaterialTheme.typography.bodyMedium, color = c.warning, modifier = Modifier.padding(horizontal = Spacing.screen))
        }
        LazyColumn(
            Modifier.widthIn(max = Spacing.contentMaxWidth).fillMaxSize(),
            contentPadding = PaddingValues(horizontal = Spacing.screen, vertical = Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            if (state.query.isBlank()) {
                item { Suggestions(state, actions) }
                return@LazyColumn
            }
            state.command?.let { command -> item { CommandCard(command) { actions.onRun(command) } } }
            if (results.isEmpty() && state.command == null) {
                item { Text(stringResource(R.string.search_empty), color = c.ink) }
            }
            Group.entries.forEach { g ->
                val inGroup = results.filter { it.group == g }
                if (inGroup.isEmpty()) return@forEach
                item(g.name) { SectionTitle(stringResource(g.title)) }
                items(inGroup, key = { g.name + it.title + it.target }) { ResultRow(it, state, actions) }
            }
        }
    }
}

@Composable
private fun SearchField(state: SearchUiState, actions: SearchActions, modifier: Modifier) {
    val c = Oz.colors
    OutlinedTextField(
        state.query,
        actions.onQuery,
        modifier,
        singleLine = true,
        shape = FieldShape,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = c.holo,
            unfocusedBorderColor = c.border,
            focusedContainerColor = c.surface,
            unfocusedContainerColor = c.surface,
        ),
        leadingIcon = { MagicLens(Modifier.size(32.dp), strong = state.listening) },
        trailingIcon = {
            Row {
                if (state.query.isNotEmpty()) {
                    IconButton({
                        actions.onQuery("")
                    }) { Icon(painterResource(DsR.drawable.ic_close), stringResource(R.string.search_clear), tint = c.inkMuted) }
                }
                IconButton(actions.onMic) {
                    Icon(
                        painterResource(DsR.drawable.ic_mic),
                        stringResource(if (state.listening) R.string.mika_stop else R.string.search_voice),
                        tint = if (state.listening) c.holo else c.ink,
                    )
                }
            }
        },
        placeholder = { Text(stringResource(if (state.listening) R.string.search_listening else R.string.search_hint)) },
    )
}

/** قبل الكتابة: ما بحثت عنه مؤخرًا، ثم أمثلة أوامر وأماكن شائعة. */
@Composable
private fun Suggestions(state: SearchUiState, actions: SearchActions) {
    val c = Oz.colors
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        val recent = state.settings.recentSearches
        if (recent.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionTitle(stringResource(R.string.search_recent), Modifier.weight(1f))
                TextButton(actions.onClearRecent) { Text(stringResource(R.string.search_recent_clear), color = c.ink) }
            }
            Chips(recent, actions.onQuery)
        }
        SectionTitle(stringResource(R.string.search_try))
        Chips(listOf(R.string.search_try_1, R.string.search_try_2, R.string.search_try_3, R.string.search_try_4).map { stringResource(it) }, actions.onQuery)
    }
}

@Composable
private fun Chips(texts: List<String>, onPick: (String) -> Unit) = FlowRow(
    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
) { texts.forEach { t -> MechaChip(false, { onPick(t) }, { Text(t) }) } }

@Composable
private fun CommandCard(command: String, onRun: () -> Unit) = RivetedCard(Modifier.fillMaxWidth()) {
    Text(stringResource(R.string.search_command), style = MaterialTheme.typography.bodySmall, color = Oz.colors.inkMuted)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
        Text(command, style = MaterialTheme.typography.titleMedium, color = Oz.colors.ink, modifier = Modifier.weight(1f))
        PillButton(stringResource(R.string.search_run), onRun, icon = DsR.drawable.ic_bolt)
    }
}

@Composable
private fun ResultRow(item: SearchItem, state: SearchUiState, actions: SearchActions) {
    val c = Oz.colors
    val setting = item.setting
    if (setting != null) {
        PlainItem(Modifier.fillMaxWidth()) { SwitchRow(item.title, setting.isOn(state.settings), { actions.onToggle(setting, it) }) }
        return
    }
    PlainItem(Modifier.fillMaxWidth(), onClick = { item.target?.let(actions.onOpen) }) {
        Icon(painterResource(item.icon), null, Modifier.size(24.dp), tint = c.ink)
        Spacer(Modifier.size(Spacing.md))
        Text(item.title, style = MaterialTheme.typography.bodyLarge, color = c.ink, modifier = Modifier.weight(1f))
        Chevron()
    }
}

/** كل ما يمكن الوصول إليه بالبحث. */
private fun index(s: (Int) -> String, automations: List<Pair<String, String>>): List<SearchItem> = buildList {
    ControlMethod.entries.forEach { add(SearchItem(s(Labels.method(it)), Group.CONTROLLERS, DsR.drawable.ic_control, SearchTarget.Method(it))) }
    add(SearchItem(s(HomeR.string.card_gamepad), Group.CONTROLLERS, DsR.drawable.ic_gamepad, SearchTarget.Gamepad))
    add(SearchItem(s(R.string.devices_title), Group.CONTROLLERS, DsR.drawable.ic_devices, SearchTarget.Devices))
    add(SearchItem(s(HomeR.string.card_under_zero), Group.CONTROLLERS, DsR.drawable.ic_under_zero, SearchTarget.UnderZero))
    automations.forEach { (id, name) -> add(SearchItem(name, Group.AUTOMATIONS, DsR.drawable.ic_bolt, SearchTarget.Automation(id))) }
    add(SearchItem(s(R.string.search_new_automation), Group.AUTOMATIONS, DsR.drawable.ic_add, SearchTarget.NewAutomation))
    add(SearchItem(s(R.string.tab_control), Group.SCREENS, DsR.drawable.ic_control, SearchTarget.Control))
    add(SearchItem(s(R.string.tab_automations), Group.SCREENS, DsR.drawable.ic_bolt, SearchTarget.Automations))
    add(SearchItem(s(R.string.tab_store), Group.SCREENS, DsR.drawable.ic_store, SearchTarget.Store))
    add(SearchItem(s(R.string.tab_settings), Group.SCREENS, DsR.drawable.ic_settings, SearchTarget.Settings))
    add(SearchItem(s(R.string.mika_name), Group.SCREENS, DsR.drawable.ic_mic, SearchTarget.Mika))
    add(SearchItem(s(R.string.driving_title), Group.SCREENS, DsR.drawable.ic_directions_car, SearchTarget.Driving))
    add(SearchItem(s(R.string.rd_title), Group.SETTINGS, DsR.drawable.ic_check_circle, SearchTarget.Readiness))
    SettingsPage.entries.forEach { add(SearchItem(s(it.title), Group.SETTINGS, it.icon, SearchTarget.Page(it))) }
    QuickSetting.entries.forEach { add(SearchItem(s(it.title), Group.SETTINGS, DsR.drawable.ic_settings, setting = it)) }
}

private const val THRESHOLD = 0.6
