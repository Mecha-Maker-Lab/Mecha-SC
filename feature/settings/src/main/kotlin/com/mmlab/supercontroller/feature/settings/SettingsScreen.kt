package com.mmlab.supercontroller.feature.settings

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mmlab.supercontroller.core.domain.repo.DarkStyle
import com.mmlab.supercontroller.core.domain.repo.SettingsChange
import com.mmlab.supercontroller.core.domain.repo.ThemeMode
import com.mmlab.supercontroller.designsystem.R as DsR
import com.mmlab.supercontroller.designsystem.component.Chevron
import com.mmlab.supercontroller.designsystem.component.MechaRadio
import com.mmlab.supercontroller.designsystem.component.OzTopBar
import com.mmlab.supercontroller.designsystem.component.PillButton
import com.mmlab.supercontroller.designsystem.component.PlainItem
import com.mmlab.supercontroller.designsystem.component.RivetedCard
import com.mmlab.supercontroller.designsystem.component.SectionTitle
import com.mmlab.supercontroller.designsystem.component.SwitchRow
import com.mmlab.supercontroller.designsystem.component.filterTouchesWhenObscured
import com.mmlab.supercontroller.designsystem.format.latinString
import com.mmlab.supercontroller.designsystem.theme.Oz
import com.mmlab.supercontroller.designsystem.theme.Spacing
import com.mmlab.supercontroller.designsystem.theme.TechValueStyle
import kotlinx.coroutines.launch

/** اللغات العشر المدعومة (الوسم كما يقبله AppCompat). */
enum class AppLanguage(val tag: String, val label: String) {
    SYSTEM("", ""),
    ARABIC("ar", "العربية"),
    ENGLISH("en", "English"),
    FRENCH("fr", "Français"),
    SPANISH("es", "Español"),
    TURKISH("tr", "Türkçe"),
    URDU("ur", "اردو"),
    INDONESIAN("in", "Bahasa Indonesia"),
    PORTUGUESE("pt", "Português"),
    CHINESE("zh", "中文"),
    JAPANESE("ja", "日本語"),
}

private fun currentLanguage(): AppLanguage {
    val tag = AppCompatDelegate.getApplicationLocales().toLanguageTags().substringBefore('-').lowercase()
    return AppLanguage.entries.firstOrNull { it.tag.isNotEmpty() && (it.tag == tag || (it == AppLanguage.INDONESIAN && tag == "id")) } ?: AppLanguage.SYSTEM
}

/** صفحات الإعدادات. الصفحات الرئيسية ([main]) تظهر بطاقاتٍ، والباقي يُفتح من داخلها. */
enum class SettingsPage(val title: Int, val summary: Int? = null, val icon: Int = DsR.drawable.ic_info) {
    LOOK(R.string.st_section_look, R.string.st_look_sub, DsR.drawable.ic_palette),
    MIKA(R.string.st_section_mika, R.string.st_mika_sub, DsR.drawable.ic_mic),
    CONTROL(R.string.st_section_control, R.string.st_control_sub, DsR.drawable.ic_control),
    ACCOUNT(R.string.st_section_account, R.string.st_account_sub, DsR.drawable.ic_account),
    PRIVACY(R.string.st_section_privacy, R.string.st_privacy_sub, DsR.drawable.ic_shield_lock),
    ADVANCED(R.string.st_section_advanced, R.string.st_advanced_sub, DsR.drawable.ic_tune),
    HELP(R.string.st_section_help, R.string.st_help_sub, DsR.drawable.ic_help),
    FAQ(R.string.st_faq),
    BATTERY(R.string.st_battery),
    STORAGE(R.string.st_storage),
    ;

    companion object {
        val main = entries.filter { it.summary != null }

        fun of(name: String): SettingsPage = entries.firstOrNull { it.name == name } ?: LOOK
    }
}

/** ما تخرج إليه صفحات الإعدادات. */
data class SettingsNav(
    val onBack: () -> Unit = {},
    val onPage: (SettingsPage) -> Unit = {},
    val onStore: () -> Unit = {},
    val onPermissions: () -> Unit = {},
    val onMika: () -> Unit = {},
)

