package com.mmlab.oztok.feature.home

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mmlab.oztok.core.control.TikTokAccessibilityService
import com.mmlab.oztok.designsystem.R as DsR
import com.mmlab.oztok.designsystem.component.MechanicalLoader
import com.mmlab.oztok.designsystem.component.OzTopBar
import com.mmlab.oztok.designsystem.component.PatternBackground
import com.mmlab.oztok.designsystem.component.PillButton
import com.mmlab.oztok.designsystem.component.RivetedCard
import com.mmlab.oztok.designsystem.component.SegmentedProgress
import com.mmlab.oztok.designsystem.component.StatusLine
import com.mmlab.oztok.designsystem.component.SwitchRow
import com.mmlab.oztok.designsystem.format.Dates
import com.mmlab.oztok.designsystem.format.latinQuantity
import com.mmlab.oztok.designsystem.theme.Oz
import com.mmlab.oztok.designsystem.theme.Spacing
import com.mmlab.oztok.designsystem.theme.TechValueStyle

@Composable
fun HomeRoute(
    onSettings: () -> Unit,
    onSubscribe: () -> Unit,
    onWatchAd: () -> Unit,
    banner: @Composable () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.onEvent(HomeEvent.Resumed(TikTokAccessibilityService.isEnabled(context)))
    }
    HomeScreen(state, viewModel::onEvent, onSettings, onSubscribe, onWatchAd, banner)
}

/** الشاشة الرئيسية: المفتاح، الرصيد، الخطة وموعد التجديد، وزرا الاشتراك والإعلان، وشريط إعلان لغير المشتركين. */
@Composable
fun HomeScreen(
    state: HomeUiState,
    onEvent: (HomeEvent) -> Unit,
    onSettings: () -> Unit,
    onSubscribe: () -> Unit,
    onWatchAd: () -> Unit,
    banner: @Composable () -> Unit,
) {
    val c = Oz.colors
    val context = LocalContext.current
    val res = context.resources
    val locale = LocalConfiguration.current.locales[0]
    Column(Modifier.fillMaxSize().background(c.background)) {
        OzTopBar(stringResource(R.string.home_title)) {
            IconButton(onClick = onSettings) {
                Icon(painterResource(DsR.drawable.ic_tune), contentDescription = stringResource(R.string.home_settings), tint = c.background)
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
                                { context.startActivity(TikTokAccessibilityService.settingsIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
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
                        Text(stringResource(R.string.home_balance), style = MaterialTheme.typography.titleMedium, color = c.ink)
                        Spacer(Modifier.height(Spacing.sm))
                        val b = state.balance
                        val remaining = b.remaining
                        when {
                            !b.loaded -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                MechanicalLoader(stringResource(R.string.home_loading))
                            }

                            remaining == null -> Text(stringResource(R.string.home_unlimited), style = MaterialTheme.typography.headlineMedium, color = c.ink)

                            else -> {
                                Text(
                                    res.latinQuantity(R.plurals.home_scrolls_left, remaining),
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = c.ink,
                                )
                                if (b.quota > 0) {
                                    Text(res.latinQuantity(R.plurals.home_scrolls_quota, b.quota), style = TechValueStyle, color = c.inkMuted)
                                    Spacer(Modifier.height(Spacing.sm))
                                    SegmentedProgress(remaining.toFloat() / b.quota, stringResource(R.string.home_progress))
                                }
                            }
                        }
                        Spacer(Modifier.height(Spacing.sm))
                        val planName = state.planNames[locale.language] ?: state.planNames["en"] ?: state.planId
                        Text(stringResource(R.string.home_plan, planName), style = MaterialTheme.typography.bodyMedium, color = c.ink)
                        b.nextResetMillis?.let {
                            Text(
                                stringResource(R.string.home_reset, Dates.both(it, locale)),
                                style = MaterialTheme.typography.bodySmall,
                                color = c.inkMuted,
                            )
                        }
                    }
                    if (!state.balance.isSubscriber) {
                        PillButton(stringResource(R.string.home_subscribe), onSubscribe, Modifier.fillMaxWidth())
                        PillButton(
                            res.latinQuantity(R.plurals.home_watch_ad, state.rewardScrolls),
                            onWatchAd,
                            Modifier.fillMaxWidth(),
                            filled = false,
                            icon = DsR.drawable.ic_ads_click,
                        )
                    }
                }
            }
        }
        // مساحة آمنة بين المحتوى والإعلان حتى لا يُنقر بالخطأ؛ تختفي المساحة إن لم يظهر إعلان
        if (state.showBanner) {
            Spacer(Modifier.height(Spacing.bannerGap))
            banner()
        }
    }
}
