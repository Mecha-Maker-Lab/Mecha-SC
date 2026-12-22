package com.mmlab.mechasm.feature.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mmlab.mechasm.core.control.ControlAccessibilityService
import com.mmlab.mechasm.core.control.Labels
import com.mmlab.mechasm.core.domain.ads.BalanceRules
import com.mmlab.mechasm.core.domain.control.SocialApp
import com.mmlab.mechasm.core.domain.repo.RewardOutcome
import com.mmlab.mechasm.designsystem.R as DsR
import com.mmlab.mechasm.designsystem.component.Chevron
import com.mmlab.mechasm.designsystem.component.PillButton
import com.mmlab.mechasm.designsystem.component.PlateCard
import com.mmlab.mechasm.designsystem.component.PowerKey
import com.mmlab.mechasm.designsystem.component.SectionTitle
import com.mmlab.mechasm.designsystem.component.StatusLine
import com.mmlab.mechasm.designsystem.component.armorPlate
import com.mmlab.mechasm.designsystem.format.latinString
import com.mmlab.mechasm.designsystem.theme.FieldShape
import com.mmlab.mechasm.designsystem.theme.Oz
import com.mmlab.mechasm.designsystem.theme.Spacing

/** ما تخرج إليه الرئيسية: صفحة الصلاحيات، وطرق التحكم في الإعدادات. */
data class HomeNav(val onPermissions: () -> Unit = {}, val onMethods: () -> Unit = {})

@Composable
fun HomeRoute(nav: HomeNav, viewModel: HomeViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onEvent(HomeEvent.Resumed(ControlAccessibilityService.isEnabled(context))) }
    HomeScreen(state, viewModel::onEvent, nav)
}

/** الرئيسية: زر التشغيل الكبير، ثم بطاقة لكل تطبيق، ثم كيف أتحكم، ثم الرصيد. */
@Composable
fun HomeScreen(state: HomeUiState, onEvent: (HomeEvent) -> Unit, nav: HomeNav) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(Spacing.screen),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = Spacing.contentMaxWidth).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Power(state, onEvent, nav)
            SectionTitle(stringResource(R.string.home_apps))
            state.apps.forEach { card ->
                // بلا صلاحية التحكم لن يعمل شيء داخل التطبيق: نأخذه إلى الصلاحية أولًا
                AppRow(card) { if (card.installed && !state.accessibilityEnabled) nav.onPermissions() else onEvent(HomeEvent.Start(card.app)) }
            }
            SectionTitle(stringResource(R.string.home_how))
            HowTo(state, nav)
            state.balance?.let { Balance(it, state, onEvent) }
        }
    }
}

@Composable
private fun Power(state: HomeUiState, onEvent: (HomeEvent) -> Unit, nav: HomeNav) {
    val c = Oz.colors
    val text = stringResource(if (state.powered) R.string.home_power_on else R.string.home_power_off)
    Column(
        Modifier.fillMaxWidth().padding(vertical = Spacing.md),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        PowerKey(state.powered, stringResource(R.string.home_power), text, { onEvent(HomeEvent.SetPower(it)) })
        Text(text, style = MaterialTheme.typography.headlineSmall, color = c.ink, modifier = Modifier.semantics { heading() })
        if (!state.accessibilityEnabled) {
            StatusLine(DsR.drawable.ic_warning, stringResource(R.string.home_access_off), c.warning)
            PillButton(stringResource(R.string.home_fix), nav.onPermissions)
        }
    }
}

@Composable
private fun AppRow(card: AppCard, onStart: () -> Unit) {
    val c = Oz.colors
    PlateCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            AppIcon(card)
            Column(Modifier.weight(1f)) {
                Text(card.app.label, style = MaterialTheme.typography.titleLarge, color = c.ink)
                Text(place(card.app), style = MaterialTheme.typography.bodyMedium, color = c.inkMuted)
            }
            PillButton(
                stringResource(if (card.installed) R.string.home_start else R.string.home_install),
                onStart,
                filled = card.installed,
                icon = if (card.installed) DsR.drawable.ic_power else null,
            )
        }
    }
}

