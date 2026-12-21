package com.mmlab.supercontroller.feature.home

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mmlab.supercontroller.core.control.ControlAccessibilityService
import com.mmlab.supercontroller.designsystem.R as DsR
import com.mmlab.supercontroller.designsystem.component.OzTopBar
import com.mmlab.supercontroller.designsystem.component.PatternBackground
import com.mmlab.supercontroller.designsystem.component.PillButton
import com.mmlab.supercontroller.designsystem.component.RivetedCard
import com.mmlab.supercontroller.designsystem.component.StatusLine
import com.mmlab.supercontroller.designsystem.component.SwitchRow
import com.mmlab.supercontroller.designsystem.format.latinQuantity
import com.mmlab.supercontroller.designsystem.theme.Oz
import com.mmlab.supercontroller.designsystem.theme.Spacing

@Composable
fun HomeRoute(onSettings: () -> Unit, banner: @Composable () -> Unit, viewModel: HomeViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.onEvent(HomeEvent.Resumed(ControlAccessibilityService.isEnabled(context)))
    }
    HomeScreen(state, viewModel::onEvent, onSettings, banner)
}

/** الشاشة الرئيسية: المفتاح، والسيارة، وموعد الإعلان القادم، وشريط إعلان من الجلسة الثانية. */
@Composable
fun HomeScreen(state: HomeUiState, onEvent: (HomeEvent) -> Unit, onSettings: () -> Unit, banner: @Composable () -> Unit) {
    val c = Oz.colors
    val context = LocalContext.current
    val res = context.resources
    Column(Modifier.fillMaxSize().background(c.background)) {
        OzTopBar(stringResource(R.string.home_title)) {
            IconButton(onClick = onSettings) {
                Icon(painterResource(DsR.drawable.ic_tune), contentDescription = stringResource(R.string.home_settings), tint = c.onBar)
            }
        }
        PatternBackground(Modifier.weight(1f).fillMaxWidth()) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.screen),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(Modifier.widthIn(max = Spacing.contentMaxWidth).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    if (!state.accessibilityEnabled) {
                        RivetedCard(Modifier.fillMaxWidth()) {
                            StatusLine(DsR.drawable.ic_warning, stringResource(R.string.home_access_off), c.warning)
                            Spacer(Modifier.height(Spacing.sm))
                            PillButton(
                                stringResource(R.string.home_access_fix),
                                { context.startActivity(ControlAccessibilityService.settingsIntent(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
                                icon = DsR.drawable.ic_open_in_new,
                            )
                        }
                    }
                    RivetedCard(Modifier.fillMaxWidth()) {
                        SwitchRow(
                            stringResource(R.string.home_switch),
                            state.enabled,
                            { onEvent(HomeEvent.SetEnabled(it)) },
                            subtitle = stringResource(if (state.enabled) R.string.home_switch_sub_on else R.string.home_switch_sub_off),
                        )
                        state.carName?.let { name ->
                            StatusLine(
                                DsR.drawable.ic_directions_car,
                                stringResource(R.string.home_car, name) + " · " +
                                    stringResource(if (state.carConnected) R.string.home_car_connected else R.string.home_car_disconnected),
                                c.inkMuted,
                            )
                        }
                    }
                    RivetedCard(Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.home_ads), style = MaterialTheme.typography.titleMedium, color = c.ink)
                        Spacer(Modifier.height(Spacing.sm))
                        if (state.adsAllowed) {
                            Text(res.latinQuantity(R.plurals.home_until_ad, state.untilBreak), style = MaterialTheme.typography.headlineSmall, color = c.ink)
                        } else {
                            Text(stringResource(R.string.home_ads_first_session), style = MaterialTheme.typography.bodyLarge, color = c.ink)
                        }
                        Spacer(Modifier.height(Spacing.sm))
                        Text(stringResource(R.string.home_ads_rule), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
                    }
                }
            }
        }
        // مساحة آمنة بين المحتوى والإعلان حتى لا يُنقر بالخطأ؛ تختفي المساحة إن لم يظهر إعلان
        if (state.adsAllowed) {
            Spacer(Modifier.height(Spacing.bannerGap))
            banner()
        }
    }
}
