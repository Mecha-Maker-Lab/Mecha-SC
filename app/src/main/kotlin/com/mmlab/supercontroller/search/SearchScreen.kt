package com.mmlab.supercontroller.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.mmlab.supercontroller.R
import com.mmlab.supercontroller.core.domain.automation.AutomationRepository
import com.mmlab.supercontroller.core.domain.control.ControlMethod
import com.mmlab.supercontroller.core.domain.text.Fuzzy
import com.mmlab.supercontroller.designsystem.R as DsR
import com.mmlab.supercontroller.designsystem.component.OzTopBar
import com.mmlab.supercontroller.designsystem.component.PlainItem
import com.mmlab.supercontroller.designsystem.theme.Oz
import com.mmlab.supercontroller.designsystem.theme.Spacing
import com.mmlab.supercontroller.feature.home.Labels
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn

/** وجهة نتيجة بحث. */
sealed interface SearchTarget {
    data object Control : SearchTarget
    data object Automations : SearchTarget
    data object Store : SearchTarget
    data object Settings : SearchTarget
    data object Readiness : SearchTarget
    data object Devices : SearchTarget
    data object Driving : SearchTarget
    data object NewAutomation : SearchTarget
    data class Method(val method: ControlMethod) : SearchTarget
    data class Automation(val id: String) : SearchTarget
}

/** نتيجة: عنوان مقروء + أيقونة + وجهة. */
data class SearchItem(val title: String, val icon: Int, val target: SearchTarget)

@HiltViewModel
class SearchViewModel @Inject constructor(repo: AutomationRepository) : ViewModel() {
    val uiState = repo.automations.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), emptyList())

    private companion object {
        const val STOP_TIMEOUT = 5_000L
    }
}

/**
 * البحث الشامل: الشاشات والإعدادات وطرق التحكم والأتمتات، بمطابقة تقريبية تتسامح مع الأخطاء
 * وتوحّد العربية (الهمزات والتاء المربوطة والتشكيل).
 */
@Composable
fun SearchRoute(onBack: () -> Unit, onOpen: (SearchTarget) -> Unit, viewModel: SearchViewModel = hiltViewModel()) {
    val res = LocalResources.current
    val automations by viewModel.uiState.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val all = remember(automations, res) {
        val s = { id: Int -> res.getString(id) }
        listOf(
            SearchItem(s(R.string.tab_control), DsR.drawable.ic_control, SearchTarget.Control),
            SearchItem(s(R.string.tab_automations), DsR.drawable.ic_bolt, SearchTarget.Automations),
            SearchItem(s(R.string.tab_store), DsR.drawable.ic_store, SearchTarget.Store),
            SearchItem(s(R.string.tab_settings), DsR.drawable.ic_settings, SearchTarget.Settings),
            SearchItem(s(R.string.rd_title), DsR.drawable.ic_check_circle, SearchTarget.Readiness),
            SearchItem(s(R.string.devices_title), DsR.drawable.ic_devices, SearchTarget.Devices),
            SearchItem(s(R.string.driving_title), DsR.drawable.ic_directions_car, SearchTarget.Driving),
            SearchItem(s(R.string.search_new_automation), DsR.drawable.ic_bolt, SearchTarget.NewAutomation),
        ) + ControlMethod.entries.map { SearchItem(s(Labels.method(it)), DsR.drawable.ic_tune, SearchTarget.Method(it)) } +
            automations.map { SearchItem(it.name, DsR.drawable.ic_bolt, SearchTarget.Automation(it.id)) }
    }
    val results = remember(query, all) { if (query.isBlank()) all.take(DEFAULT_COUNT) else Fuzzy.search(query, all, THRESHOLD) { it.title } }
    val c = Oz.colors
    Column(Modifier.fillMaxSize()) {
        OzTopBar(stringResource(R.string.search_title), onBack = onBack)
        OutlinedTextField(
            query,
            { query = it },
            Modifier.fillMaxWidth().padding(Spacing.screen).focusRequester(focus),
            singleLine = true,
            leadingIcon = { Icon(painterResource(DsR.drawable.ic_search), null) },
            placeholder = { Text(stringResource(R.string.search_hint)) },
        )
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            if (results.isEmpty()) {
                item { Text(stringResource(R.string.search_empty), color = c.inkMuted, modifier = Modifier.padding(Spacing.screen)) }
            }
            items(results, key = { it.target.toString() + it.title }) { r ->
                PlainItem(Modifier.widthIn(max = Spacing.contentMaxWidth).fillMaxWidth(), onClick = { onOpen(r.target) }) {
                    Icon(painterResource(r.icon), null, tint = c.accent)
                    Text(r.title, style = MaterialTheme.typography.bodyLarge, color = c.ink, modifier = Modifier.padding(start = Spacing.md))
                }
            }
        }
    }
}

private const val THRESHOLD = 0.6
private const val DEFAULT_COUNT = 8
