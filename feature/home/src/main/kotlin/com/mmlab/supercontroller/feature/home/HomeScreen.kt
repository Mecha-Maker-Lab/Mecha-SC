package com.mmlab.supercontroller.feature.home

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mmlab.supercontroller.core.control.ControlAccessibilityService
import com.mmlab.supercontroller.core.domain.control.ControlMethod
import com.mmlab.supercontroller.designsystem.R as DsR
import com.mmlab.supercontroller.designsystem.component.Chevron
import com.mmlab.supercontroller.designsystem.component.HoloMika
import com.mmlab.supercontroller.designsystem.component.MikaState
import com.mmlab.supercontroller.designsystem.component.PillButton
import com.mmlab.supercontroller.designsystem.component.RivetedCard
import com.mmlab.supercontroller.designsystem.component.SectionTitle
import com.mmlab.supercontroller.designsystem.component.StatusLine
import com.mmlab.supercontroller.designsystem.component.mechaClick
import com.mmlab.supercontroller.designsystem.component.rememberPress
import com.mmlab.supercontroller.designsystem.format.latinQuantity
import com.mmlab.supercontroller.designsystem.format.latinString
import com.mmlab.supercontroller.designsystem.theme.CardShape
import com.mmlab.supercontroller.designsystem.theme.Oz
import com.mmlab.supercontroller.designsystem.theme.Spacing

/** إجراءات تخرج من لوحة المتحكمات إلى شاشات أخرى (التنقل في التطبيق). */
data class HomeNav(
    val onMethod: (ControlMethod) -> Unit = {},
    val onDevices: () -> Unit = {},
    val onReadiness: () -> Unit = {},
    val onStore: () -> Unit = {},
    val onMika: () -> Unit = {},
    val onUnderZero: () -> Unit = {},
    val onGamepad: () -> Unit = {},
)

@Composable
fun HomeRoute(nav: HomeNav, viewModel: HomeViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.onEvent(HomeEvent.Resumed(ControlAccessibilityService.isEnabled(context)))
    }
    HomeScreen(state, viewModel::onEvent, nav)
}

/** تبويب المتحكمات: قمرة ميكا، ثم خطوات البداية، ثم البطاقات، ثم الأوضاع، ثم الأجهزة. */
@Composable
fun HomeScreen(state: HomeUiState, onEvent: (HomeEvent) -> Unit, nav: HomeNav) {
    val c = Oz.colors
    val context = LocalContext.current
    val fixAccess = { context.startActivity(ControlAccessibilityService.settingsIntent(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(Spacing.screen),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = Spacing.contentMaxWidth).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Cockpit(state, nav, fixAccess) { onEvent(HomeEvent.SetPower(it)) }
            when {
                state.guide != null -> GuideCard(state.guide, onEvent, nav, fixAccess)
                state.offerBubble -> BubbleOffer(onEvent)
            }
            ControllerGrid(state, onEvent, nav)

            SectionTitle(stringResource(R.string.home_modes))
            RivetedCard(Modifier.fillMaxWidth()) { ModeDial(state.quickMode, { onEvent(HomeEvent.SetMode(it)) }, Modifier.fillMaxWidth()) }

            SectionTitle(stringResource(R.string.home_devices))
            RivetedCard(Modifier.fillMaxWidth(), onClick = nav.onDevices) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    Icon(painterResource(DsR.drawable.ic_devices), null, Modifier.size(32.dp), tint = c.ink)
                    Text(stringResource(R.string.home_devices_sub), style = MaterialTheme.typography.bodyLarge, color = c.ink, modifier = Modifier.weight(1f))
                    Chevron()
                }
            }
            if (state.adsAllowed && state.proMode) {
                Text(context.resources.latinQuantity(R.plurals.home_until_ad, state.untilBreak), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
            }
            Spacer(Modifier.height(Spacing.md))
        }
    }
}

