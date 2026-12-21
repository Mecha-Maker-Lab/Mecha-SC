package com.mmlab.supercontroller.feature.home

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mmlab.supercontroller.core.control.ControlAccessibilityService
import com.mmlab.supercontroller.core.domain.control.ControlMethod
import com.mmlab.supercontroller.core.domain.repo.QuickMode
import com.mmlab.supercontroller.designsystem.R as DsR
import com.mmlab.supercontroller.designsystem.component.PatternBackground
import com.mmlab.supercontroller.designsystem.component.PillButton
import com.mmlab.supercontroller.designsystem.component.RivetedCard
import com.mmlab.supercontroller.designsystem.component.SectionTitle
import com.mmlab.supercontroller.designsystem.component.StatusLine
import com.mmlab.supercontroller.designsystem.component.SwitchRow
import com.mmlab.supercontroller.designsystem.format.latinQuantity
import com.mmlab.supercontroller.designsystem.format.latinString
import com.mmlab.supercontroller.designsystem.theme.Oz
import com.mmlab.supercontroller.designsystem.theme.Spacing

/** إجراءات تخرج من شاشة التحكم إلى شاشات أخرى (التنقل في التطبيق). */
data class HomeNav(val onMethod: (ControlMethod) -> Unit, val onDevices: () -> Unit, val onReadiness: () -> Unit, val onStore: () -> Unit)

@Composable
fun HomeRoute(nav: HomeNav, banner: @Composable () -> Unit, viewModel: HomeViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.onEvent(HomeEvent.Resumed(ControlAccessibilityService.isEnabled(context)))
    }
    HomeScreen(state, viewModel::onEvent, nav, banner)
}

/** تبويب التحكم: لوحة الحالة، الأوضاع السريعة، طرق التحكم، وأجهزتي. */
@Composable
fun HomeScreen(state: HomeUiState, onEvent: (HomeEvent) -> Unit, nav: HomeNav, banner: @Composable () -> Unit) {
    val c = Oz.colors
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().background(c.background)) {
        PatternBackground(Modifier.weight(1f).fillMaxWidth()) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.screen),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(Modifier.widthIn(max = Spacing.contentMaxWidth).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    // تلميح أول مرة فقط
                    if (state.showTip) {
                        RivetedCard(Modifier.fillMaxWidth()) {
                            StatusLine(DsR.drawable.ic_info, stringResource(R.string.home_tip), c.info)
                            PillButton(stringResource(R.string.home_tip_ok), { onEvent(HomeEvent.TipSeen) }, Modifier.padding(top = Spacing.sm), filled = false)
                        }
                    }
                    StatusPanel(state, nav, onFixAccess = {
                        context.startActivity(ControlAccessibilityService.settingsIntent(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    })

                    SectionTitle(stringResource(R.string.home_modes))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        QuickMode.entries.forEach { m ->
                            FilterChip(
                                selected = state.quickMode == m,
                                onClick = { onEvent(HomeEvent.SetMode(m)) },
                                label = { Text(stringResource(Labels.mode(m))) },
                            )
                        }
                    }

                    SectionTitle(stringResource(R.string.home_methods))
                    RivetedCard(Modifier.fillMaxWidth()) {
                        ControlMethod.entries.forEach { m ->
                            SwitchRow(
                                stringResource(Labels.method(m)),
                                m in state.methods,
                                { onEvent(HomeEvent.SetMethod(m, it)) },
                                subtitle = stringResource(Labels.methodHelp(m)),
                            )
                            PillButton(
                                stringResource(R.string.home_method_setup),
                                { nav.onMethod(m) },
                                Modifier.padding(bottom = Spacing.sm),
                                icon = DsR.drawable.ic_tune,
                                filled = false,
                            )
                        }
                    }

                    SectionTitle(stringResource(R.string.home_devices))
                    RivetedCard(Modifier.fillMaxWidth(), onClick = nav.onDevices) {
                        Text(stringResource(R.string.home_devices_empty), style = MaterialTheme.typography.bodyLarge, color = c.ink)
                        PillButton(
                            stringResource(R.string.home_devices_find),
                            nav.onDevices,
                            Modifier.padding(top = Spacing.sm),
                            icon = DsR.drawable.ic_refresh,
                        )
                    }

                    if (state.adsAllowed) {
                        Text(
                            context.resources.latinQuantity(R.plurals.home_until_ad, state.untilBreak),
                            style = MaterialTheme.typography.bodySmall,
                            color = c.inkMuted,
                        )
                    }
                    Spacer(Modifier.height(Spacing.md))
                }
            }
        }
        if (state.adsAllowed) {
            Spacer(Modifier.height(Spacing.bannerGap))
            banner()
        }
    }
}

/** لوحة الحالة الملوّنة: لكل عنصر أيقونة ونص، ولكل خلل زر «أصلحها». */
@Composable
private fun StatusPanel(state: HomeUiState, nav: HomeNav, onFixAccess: () -> Unit) {
    val c = Oz.colors
    RivetedCard(Modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.home_status),
            style = MaterialTheme.typography.titleMedium,
            color = c.ink,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(Spacing.sm))
        if (state.accessibilityEnabled) {
            StatusLine(DsR.drawable.ic_check_circle, stringResource(R.string.home_access_on), c.success)
        } else {
            StatusLine(DsR.drawable.ic_warning, stringResource(R.string.home_access_off), c.warning)
            PillButton(stringResource(R.string.home_fix), onFixAccess, Modifier.padding(vertical = Spacing.xs), icon = DsR.drawable.ic_open_in_new)
        }
        StatusLine(
            DsR.drawable.ic_directions_car,
            stringResource(if (state.carConnected) R.string.home_car_connected else R.string.home_car_disconnected),
            if (state.carConnected) c.success else c.inkMuted,
        )
        val balance = when (val b = state.balance) {
            Balance.Unlimited -> stringResource(R.string.home_balance_unlimited)
            is Balance.Tokens -> latinString(R.string.home_balance, b.count)
            Balance.Unknown -> stringResource(R.string.home_balance_unknown)
        }
        StatusLine(DsR.drawable.ic_ads_click, balance, c.ink)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            modifier = Modifier.padding(top = Spacing.sm),
        ) {
            PillButton(stringResource(R.string.home_readiness), nav.onReadiness, filled = false, icon = DsR.drawable.ic_check_circle)
            PillButton(stringResource(R.string.home_store), nav.onStore, filled = false)
        }
    }
}
