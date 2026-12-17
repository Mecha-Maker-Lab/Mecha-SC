package com.mmlab.oztok.feature.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.core.os.LocaleListCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mmlab.oztok.core.control.PairedDevice
import com.mmlab.oztok.core.domain.control.ControlAction
import com.mmlab.oztok.core.domain.repo.DarkStyle
import com.mmlab.oztok.core.domain.repo.ThemeMode
import com.mmlab.oztok.designsystem.R as DsR
import com.mmlab.oztok.designsystem.component.OzTopBar
import com.mmlab.oztok.designsystem.component.PillButton
import com.mmlab.oztok.designsystem.component.PlainItem
import com.mmlab.oztok.designsystem.component.RivetedCard
import com.mmlab.oztok.designsystem.component.SectionTitle
import com.mmlab.oztok.designsystem.component.SwitchRow
import com.mmlab.oztok.designsystem.component.filterTouchesWhenObscured
import com.mmlab.oztok.designsystem.theme.Oz
import com.mmlab.oztok.designsystem.theme.Spacing
import com.mmlab.oztok.designsystem.theme.TechValueStyle

@Composable
fun SettingsRoute(onBack: () -> Unit, actions: SettingsActions, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    SettingsScreen(state, viewModel::onEvent, onBack, actions)
}

private enum class AppLanguage(val tag: String) { SYSTEM(""), ARABIC("ar"), ENGLISH("en") }

private fun currentLanguage(): AppLanguage {
    val tag = AppCompatDelegate.getApplicationLocales().get(0)?.language
    return AppLanguage.entries.firstOrNull { it.tag.isNotEmpty() && it.tag == tag } ?: AppLanguage.SYSTEM
}

