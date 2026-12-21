package com.mmlab.supercontroller.feature.settings

import android.os.Build
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.core.os.LocaleListCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mmlab.supercontroller.core.domain.repo.DarkStyle
import com.mmlab.supercontroller.core.domain.repo.SettingsChange
import com.mmlab.supercontroller.core.domain.repo.ThemeMode
import com.mmlab.supercontroller.designsystem.R as DsR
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

/** صفحات الإعدادات الفرعية. */
private enum class Page { MAIN, FAQ, BATTERY, STORAGE }

@Composable
fun SettingsRoute(actions: SettingsActions, onStore: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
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
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            SettingsScreen(
                state,
                viewModel::onEvent,
                actions,
                onStore,
                onExport = { exporter.launch("supercontroller-settings.json") },
                onImport = { importer.launch(arrayOf("application/json", "text/plain")) },
                onConnect = connect,
            )
        }
        SnackbarHost(snack)
    }
}

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onEvent: (SettingsEvent) -> Unit,
    actions: SettingsActions,
    onStore: () -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onConnect: () -> Unit = {},
) {
    var page by rememberSaveable { mutableStateOf(Page.MAIN) }
    BackHandler(enabled = page != Page.MAIN) { page = Page.MAIN }
    when (page) {
        Page.MAIN -> MainPage(state, onEvent, actions, PageCallbacks(onStore, onExport, onImport, onConnect)) { page = it }

        Page.FAQ -> SubPage(R.string.st_faq, { page = Page.MAIN }) { FaqContent() }

        Page.BATTERY -> SubPage(R.string.st_battery, { page = Page.MAIN }) { BatteryContent(actions) }

        Page.STORAGE -> SubPage(R.string.st_storage, { page = Page.MAIN }) {
            Text(stringResource(R.string.st_storage_empty), color = Oz.colors.inkMuted)
        }
    }
}

@Composable
private fun SubPage(title: Int, onBack: () -> Unit, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        OzTopBar(stringResource(title), onBack = onBack, backLabel = stringResource(R.string.st_back))
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.screen), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            content()
        }
    }
}