/** تبويب الإعدادات: بطاقة لكل قسم، تفتح صفحته. */
@Composable
fun SettingsRoute(onPage: (SettingsPage) -> Unit) {
    val c = Oz.colors
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(Spacing.screen),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = Spacing.contentMaxWidth).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Text(
                stringResource(R.string.st_title),
                style = MaterialTheme.typography.headlineSmall,
                color = c.ink,
                modifier = Modifier.padding(bottom = Spacing.sm).semantics { heading() },
            )
            SettingsPage.main.forEach { p ->
                RivetedCard(Modifier.fillMaxWidth(), onClick = { onPage(p) }) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                        Icon(painterResource(p.icon), null, Modifier.size(32.dp), tint = c.ink)
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(p.title), style = MaterialTheme.typography.titleMedium, color = c.ink)
                            p.summary?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall, color = c.inkMuted) }
                        }
                        Chevron()
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsPageRoute(page: SettingsPage, actions: SettingsActions, nav: SettingsNav, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snack = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(viewModel) {
        viewModel.results.collect {
            val text = when (it) {
                SettingsMessage.IMPORTED -> R.string.st_import_ok
                SettingsMessage.INVALID -> R.string.st_import_bad
                SettingsMessage.DRIVE_CLEAR_FAILED -> R.string.st_clear_drive_failed
            }
            snack.showSnackbar(context.getString(text))
        }
    }
    // ربط الحساب يحتاج النشاط (اختيار الحساب وموافقة Google)، والنتيجة رسالة قصيرة
    val connect: () -> Unit = {
        scope.launch {
            val text = when (actions.connectGoogle()) {
                ConnectOutcome.LINKED -> R.string.st_sync_linked
                ConnectOutcome.CONNECTED -> R.string.st_sync_connected
                ConnectOutcome.FAILED -> R.string.st_sync_connect_failed
                ConnectOutcome.CANCELLED -> null
            }
            text?.let { snack.showSnackbar(context.getString(it)) }
        }
    }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val text = viewModel.exportText()
            runCatching { context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) } }
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        val text = runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } }.getOrNull()
        viewModel.onEvent(SettingsEvent.Import(text.orEmpty()))
    }
    val files = FileActions(
        onExport = { exporter.launch("mecha0-settings.json") },
        onImport = { importer.launch(arrayOf("application/json", "text/plain")) },
        onConnect = connect,
    )
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) { SettingsPageScreen(page, state, viewModel::onEvent, actions, nav, files) }
        SnackbarHost(snack)
    }
}

/** ما يحتاج النشاط: ملفات النسخة وربط الحساب. */
data class FileActions(val onExport: () -> Unit = {}, val onImport: () -> Unit = {}, val onConnect: () -> Unit = {})

@Composable
fun SettingsPageScreen(
    page: SettingsPage,
    state: SettingsUiState,
    onEvent: (SettingsEvent) -> Unit,
    actions: SettingsActions,
    nav: SettingsNav,
    files: FileActions = FileActions(),
) {
    Column(Modifier.fillMaxSize()) {
        OzTopBar(stringResource(page.title), onBack = nav.onBack, backLabel = stringResource(R.string.st_back))
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.screen), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.widthIn(max = Spacing.contentMaxWidth).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                when (page) {
                    SettingsPage.LOOK -> LookPage(state, onEvent)
                    SettingsPage.MIKA -> MikaPage(state, onEvent, actions, nav)
                    SettingsPage.CONTROL -> ControlPage(state, onEvent, actions, nav)
                    SettingsPage.ACCOUNT -> AccountPage(state, onEvent, actions, nav, files)
                    SettingsPage.PRIVACY -> PrivacyPage(state, onEvent, actions)
                    SettingsPage.ADVANCED -> AdvancedPage(state, onEvent, nav, files)
                    SettingsPage.HELP -> HelpPage(state, actions, nav)
                    SettingsPage.FAQ -> FaqContent()
                    SettingsPage.BATTERY -> BatteryContent(actions)
                    SettingsPage.STORAGE -> Text(stringResource(R.string.st_storage_empty), color = Oz.colors.inkMuted)
                }
            }
        }
    }
}