/** الإعدادات: التحكم من السيارة، المظهر واللغة، الاشتراك، وعناصر "حول" الثابتة في كل تطبيقات MMLab. */
@Composable
fun SettingsScreen(state: SettingsUiState, onEvent: (SettingsEvent) -> Unit, onBack: () -> Unit, actions: SettingsActions) {
    val c = Oz.colors
    var carDialog by rememberSaveable { mutableStateOf(false) }
    var clearDialog by rememberSaveable { mutableStateOf(false) }
    var contactDialog by rememberSaveable { mutableStateOf(false) }
    val s = state.settings

    Column(Modifier.fillMaxSize().background(c.background)) {
        OzTopBar(stringResource(R.string.st_title), onBack = onBack, backLabel = stringResource(R.string.st_back))
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.md).widthIn(max = 640.dp()),
        ) {
            SectionTitle(stringResource(R.string.st_section_control))
            RivetedCard(Modifier.fillMaxWidth()) {
                SwitchRow(
                    stringResource(R.string.st_enabled),
                    s.enabled,
                    { onEvent(SettingsEvent.SetEnabled(it)) },
                    subtitle = stringResource(R.string.st_enabled_sub),
                )
                ValueRow(
                    stringResource(R.string.st_car),
                    s.carDeviceName ?: stringResource(R.string.st_car_none),
                    stringResource(R.string.st_car_change),
                ) {
                    onEvent(SettingsEvent.RefreshDevices)
                    carDialog = true
                }
                SwitchRow(
                    stringResource(R.string.st_reverse),
                    s.reversed,
                    { onEvent(SettingsEvent.SetReversed(it)) },
                    subtitle = stringResource(R.string.st_reverse_sub),
                )
            }
            Spacer(Modifier.padding(Spacing.sm))
            ButtonTestCard(state, onEvent)

            SectionTitle(stringResource(R.string.st_section_look))
            RivetedCard(Modifier.fillMaxWidth()) {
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
                    listOf(
                        DarkStyle.PURE_BLACK to stringResource(R.string.st_dark_pure),
                        DarkStyle.SOFT_BLACK to stringResource(R.string.st_dark_soft),
                    ),
                    s.darkStyle,
                ) { onEvent(SettingsEvent.SetDarkStyle(it)) }
                var language by remember { mutableStateOf(currentLanguage()) }
                ChoiceGroup(
                    stringResource(R.string.st_language),
                    listOf(
                        AppLanguage.SYSTEM to stringResource(R.string.st_language_system),
                        AppLanguage.ARABIC to stringResource(R.string.st_language_ar),
                        AppLanguage.ENGLISH to stringResource(R.string.st_language_en),
                    ),
                    language,
                ) {
                    language = it
                    AppCompatDelegate.setApplicationLocales(
                        if (it == AppLanguage.SYSTEM) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(it.tag),
                    )
                }
            }

            SectionTitle(stringResource(R.string.st_section_account))
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                LinkItem(DsR.drawable.ic_storefront, stringResource(R.string.st_manage_sub), actions::manageSubscription)
                LinkItem(DsR.drawable.ic_restart_alt, stringResource(R.string.st_restore)) { onEvent(SettingsEvent.Restore) }
            }

            SectionTitle(stringResource(R.string.st_section_about))
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                LinkItem(DsR.drawable.ic_mail, stringResource(R.string.st_contact)) {
                    if (state.hasCrashReport) contactDialog = true else actions.contact(false)
                }
                LinkItem(DsR.drawable.ic_share, stringResource(R.string.st_share), actions::share)
                LinkItem(DsR.drawable.ic_apps, stringResource(R.string.st_more_apps), actions::moreApps)
                LinkItem(DsR.drawable.ic_description, stringResource(R.string.st_licenses), actions::licenses)
                LinkItem(DsR.drawable.ic_policy, stringResource(R.string.st_privacy), actions::privacyPolicy)
                if (actions.adPrivacyRequired) {
                    LinkItem(DsR.drawable.ic_shield_lock, stringResource(R.string.st_privacy_ads), actions::adPrivacyChoices)
                }
                // حماية من النقر المخفي (Tapjacking) على زر المسح
                PlainItem(Modifier.fillMaxWidth().filterTouchesWhenObscured(), onClick = { clearDialog = true }) {
                    Icon(painterResource(DsR.drawable.ic_delete), null, tint = c.error)
                    Spacer(Modifier.width(Spacing.md))
                    Text(stringResource(R.string.st_clear), color = c.error, style = MaterialTheme.typography.bodyLarge)
                }
            }
            Text(
                stringResource(R.string.st_version, actions.versionName),
                style = TechValueStyle,
                color = c.inkMuted,
                modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.lg),
            )
        }
    }

    if (carDialog) {
        CarDialog(state.devices, state.bluetoothPermission, s.carDeviceAddress, onEvent) { carDialog = false }
    }
    if (clearDialog) {
        AlertDialog(
            onDismissRequest = { clearDialog = false },
            title = { Text(stringResource(R.string.st_clear_title)) },
            text = { Text(stringResource(R.string.st_clear_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        clearDialog = false
                        onEvent(SettingsEvent.ClearData)
                    },
                    modifier = Modifier.filterTouchesWhenObscured(),
                ) { Text(stringResource(R.string.st_clear_confirm), color = c.error) }
            },
            dismissButton = { TextButton(onClick = { clearDialog = false }) { Text(stringResource(R.string.st_cancel)) } },
            containerColor = c.surface,
        )
    }
    if (contactDialog) {
        var attach by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { contactDialog = false },
            title = { Text(stringResource(R.string.st_contact)) },
            text = {
                Row(
                    Modifier.fillMaxWidth().selectable(attach, role = Role.Checkbox) { attach = !attach },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(attach, null, colors = CheckboxDefaults.colors(checkedColor = c.accent))
                    Spacer(Modifier.width(Spacing.sm))
                    Text(stringResource(R.string.st_contact_attach))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    contactDialog = false
                    actions.contact(attach)
                }) { Text(stringResource(R.string.st_contact_send)) }
            },
            dismissButton = { TextButton(onClick = { contactDialog = false }) { Text(stringResource(R.string.st_cancel)) } },
            containerColor = c.surface,
        )
    }
}

