package com.mmlab.mechasm.feature.onboarding

import android.content.ActivityNotFoundException
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mmlab.mechasm.core.control.ControlAccessibilityService
import com.mmlab.mechasm.core.control.Labels
import com.mmlab.mechasm.core.control.TryPanel
import com.mmlab.mechasm.core.domain.control.ControlMethod
import com.mmlab.mechasm.designsystem.R as DsR
import com.mmlab.mechasm.designsystem.component.Chevron
import com.mmlab.mechasm.designsystem.component.PillButton
import com.mmlab.mechasm.designsystem.component.PlateCard
import com.mmlab.mechasm.designsystem.component.SegmentedProgress
import com.mmlab.mechasm.designsystem.component.StatusLine
import com.mmlab.mechasm.designsystem.component.filterTouchesWhenObscured
import com.mmlab.mechasm.designsystem.format.latinString
import com.mmlab.mechasm.designsystem.theme.Oz
import com.mmlab.mechasm.designsystem.theme.Spacing

@Composable
fun OnboardingRoute(onDone: () -> Unit, viewModel: OnboardingViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onEvent(OnboardingEvent.Refresh(ControlAccessibilityService.isEnabled(context))) }
    LifecycleResumeEffect(state.step) {
        if (state.step == OnboardingStep.TRY) viewModel.onEvent(OnboardingEvent.Trying(true))
        onPauseOrDispose { viewModel.onEvent(OnboardingEvent.Trying(false)) }
    }
    LaunchedEffect(state.finished) { if (state.finished) onDone() }
    BackHandler(state.step != OnboardingStep.METHOD) { viewModel.onEvent(OnboardingEvent.Back) }
    OnboardingScreen(state, viewModel::onEvent)
}

@Composable
fun OnboardingScreen(state: OnboardingUiState, onEvent: (OnboardingEvent) -> Unit) {
    // كل خطوة تبدأ من أعلى الصفحة
    val scroll = key(state.step) { rememberScrollState() }
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(scroll).padding(Spacing.screen),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = Spacing.contentMaxWidth).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            val step = latinString(R.string.onb_step, state.step.ordinal + 1, OnboardingStep.entries.size)
            Text(step, style = MaterialTheme.typography.labelLarge, color = Oz.colors.inkMuted)
            SegmentedProgress((state.step.ordinal + 1f) / OnboardingStep.entries.size, step, segments = OnboardingStep.entries.size)
            when (state.step) {
                OnboardingStep.METHOD -> MethodStep(onEvent)
                OnboardingStep.PERMISSION -> PermissionStep(state.accessibilityEnabled, onEvent)
                OnboardingStep.TRY -> TryStep(state, onEvent)
            }
        }
    }
}

@Composable
private fun MethodStep(onEvent: (OnboardingEvent) -> Unit) {
    val c = Oz.colors
    Title(stringResource(R.string.onb_method_title))
    listOf(ControlMethod.VOLUME_BUTTONS, ControlMethod.BLUETOOTH, ControlMethod.AUTO_SCROLL).forEach { m ->
        PlateCard(Modifier.fillMaxWidth(), onClick = { onEvent(OnboardingEvent.Choose(m)) }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                Icon(painterResource(Labels.methodIcon(m)), null, Modifier.size(40.dp), tint = c.ink)
                Column(Modifier.weight(1f)) {
                    Text(stringResource(Labels.method(m)), style = MaterialTheme.typography.titleLarge, color = c.ink)
                    Text(stringResource(Labels.methodHelp(m)), style = MaterialTheme.typography.bodyMedium, color = c.inkMuted)
                }
                Chevron()
            }
        }
    }
    Body(stringResource(R.string.onb_method_more))
}

@Composable
private fun PermissionStep(enabled: Boolean, onEvent: (OnboardingEvent) -> Unit) {
    val c = Oz.colors
    val context = LocalContext.current
    Title(stringResource(R.string.onb_access_title))
    // الإفصاح البارز قبل فتح الإعدادات (سياسة Google Play)
    PlateCard(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.onb_access_disclosure_title), style = MaterialTheme.typography.titleMedium, color = c.ink)
        Text(stringResource(R.string.onb_access_disclosure), style = MaterialTheme.typography.bodyMedium, color = c.ink)
    }
    if (enabled) {
        StatusLine(DsR.drawable.ic_check_circle, stringResource(R.string.onb_access_done), c.success)
        PillButton(stringResource(R.string.onb_continue), { onEvent(OnboardingEvent.Next) }, Modifier.fillMaxWidth())
    } else {
        Body(stringResource(R.string.onb_access_hint))
        PillButton(
            stringResource(R.string.onb_access_button),
            {
                try {
                    context.startActivity(ControlAccessibilityService.settingsIntent(context))
                } catch (_: ActivityNotFoundException) {
                    onEvent(OnboardingEvent.Next)
                }
            },
            Modifier.fillMaxWidth().filterTouchesWhenObscured(),
            icon = DsR.drawable.ic_open_in_new,
        )
        PillButton(stringResource(R.string.onb_later), { onEvent(OnboardingEvent.Next) }, Modifier.fillMaxWidth(), filled = false)
        Text(stringResource(R.string.onb_restricted), style = MaterialTheme.typography.bodyMedium, color = c.inkMuted)
    }
}

@Composable
private fun TryStep(state: OnboardingUiState, onEvent: (OnboardingEvent) -> Unit) {
    val c = Oz.colors
    Title(stringResource(R.string.onb_try_title))
    TryPanel(state.method, state.feed, Modifier.fillMaxWidth().height(FEED))
    PillButton(
        stringResource(if (state.feed.last == null) R.string.onb_skip else R.string.onb_finish),
        { onEvent(OnboardingEvent.Finish) },
        Modifier.fillMaxWidth(),
        filled = state.feed.last != null,
    )
    StatusLine(DsR.drawable.ic_warning, stringResource(R.string.onb_safety), c.warning)
}

@Composable
private fun Title(text: String) =
    Text(text, style = MaterialTheme.typography.headlineMedium, color = Oz.colors.ink, modifier = Modifier.semantics { heading() })

@Composable
private fun Body(text: String) = Text(text, style = MaterialTheme.typography.bodyLarge, color = Oz.colors.ink)

private val FEED = 300.dp