/** أيقونة التطبيق كما هي على هاتف المستخدم؛ وغير المثبّت بحرفه الأول، فلا نحمل شعارات غيرنا. */
@Composable
private fun AppIcon(card: AppCard) {
    val c = Oz.colors
    val icon = card.icon
    if (icon != null) {
        Image(icon, null, Modifier.size(ICON))
    } else {
        Box(Modifier.size(ICON).armorPlate(c, c.plate, FieldShape), contentAlignment = Alignment.Center) {
            Text(card.app.label.take(1), style = MaterialTheme.typography.headlineSmall, color = c.onPlate)
        }
    }
}

/** أين يعمل التحكم داخل التطبيق. أسماء الأقسام كما تظهر فيه، فلا تُترجم. */
@Composable
private fun place(app: SocialApp): String = when (app) {
    SocialApp.TIKTOK -> stringResource(R.string.home_place_videos)
    SocialApp.INSTAGRAM, SocialApp.FACEBOOK -> "Reels"
    SocialApp.YOUTUBE -> "Shorts"
    SocialApp.SNAPCHAT -> "Spotlight"
    SocialApp.X, SocialApp.THREADS -> stringResource(R.string.home_place_posts)
}

/** ورقة مختصرة: الطرق المفعّلة، وعمل كل ضغطة. اللمس يفتح تغييرها. */
@Composable
private fun HowTo(state: HomeUiState, nav: HomeNav) {
    val c = Oz.colors
    PlateCard(Modifier.fillMaxWidth(), onClick = nav.onMethods, onClickLabel = stringResource(R.string.home_change)) {
        if (state.methods.isEmpty()) StatusLine(DsR.drawable.ic_warning, stringResource(R.string.home_no_method), c.warning)
        state.methods.sorted().forEach { StatusLine(Labels.methodIcon(it), stringResource(Labels.method(it)), c.ink, Modifier.padding(vertical = Spacing.xs)) }
        state.presses.forEach { (press, command) ->
            Row(Modifier.fillMaxWidth().padding(vertical = Spacing.xs)) {
                Text(stringResource(Labels.press(press)), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = c.inkMuted)
                Text(stringResource(Labels.command(command)), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = c.ink)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.home_change), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = c.accent)
            Chevron()
        }
    }
}

@Composable
private fun Balance(left: Int, state: HomeUiState, onEvent: (HomeEvent) -> Unit) {
    val c = Oz.colors
    SectionTitle(stringResource(R.string.home_balance_title))
    PlateCard(Modifier.fillMaxWidth()) {
        Text(latinString(R.string.home_balance, left), style = MaterialTheme.typography.titleLarge, color = c.ink)
        Text(latinString(R.string.home_balance_help, BalanceRules.REFILL), style = MaterialTheme.typography.bodyMedium, color = c.inkMuted)
        PillButton(
            if (state.adBusy) stringResource(R.string.home_ad_loading) else latinString(R.string.home_ad_more, BalanceRules.REWARD),
            { onEvent(HomeEvent.WatchAd) },
            Modifier.fillMaxWidth().padding(top = Spacing.sm),
            enabled = !state.adBusy,
            filled = false,
            icon = DsR.drawable.ic_ads_click,
        )
        val message = when (state.adMessage) {
            RewardOutcome.EARNED -> latinString(R.string.home_ad_earned, BalanceRules.REWARD)
            RewardOutcome.SKIPPED -> stringResource(R.string.home_ad_skipped)
            RewardOutcome.UNAVAILABLE -> stringResource(R.string.home_ad_unavailable)
            null -> null
        }
        if (message != null) {
            Text(
                message,
                Modifier.fillMaxWidth().padding(top = Spacing.sm).semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyMedium,
                color = c.ink,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private val ICON = 52.dp