private fun Int.dp() = androidx.compose.ui.unit.Dp(this.toFloat())

@Composable
private fun ValueRow(title: String, value: String, actionLabel: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(false, role = Role.Button, onClick = onClick).padding(vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = Oz.colors.ink)
            Text(value, style = MaterialTheme.typography.bodySmall, color = Oz.colors.inkMuted)
        }
        Text(actionLabel, style = MaterialTheme.typography.labelLarge, color = Oz.colors.accent)
    }
}

@Composable
private fun <T> ChoiceGroup(title: String, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    val c = Oz.colors
    Text(title, style = MaterialTheme.typography.titleSmall, color = c.ink, modifier = Modifier.padding(top = Spacing.sm))
    Column(Modifier.selectableGroup()) {
        options.forEach { (value, label) ->
            Row(
                Modifier.fillMaxWidth().selectable(value == selected, role = Role.RadioButton) { onSelect(value) }
                    .padding(vertical = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(value == selected, null, colors = RadioButtonDefaults.colors(selectedColor = c.accent))
                Spacer(Modifier.width(Spacing.sm))
                Text(label, style = MaterialTheme.typography.bodyLarge, color = c.ink)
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

@Composable
private fun ButtonTestCard(state: SettingsUiState, onEvent: (SettingsEvent) -> Unit) {
    val c = Oz.colors
    RivetedCard(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.st_test), style = MaterialTheme.typography.titleMedium, color = c.ink)
        if (state.testing) {
            Text(stringResource(R.string.st_test_hint), style = MaterialTheme.typography.bodyMedium, color = c.inkMuted)
            Column(Modifier.padding(vertical = Spacing.sm).semantics { liveRegion = LiveRegionMode.Polite }) {
                val last = state.lastTest
                if (last == null) {
                    Text(stringResource(R.string.st_test_waiting), color = c.inkMuted)
                } else {
                    Text(stringResource(R.string.st_test_key, last.keyName), style = TechValueStyle, color = c.ink)
                    Text(stringResource(R.string.st_test_action, actionLabel(last.action)), color = c.accent, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        PillButton(
            stringResource(if (state.testing) R.string.st_test_stop else R.string.st_test_start),
            { onEvent(SettingsEvent.SetTesting(!state.testing)) },
            Modifier.padding(top = Spacing.sm),
            filled = !state.testing,
        )
    }
}

@Composable
private fun actionLabel(action: ControlAction?): String = stringResource(
    when (action) {
        ControlAction.NEXT_VIDEO -> R.string.st_action_next
        ControlAction.PREVIOUS_VIDEO -> R.string.st_action_previous
        ControlAction.TOGGLE_PLAY -> R.string.st_action_toggle
        null -> R.string.st_action_none
    },
)

@Composable
private fun CarDialog(devices: List<PairedDevice>, hasPermission: Boolean, selected: String?, onEvent: (SettingsEvent) -> Unit, onDismiss: () -> Unit) {
    val c = Oz.colors
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        onEvent(SettingsEvent.RefreshDevices)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.st_car_dialog)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
                when {
                    !hasPermission -> PillButton(stringResource(R.string.st_car_permission), {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) launcher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                    })

                    devices.isEmpty() -> Text(stringResource(R.string.st_car_empty), color = c.inkMuted)

                    else -> devices.forEach { d ->
                        Row(
                            Modifier.fillMaxWidth().selectable(d.address == selected, role = Role.RadioButton) {
                                onEvent(SettingsEvent.SelectCar(d))
                                onDismiss()
                            }.padding(vertical = Spacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(painterResource(DsR.drawable.ic_directions_car), null, tint = c.ink, modifier = Modifier.size(24.dp()))
                            Spacer(Modifier.width(Spacing.md))
                            Text(d.name, color = c.ink, modifier = Modifier.weight(1f))
                            RadioButton(d.address == selected, null, colors = RadioButtonDefaults.colors(selectedColor = c.accent))
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.st_cancel)) } },
        containerColor = c.surface,
    )
}
