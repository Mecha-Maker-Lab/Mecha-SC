package com.mmlab.mechasm.feature.settings

import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mmlab.mechasm.core.control.Labels
import com.mmlab.mechasm.core.domain.control.ControlMethod
import com.mmlab.mechasm.core.domain.repo.DarkStyle
import com.mmlab.mechasm.core.domain.repo.SettingsChange
import com.mmlab.mechasm.core.domain.repo.ThemeMode
import com.mmlab.mechasm.designsystem.R as DsR
import com.mmlab.mechasm.designsystem.component.Chevron
import com.mmlab.mechasm.designsystem.component.MechaRadio
import com.mmlab.mechasm.designsystem.component.OzTopBar
import com.mmlab.mechasm.designsystem.component.PillButton
import com.mmlab.mechasm.designsystem.component.PlainItem
import com.mmlab.mechasm.designsystem.component.PlateCard
import com.mmlab.mechasm.designsystem.component.PowerLed
import com.mmlab.mechasm.designsystem.component.SectionTitle
import com.mmlab.mechasm.designsystem.component.SwitchRow
import com.mmlab.mechasm.designsystem.component.filterTouchesWhenObscured
import com.mmlab.mechasm.designsystem.format.latinString
import com.mmlab.mechasm.designsystem.theme.Oz
import com.mmlab.mechasm.designsystem.theme.Spacing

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
    HELP(R.string.st_section_help, R.string.st_help_sub, DsR.drawable.ic_help),
    PRIVACY(R.string.st_section_privacy, R.string.st_privacy_sub, DsR.drawable.ic_shield_lock),
    FAQ(R.string.st_faq),
    BATTERY(R.string.st_battery),
    ;

    companion object {
        val main = entries.filter { it.summary != null }

        fun of(name: String): SettingsPage = entries.firstOrNull { it.name == name } ?: LOOK
    }
}

/** ما تخرج إليه الإعدادات. */
data class SettingsNav(
    val onBack: () -> Unit = {},
    val onPage: (SettingsPage) -> Unit = {},
    val onMethod: (ControlMethod) -> Unit = {},
    val onPermissions: () -> Unit = {},
)

@Composable
fun SettingsRoute(nav: SettingsNav, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    SettingsScreen(state.settings.enabledMethods, nav)
}

/** تبويب الإعدادات: طرق التحكم أولًا لأنها أهم ما فيها، ثم بطاقة لكل قسم. */
@Composable
fun SettingsScreen(methods: Set<ControlMethod>, nav: SettingsNav) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(Spacing.screen),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = Spacing.contentMaxWidth).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Text(
                stringResource(R.string.st_title),
                style = MaterialTheme.typography.headlineMedium,
                color = Oz.colors.ink,
                modifier = Modifier.semantics { heading() },
            )
            SectionTitle(stringResource(R.string.st_section_methods))
            ControlMethod.entries.forEach { m ->
                val on = m in methods
                Entry(Labels.methodIcon(m), stringResource(Labels.method(m)), stringResource(if (on) R.string.st_on else R.string.st_off), {
                    nav.onMethod(m)
                }) {
                    PowerLed(on)
                }
            }
            SectionTitle(stringResource(R.string.st_section_app))
            Entry(DsR.drawable.ic_check_circle, stringResource(R.string.st_permissions), stringResource(R.string.st_permissions_sub), nav.onPermissions)
            SettingsPage.main.forEach { p -> Entry(p.icon, stringResource(p.title), p.summary?.let { stringResource(it) }.orEmpty(), { nav.onPage(p) }) }
        }
    }
}

@Composable
private fun Entry(icon: Int, title: String, summary: String, onClick: () -> Unit, extra: @Composable () -> Unit = {}) {
    val c = Oz.colors
    PlateCard(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Icon(painterResource(icon), null, Modifier.size(32.dp), tint = c.ink)
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = c.ink)
                Text(summary, style = MaterialTheme.typography.bodyMedium, color = c.inkMuted)
            }
            extra()
            Chevron()
        }
    }
}

@Composable
fun SettingsPageRoute(page: SettingsPage, actions: SettingsActions, nav: SettingsNav, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    SettingsPageScreen(page, state, viewModel::onEvent, actions, nav)
}