/** قمرة القيادة: ميكا (لمسه يفتحه)، والمفتاح الرئيسي الكبير، والحالة والرصيد. */
@Composable
private fun Cockpit(state: HomeUiState, nav: HomeNav, onFixAccess: () -> Unit, onPower: (Boolean) -> Unit) {
    val c = Oz.colors
    val press = rememberPress()
    RivetedCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Box(Modifier.size(132.dp).mechaClick(press, CardShape, label = stringResource(R.string.home_mika), onClick = nav.onMika)) {
                HoloMika(MikaState.IDLE, Modifier.fillMaxSize(), stringResource(R.string.home_mika))
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                PowerKey(state.powered, onPower)
                Text(
                    stringResource(if (state.powered) R.string.home_power_on else R.string.home_power_off),
                    style = MaterialTheme.typography.titleMedium,
                    color = c.ink,
                    modifier = Modifier.semantics { heading() },
                )
            }
        }
        Spacer(Modifier.height(Spacing.sm))
        if (state.accessibilityEnabled) {
            StatusLine(DsR.drawable.ic_check_circle, stringResource(R.string.home_access_on), c.success)
        } else {
            StatusLine(DsR.drawable.ic_warning, stringResource(R.string.home_access_off), c.warning)
            PillButton(stringResource(R.string.home_fix), onFixAccess, Modifier.padding(vertical = Spacing.xs), icon = DsR.drawable.ic_open_in_new)
        }
        if (state.carConnected) StatusLine(DsR.drawable.ic_directions_car, stringResource(R.string.home_car_connected), c.success)
        val balance = when (val b = state.balance) {
            Balance.Unlimited -> stringResource(R.string.home_balance_unlimited)
            is Balance.Tokens -> latinString(R.string.home_balance, b.count)
            Balance.Unknown -> stringResource(R.string.home_balance_unknown)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusLine(DsR.drawable.ic_bolt, balance, c.ink, Modifier.weight(1f))
            PillButton(stringResource(R.string.home_readiness), nav.onReadiness, filled = false)
        }
    }
}

/** ميكا يقود المستخدم إلى أول أمر ناجح: خطوة واحدة ظاهرة في كل مرة. */
@Composable
private fun GuideCard(step: GuideStep, onEvent: (HomeEvent) -> Unit, nav: HomeNav, onFixAccess: () -> Unit) {
    val c = Oz.colors
    RivetedCard(Modifier.fillMaxWidth()) {
        Text(latinString(R.string.guide_step, step.ordinal + 1, GuideStep.entries.size), style = MaterialTheme.typography.labelLarge, color = c.inkMuted)
        Text(
            stringResource(if (step == GuideStep.ACCESS) R.string.guide_access else R.string.guide_try),
            style = MaterialTheme.typography.titleMedium,
            color = c.ink,
            modifier = Modifier.padding(vertical = Spacing.xs),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            if (step == GuideStep.ACCESS) {
                PillButton(stringResource(R.string.guide_access_button), onFixAccess, icon = DsR.drawable.ic_open_in_new)
            } else {
                PillButton(stringResource(R.string.guide_try_button), { nav.onMethod(ControlMethod.BLUETOOTH_MEDIA) }, icon = DsR.drawable.ic_media)
            }
            PillButton(stringResource(R.string.guide_skip), { onEvent(HomeEvent.TipSeen(HomeTips.GUIDE)) }, filled = false)
        }
    }
}

/** عرض الفقاعة مرة واحدة بعد أول نجاح؛ لا تُشغَّل إلا بموافقته. */
@Composable
private fun BubbleOffer(onEvent: (HomeEvent) -> Unit) {
    val c = Oz.colors
    RivetedCard(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.bubble_offer), style = MaterialTheme.typography.titleMedium, color = c.ink)
        Row(Modifier.padding(top = Spacing.sm), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            PillButton(stringResource(R.string.bubble_offer_yes), { onEvent(HomeEvent.EnableBubble) })
            PillButton(stringResource(R.string.bubble_offer_no), { onEvent(HomeEvent.TipSeen(HomeTips.BUBBLE)) }, filled = false)
        }
    }
}