@Composable
private fun LookPage(state: SettingsUiState, onEvent: (SettingsEvent) -> Unit) {
    val s = state.settings
    var language by remember { mutableStateOf(currentLanguage()) }
    RivetedCard(Modifier.fillMaxWidth()) {
        Dropdown(
            stringResource(R.string.st_language),
            AppLanguage.entries.map { it to if (it == AppLanguage.SYSTEM) stringResource(R.string.st_language_system) else it.label },
            language,
        ) {
            language = it
            val locales = if (it == AppLanguage.SYSTEM) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(it.tag)
            AppCompatDelegate.setApplicationLocales(locales)
        }
    }
    RivetedCard(Modifier.fillMaxWidth()) {
        ChoiceGroup(
            stringResource(R.string.st_theme),
            listOf(
                ThemeMode.DARK to stringResource(R.string.st_theme_dark),
                ThemeMode.LIGHT to stringResource(R.string.st_theme_light),
                ThemeMode.SYSTEM to stringResource(R.string.st_theme_system),
            ),
            s.themeMode,
        ) { onEvent(SettingsEvent.SetTheme(it)) }
        if (s.themeMode != ThemeMode.LIGHT) {
            ChoiceGroup(
                stringResource(R.string.st_dark_style),
                listOf(DarkStyle.NAVY_NIGHT to stringResource(R.string.st_dark_navy), DarkStyle.PURE_BLACK to stringResource(R.string.st_dark_pure)),
                s.darkStyle,
            ) { onEvent(SettingsEvent.SetDarkStyle(it)) }
        }
    }
    RivetedCard(Modifier.fillMaxWidth()) {
        SwitchRow(stringResource(R.string.st_contrast), s.highContrast, { onEvent(SettingsEvent.Change(SettingsChange.HighContrast(it))) })
        SwitchRow(stringResource(R.string.st_haptics), s.haptics, { onEvent(SettingsEvent.SetHaptics(it)) })
        SwitchRow(stringResource(R.string.st_ui_sounds), s.uiSounds, { onEvent(SettingsEvent.Change(SettingsChange.UiSounds(it))) })
    }
}

@Composable
private fun ControlPage(state: SettingsUiState, onEvent: (SettingsEvent) -> Unit, actions: SettingsActions, nav: SettingsNav) {
    LinkItem(DsR.drawable.ic_check_circle, stringResource(R.string.st_permissions), nav.onPermissions)
    RivetedCard(Modifier.fillMaxWidth()) {
        SwitchRow(stringResource(R.string.st_sound), state.settings.commandSound, { onEvent(SettingsEvent.SetSound(it)) })
    }
    LinkItem(DsR.drawable.ic_info, stringResource(R.string.st_notifications), actions::notificationSettings)
    LinkItem(DsR.drawable.ic_power, stringResource(R.string.st_battery)) { nav.onPage(SettingsPage.BATTERY) }
}

@Composable
private fun AccountPage(state: SettingsUiState, onEvent: (SettingsEvent) -> Unit, actions: SettingsActions, nav: SettingsNav, files: FileActions) {
    SyncCard(state.sync, onEvent, files.onConnect, actions::rate)
    LinkItem(DsR.drawable.ic_store, stringResource(R.string.st_store), nav.onStore)
}

@Composable
private fun PrivacyPage(state: SettingsUiState, onEvent: (SettingsEvent) -> Unit, actions: SettingsActions) {
    val c = Oz.colors
    var clearDialog by remember { mutableStateOf(false) }
    RivetedCard(Modifier.fillMaxWidth()) {
        SwitchRow(
            stringResource(R.string.st_diagnostics),
            state.settings.diagnostics,
            { onEvent(SettingsEvent.Change(SettingsChange.Diagnostics(it))) },
            subtitle = stringResource(R.string.st_diagnostics_sub),
        )
    }
    if (actions.adPrivacyRequired) LinkItem(DsR.drawable.ic_shield_lock, stringResource(R.string.st_privacy_ads), actions::adPrivacyChoices)
    LinkItem(DsR.drawable.ic_policy, stringResource(R.string.st_privacy), actions::privacyPolicy)
    // حماية من النقر المخفي (Tapjacking) على زر المسح
    PlainItem(Modifier.fillMaxWidth().filterTouchesWhenObscured(), onClick = { clearDialog = true }) {
        Icon(painterResource(DsR.drawable.ic_delete), null, tint = c.error)
        Spacer(Modifier.width(Spacing.md))
        Text(stringResource(R.string.st_clear), color = c.error, style = MaterialTheme.typography.bodyLarge)
    }
    if (clearDialog) ClearDialog(state.sync.enabled, onEvent) { clearDialog = false }
}