@Composable
fun SettingsPageScreen(page: SettingsPage, state: SettingsUiState, onEvent: (SettingsEvent) -> Unit, actions: SettingsActions, nav: SettingsNav) {
    Column(Modifier.fillMaxSize()) {
        OzTopBar(stringResource(page.title), onBack = nav.onBack, backLabel = stringResource(R.string.st_back))
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.screen), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.widthIn(max = Spacing.contentMaxWidth).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                when (page) {
                    SettingsPage.LOOK -> LookPage(state) { onEvent(SettingsEvent.Change(it)) }
                    SettingsPage.HELP -> HelpPage(state, actions, nav)
                    SettingsPage.PRIVACY -> PrivacyPage(state, onEvent, actions)
                    SettingsPage.FAQ -> FaqContent()
                    SettingsPage.BATTERY -> BatteryContent(actions)
                }
            }
        }
    }
}

@Composable
private fun LookPage(state: SettingsUiState, onChange: (SettingsChange) -> Unit) {
    val s = state.settings
    var language by remember { mutableStateOf(currentLanguage()) }
    PlateCard(Modifier.fillMaxWidth()) {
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
    PlateCard(Modifier.fillMaxWidth()) {
        ChoiceGroup(
            stringResource(R.string.st_theme),
            listOf(
                ThemeMode.DARK to stringResource(R.string.st_theme_dark),
                ThemeMode.LIGHT to stringResource(R.string.st_theme_light),
                ThemeMode.SYSTEM to stringResource(R.string.st_theme_system),
            ),
            s.themeMode,
        ) { onChange(SettingsChange.Theme(it)) }
        if (s.themeMode != ThemeMode.LIGHT) {
            ChoiceGroup(
                stringResource(R.string.st_dark_style),
                listOf(DarkStyle.NAVY_NIGHT to stringResource(R.string.st_dark_navy), DarkStyle.PURE_BLACK to stringResource(R.string.st_dark_pure)),
                s.darkStyle,
            ) { onChange(SettingsChange.Dark(it)) }
        }
    }
    PlateCard(Modifier.fillMaxWidth()) {
        SwitchRow(stringResource(R.string.st_contrast), s.highContrast, { onChange(SettingsChange.HighContrast(it)) })
        SwitchRow(stringResource(R.string.st_haptics), s.haptics, { onChange(SettingsChange.Haptics(it)) })
        SwitchRow(stringResource(R.string.st_ui_sounds), s.uiSounds, { onChange(SettingsChange.UiSounds(it)) })
    }
}

@Composable
private fun PrivacyPage(state: SettingsUiState, onEvent: (SettingsEvent) -> Unit, actions: SettingsActions) {
    val c = Oz.colors
    var clearDialog by remember { mutableStateOf(false) }
    PlateCard(Modifier.fillMaxWidth()) {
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
    if (clearDialog) ClearDialog(onEvent) { clearDialog = false }
}

@Composable
private fun HelpPage(state: SettingsUiState, actions: SettingsActions, nav: SettingsNav) {
    var contactDialog by remember { mutableStateOf(false) }
    LinkItem(DsR.drawable.ic_help, stringResource(R.string.st_faq)) { nav.onPage(SettingsPage.FAQ) }
    LinkItem(DsR.drawable.ic_power, stringResource(R.string.st_battery)) { nav.onPage(SettingsPage.BATTERY) }
    LinkItem(DsR.drawable.ic_mail, stringResource(R.string.st_contact)) { contactDialog = true }
    LinkItem(DsR.drawable.ic_favorite, stringResource(R.string.st_rate), actions::rate)
    LinkItem(DsR.drawable.ic_share, stringResource(R.string.st_share), actions::share)
    LinkItem(DsR.drawable.ic_apps, stringResource(R.string.st_more_apps), actions::moreApps)
    LinkItem(DsR.drawable.ic_description, stringResource(R.string.st_licenses), actions::licenses)
    Text(
        latinString(R.string.st_version, actions.versionName),
        style = MaterialTheme.typography.bodySmall,
        color = Oz.colors.inkMuted,
        modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.lg),
    )
    if (contactDialog) ContactDialog(state.hasCrashReport, actions) { contactDialog = false }
}

@Composable
private fun ClearDialog(onEvent: (SettingsEvent) -> Unit, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.st_clear_title)) },
    text = { Text(stringResource(R.string.st_clear_body)) },
    confirmButton = {
        TextButton({
            onDismiss()
            onEvent(SettingsEvent.ClearData)
        }, Modifier.filterTouchesWhenObscured()) { Text(stringResource(R.string.st_clear), color = Oz.colors.error) }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.st_cancel)) } },
)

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
    ).forEach { (q, a) ->
        PlateCard(Modifier.fillMaxWidth()) {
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
        PlateCard(Modifier.fillMaxWidth()) {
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