@Composable
private fun MainPage(state: SettingsUiState, onEvent: (SettingsEvent) -> Unit, actions: SettingsActions, cb: PageCallbacks, open: (Page) -> Unit) {
    val c = Oz.colors
    val s = state.settings
    var clearDialog by remember { mutableStateOf(false) }
    var contactDialog by remember { mutableStateOf(false) }
    var language by remember { mutableStateOf(currentLanguage()) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.screen), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = Spacing.contentMaxWidth).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            SectionTitle(stringResource(R.string.st_section_look))
            RivetedCard(Modifier.fillMaxWidth()) {
                ChoiceGroup(
                    stringResource(R.string.st_language),
                    AppLanguage.entries.map { it to if (it == AppLanguage.SYSTEM) stringResource(R.string.st_language_system) else it.label },
                    language,
                ) {
                    language = it
                    AppCompatDelegate.setApplicationLocales(
                        if (it == AppLanguage.SYSTEM) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(it.tag),
                    )
                }
                ChoiceGroup(
                    stringResource(R.string.st_theme),
                    listOf(
                        ThemeMode.SYSTEM to stringResource(R.string.st_theme_system),
                        ThemeMode.LIGHT to stringResource(R.string.st_theme_light),
                        ThemeMode.DARK to stringResource(R.string.st_theme_dark),
                    ),
                    s.themeMode,
                ) { onEvent(SettingsEvent.SetTheme(it)) }
                ChoiceGroup(
                    stringResource(R.string.st_dark_style),
                    listOf(DarkStyle.NAVY_NIGHT to stringResource(R.string.st_dark_navy), DarkStyle.PURE_BLACK to stringResource(R.string.st_dark_pure)),
                    s.darkStyle,
                ) { onEvent(SettingsEvent.SetDarkStyle(it)) }
                SwitchRow(stringResource(R.string.st_contrast), s.highContrast, { onEvent(SettingsEvent.Change(SettingsChange.HighContrast(it))) })
                SwitchRow(stringResource(R.string.st_haptics), s.haptics, { onEvent(SettingsEvent.SetHaptics(it)) })
                SwitchRow(stringResource(R.string.st_sound), s.commandSound, { onEvent(SettingsEvent.SetSound(it)) })
            }

            SectionTitle(stringResource(R.string.st_section_privacy))
            RivetedCard(Modifier.fillMaxWidth()) {
                SwitchRow(
                    stringResource(R.string.st_diagnostics),
                    s.diagnostics,
                    { onEvent(SettingsEvent.Change(SettingsChange.Diagnostics(it))) },
                    subtitle = stringResource(R.string.st_diagnostics_sub),
                )
                if (actions.adPrivacyRequired) LinkItem(DsR.drawable.ic_shield_lock, stringResource(R.string.st_privacy_ads), actions::adPrivacyChoices)
            }

            SectionTitle(stringResource(R.string.st_section_store))
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                LinkItem(DsR.drawable.ic_ads_click, stringResource(R.string.st_store), cb.onStore)
            }

            SectionTitle(stringResource(R.string.st_section_data))
            RivetedCard(Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.st_backup_note), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
                FlowRow(
                    Modifier.padding(top = Spacing.sm),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    PillButton(stringResource(R.string.st_export), cb.onExport, filled = false, icon = DsR.drawable.ic_share)
                    PillButton(stringResource(R.string.st_import), cb.onImport, filled = false)
                }
            }

            SectionTitle(stringResource(R.string.st_section_sync))
            SyncCard(state.sync, onEvent, cb.onConnect, actions::rate)

            SectionTitle(stringResource(R.string.st_section_advanced))
            RivetedCard(Modifier.fillMaxWidth()) {
                SwitchRow(
                    stringResource(R.string.st_shizuku),
                    s.shizuku,
                    { onEvent(SettingsEvent.Change(SettingsChange.Shizuku(it))) },
                    subtitle = stringResource(R.string.st_shizuku_sub),
                )
            }
            // طرق استدعاء ميكا: الفقاعة العائمة ودور المساعد الافتراضي
            RivetedCard(Modifier.fillMaxWidth()) {
                SwitchRow(
                    stringResource(R.string.st_mika_bubble),
                    s.mikaBubble,
                    { on ->
                        onEvent(SettingsEvent.Change(SettingsChange.MikaBubble(on)))
                        if (on && !actions.bubbleReady()) actions.overlaySettings()
                    },
                    subtitle = stringResource(R.string.st_mika_bubble_sub),
                )
            }
            LinkItem(DsR.drawable.ic_info, stringResource(R.string.st_mika_assistant), actions::assistantSettings)
            WakeWordCard(state, onEvent)
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                LinkItem(DsR.drawable.ic_info, stringResource(R.string.st_battery)) { open(Page.BATTERY) }
                LinkItem(DsR.drawable.ic_description, stringResource(R.string.st_storage)) { open(Page.STORAGE) }
                LinkItem(DsR.drawable.ic_info, stringResource(R.string.st_notifications), actions::notificationSettings)
            }

            SectionTitle(stringResource(R.string.st_section_about))
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                LinkItem(DsR.drawable.ic_info, stringResource(R.string.st_faq)) { open(Page.FAQ) }
                LinkItem(DsR.drawable.ic_mail, stringResource(R.string.st_contact)) { contactDialog = true }
                LinkItem(DsR.drawable.ic_check_circle, stringResource(R.string.st_rate), actions::rate)
                LinkItem(DsR.drawable.ic_share, stringResource(R.string.st_share), actions::share)
                LinkItem(DsR.drawable.ic_apps, stringResource(R.string.st_more_apps), actions::moreApps)
                LinkItem(DsR.drawable.ic_description, stringResource(R.string.st_licenses), actions::licenses)
                LinkItem(DsR.drawable.ic_policy, stringResource(R.string.st_privacy), actions::privacyPolicy)
                // حماية من النقر المخفي (Tapjacking) على زر المسح
                PlainItem(Modifier.fillMaxWidth().filterTouchesWhenObscured(), onClick = { clearDialog = true }) {
                    Icon(painterResource(DsR.drawable.ic_delete), null, tint = c.error)
                    Spacer(Modifier.width(Spacing.md))
                    Text(stringResource(R.string.st_clear), color = c.error, style = MaterialTheme.typography.bodyLarge)
                }
            }
            Text(
                latinString(R.string.st_version, actions.versionName),
                style = TechValueStyle,
                color = c.inkMuted,
                modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.lg),
            )
        }
    }
    if (clearDialog) {
        AlertDialog(
            onDismissRequest = { clearDialog = false },
            title = { Text(stringResource(R.string.st_clear_title)) },
            text = { Text(stringResource(R.string.st_clear_body)) },
            confirmButton = {
                // خياران: من الهاتف، أو من الهاتف وDrive (الثاني فقط والمزامنة مفعّلة)
                Column(horizontalAlignment = Alignment.End) {
                    TextButton(onClick = {
                        clearDialog = false
                        onEvent(SettingsEvent.ClearData(alsoDrive = false))
                    }, modifier = Modifier.filterTouchesWhenObscured()) { Text(stringResource(R.string.st_clear_phone), color = c.error) }
                    if (state.sync.enabled) {
                        TextButton(onClick = {
                            clearDialog = false
                            onEvent(SettingsEvent.ClearData(alsoDrive = true))
                        }, modifier = Modifier.filterTouchesWhenObscured()) { Text(stringResource(R.string.st_clear_phone_drive), color = c.error) }
                    }
                }
            },
            dismissButton = { TextButton(onClick = { clearDialog = false }) { Text(stringResource(R.string.st_cancel)) } },
        )
    }
    if (contactDialog) ContactDialog(state.hasCrashReport, actions) { contactDialog = false }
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
                RadioButton(selected = value == selected, onClick = null)
                Text(label, Modifier.padding(start = Spacing.sm), color = Oz.colors.ink)
            }
        }
    }
}

@Composable
private fun LinkItem(icon: Int, label: String, onClick: () -> Unit) {
    PlainItem(Modifier.fillMaxWidth(), onClick = onClick) {
        Icon(painterResource(icon), null, tint = Oz.colors.ink)
        Spacer(Modifier.width(Spacing.md))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = Oz.colors.ink)
    }
}

/** إجراءات الصفحة الرئيسية مجمّعة (تبقي توقيع الدالة قصيرًا). */
private data class PageCallbacks(val onStore: () -> Unit, val onExport: () -> Unit, val onImport: () -> Unit, val onConnect: () -> Unit)