@Composable
private fun AdvancedPage(state: SettingsUiState, onEvent: (SettingsEvent) -> Unit, nav: SettingsNav, files: FileActions) {
    val s = state.settings
    val c = Oz.colors
    RivetedCard(Modifier.fillMaxWidth()) {
        val pro = { on: Boolean -> onEvent(SettingsEvent.Change(SettingsChange.ProMode(on))) }
        SwitchRow(stringResource(R.string.st_pro), s.proMode, pro, subtitle = stringResource(R.string.st_pro_sub))
    }
    if (!s.proMode) return
    RivetedCard(Modifier.fillMaxWidth()) {
        SwitchRow(
            stringResource(R.string.st_shizuku),
            s.shizuku,
            { onEvent(SettingsEvent.Change(SettingsChange.Shizuku(it))) },
            subtitle = stringResource(R.string.st_shizuku_sub),
        )
    }
    SectionTitle(stringResource(R.string.st_section_data))
    RivetedCard(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.st_backup_note), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
        FlowRow(
            Modifier.padding(top = Spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            PillButton(stringResource(R.string.st_export), files.onExport, filled = false, icon = DsR.drawable.ic_share)
            PillButton(stringResource(R.string.st_import), files.onImport, filled = false)
        }
    }
    LinkItem(DsR.drawable.ic_description, stringResource(R.string.st_storage)) { nav.onPage(SettingsPage.STORAGE) }
}

@Composable
private fun HelpPage(state: SettingsUiState, actions: SettingsActions, nav: SettingsNav) {
    var contactDialog by remember { mutableStateOf(false) }
    LinkItem(DsR.drawable.ic_help, stringResource(R.string.st_faq)) { nav.onPage(SettingsPage.FAQ) }
    LinkItem(DsR.drawable.ic_mail, stringResource(R.string.st_contact)) { contactDialog = true }
    LinkItem(DsR.drawable.ic_favorite, stringResource(R.string.st_rate), actions::rate)
    LinkItem(DsR.drawable.ic_share, stringResource(R.string.st_share), actions::share)
    LinkItem(DsR.drawable.ic_apps, stringResource(R.string.st_more_apps), actions::moreApps)
    LinkItem(DsR.drawable.ic_description, stringResource(R.string.st_licenses), actions::licenses)
    Text(
        latinString(R.string.st_version, actions.versionName),
        style = TechValueStyle,
        color = Oz.colors.inkMuted,
        modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.lg),
    )
    if (contactDialog) ContactDialog(state.hasCrashReport, actions) { contactDialog = false }
}

/** المسح خياران: من الهاتف، أو من الهاتف وDrive (الثاني فقط والمزامنة مفعّلة). */
@Composable
private fun ClearDialog(synced: Boolean, onEvent: (SettingsEvent) -> Unit, onDismiss: () -> Unit) {
    val c = Oz.colors
    val clear = { drive: Boolean ->
        onDismiss()
        onEvent(SettingsEvent.ClearData(alsoDrive = drive))
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.st_clear_title)) },
        text = { Text(stringResource(R.string.st_clear_body)) },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                TextButton({ clear(false) }, Modifier.filterTouchesWhenObscured()) { Text(stringResource(R.string.st_clear_phone), color = c.error) }
                if (synced) {
                    TextButton({ clear(true) }, Modifier.filterTouchesWhenObscured()) {
                        Text(stringResource(R.string.st_clear_phone_drive), color = c.error)
                    }
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.st_cancel)) } },
    )
}

/** الملاحظات: بريد بعنوان من الإعداد، ومعلومات الجهاز وسجل الأعطال اختياريان. */
@Composable
private fun ContactDialog(hasCrash: Boolean, actions: SettingsActions, onDismiss: () -> Unit) {
    var info by remember { mutableStateOf(true) }
    var crash by remember { mutableStateOf(hasCrash) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.st_contact)) },
        text = {
            Column {
                CheckRow(stringResource(R.string.st_attach_info), info) { info = it }
                if (hasCrash) CheckRow(stringResource(R.string.st_attach_crash), crash) { crash = it }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                actions.contact(info, crash)
                onDismiss()
            }) { Text(stringResource(R.string.st_send)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.st_cancel)) } },
    )
}

@Composable
private fun CheckRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().selectable(checked, role = Role.Checkbox) { onChange(!checked) }, verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked, null)
        Text(label, Modifier.padding(start = Spacing.sm), color = Oz.colors.ink)
    }
}

@Composable
private fun FaqContent() {
    val c = Oz.colors
    listOf(
        R.string.faq_q1 to R.string.faq_a1,
        R.string.faq_q2 to R.string.faq_a2,
        R.string.faq_q3 to R.string.faq_a3,
        R.string.faq_q4 to R.string.faq_a4,
        R.string.faq_q5 to R.string.faq_a5,
        R.string.faq_q6 to R.string.faq_a6,
    ).forEach { (q, a) ->
        RivetedCard(Modifier.fillMaxWidth()) {
            Text(stringResource(q), style = MaterialTheme.typography.titleSmall, color = c.ink)
            Text(stringResource(a), style = MaterialTheme.typography.bodyMedium, color = c.inkMuted)
        }
    }
}

/** دليل البطارية لكل شركة: نُبرز شركة هذا الهاتف أولًا. */
@Composable
private fun BatteryContent(actions: SettingsActions) {
    val c = Oz.colors
    val maker = Build.MANUFACTURER.lowercase()
    val guides = listOf(
        "samsung" to R.string.bat_samsung,
        "xiaomi" to R.string.bat_xiaomi,
        "huawei" to R.string.bat_huawei,
        "oppo" to R.string.bat_oppo,
        "vivo" to R.string.bat_vivo,
        "oneplus" to R.string.bat_oneplus,
        "google" to R.string.bat_pixel,
    ).sortedByDescending { maker.contains(it.first) || (it.first == "xiaomi" && (maker.contains("redmi") || maker.contains("poco"))) }
    Text(stringResource(R.string.bat_intro), color = c.ink)
    PillButton(stringResource(R.string.bat_open), actions::batteryOptimizationSettings, icon = DsR.drawable.ic_open_in_new)
    guides.forEach { (brand, text) ->
        RivetedCard(Modifier.fillMaxWidth()) {
            Text(brand.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleSmall, color = c.ink)
            Text(stringResource(text), style = MaterialTheme.typography.bodyMedium, color = c.inkMuted)
        }
    }
}

@Composable
internal fun <T> ChoiceGroup(title: String, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    Text(title, style = MaterialTheme.typography.titleSmall, color = Oz.colors.ink, modifier = Modifier.padding(top = Spacing.sm))
    Column(Modifier.selectableGroup()) {
        options.forEach { (value, label) ->
            Row(
                Modifier.fillMaxWidth().selectable(selected = value == selected, role = Role.RadioButton, onClick = {
                    onSelect(value)
                }).padding(vertical = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MechaRadio(value == selected)
                Text(label, Modifier.padding(start = Spacing.sm), color = Oz.colors.ink)
            }
        }
    }
}

/** قائمة منسدلة: تعرض المختار وتفتح الباقي عند اللمس. */
@Composable
internal fun <T> Dropdown(title: String, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    val c = Oz.colors
    var open by remember { mutableStateOf(false) }
    Text(title, style = MaterialTheme.typography.titleSmall, color = c.ink)
    Box(Modifier.padding(top = Spacing.xs)) {
        PlainItem(Modifier.fillMaxWidth(), onClick = { open = true }) {
            val shown = options.firstOrNull { it.first == selected }?.second.orEmpty()
            Text(shown, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = c.ink)
            Icon(painterResource(DsR.drawable.ic_chevron), null, Modifier.size(20.dp).rotate(DOWN), tint = c.inkMuted)
        }
        DropdownMenu(open, { open = false }, containerColor = c.surface) {
            options.forEach { (value, label) ->
                DropdownMenuItem(
                    text = { Text(label, color = c.ink) },
                    onClick = {
                        open = false
                        onSelect(value)
                    },
                    trailingIcon = { if (value == selected) Icon(painterResource(DsR.drawable.ic_check_circle), null, tint = c.accent) },
                )
            }
        }
    }
}

private const val DOWN = 90f

@Composable
internal fun LinkItem(icon: Int, label: String, onClick: () -> Unit) {
    PlainItem(Modifier.fillMaxWidth(), onClick = onClick) {
        Icon(painterResource(icon), null, tint = Oz.colors.ink)
        Spacer(Modifier.width(Spacing.md))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = Oz.colors.ink, modifier = Modifier.weight(1f))
        Chevron()
    }
}
