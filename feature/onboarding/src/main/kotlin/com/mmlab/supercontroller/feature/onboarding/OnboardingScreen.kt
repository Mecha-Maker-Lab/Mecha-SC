package com.mmlab.supercontroller.feature.onboarding

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mmlab.supercontroller.core.control.ControlAccessibilityService
import com.mmlab.supercontroller.core.domain.repo.ControlGoal
import com.mmlab.supercontroller.designsystem.R as DsR
import com.mmlab.supercontroller.designsystem.component.MikaFace
import com.mmlab.supercontroller.designsystem.component.MikaState
import com.mmlab.supercontroller.designsystem.component.PillButton
import com.mmlab.supercontroller.designsystem.component.RivetedCard
import com.mmlab.supercontroller.designsystem.component.StatusLine
import com.mmlab.supercontroller.designsystem.component.filterTouchesWhenObscured
import com.mmlab.supercontroller.designsystem.theme.Oz
import com.mmlab.supercontroller.designsystem.theme.Spacing

@Composable
fun OnboardingRoute(onDone: (ControlGoal?) -> Unit, viewModel: OnboardingViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.onEvent(OnboardingEvent.Refresh(ControlAccessibilityService.isEnabled(context)))
    }
    LaunchedEffect(state.finished) { if (state.finished) onDone(state.goal) }
    OnboardingScreen(state, viewModel::onEvent)
}

@Composable
fun OnboardingScreen(state: OnboardingUiState, onEvent: (OnboardingEvent) -> Unit) {
    val c = Oz.colors
    val context = LocalContext.current
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(Spacing.screen),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Column(
            Modifier.widthIn(max = Spacing.contentMaxWidth).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            MikaFace(
                if (state.step == OnboardingStep.WELCOME) MikaState.WAVING else MikaState.IDLE,
                Modifier.widthIn(max = 200.dp).fillMaxWidth(0.5f),
                stringResource(R.string.onb_mika),
            )
            when (state.step) {
                OnboardingStep.WELCOME -> {
                    Title(stringResource(R.string.onb_welcome_title))
                    Body(stringResource(R.string.onb_welcome_body))
                    PillButton(stringResource(R.string.onb_continue), { onEvent(OnboardingEvent.Next) })
                }

                OnboardingStep.GOAL -> {
                    Title(stringResource(R.string.onb_goal_title))
                    listOf(
                        ControlGoal.CAR to (R.string.onb_goal_car to R.string.onb_goal_car_sub),
                        ControlGoal.HOME to (R.string.onb_goal_home to R.string.onb_goal_home_sub),
                        ControlGoal.APPS to (R.string.onb_goal_apps to R.string.onb_goal_apps_sub),
                    ).forEach { (g, l) ->
                        RivetedCard(Modifier.fillMaxWidth(), onClick = { onEvent(OnboardingEvent.ChooseGoal(g)) }) {
                            Text(stringResource(l.first), style = MaterialTheme.typography.titleMedium, color = c.ink)
                            Text(stringResource(l.second), style = MaterialTheme.typography.bodyMedium, color = c.inkMuted)
                        }
                    }
                }

                OnboardingStep.ACCESSIBILITY -> {
                    Title(stringResource(R.string.onb_access_title))
                    // الإفصاح البارز قبل فتح الإعدادات (سياسة Google Play)
                    RivetedCard(Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.onb_access_disclosure_title), style = MaterialTheme.typography.titleSmall, color = c.ink)
                        Text(stringResource(R.string.onb_access_disclosure), style = MaterialTheme.typography.bodyMedium, color = c.ink)
                    }
                    if (state.accessibilityEnabled) {
                        StatusLine(DsR.drawable.ic_check_circle, stringResource(R.string.onb_access_done), c.success)
                    } else {
                        PillButton(
                            stringResource(R.string.onb_access_button),
                            { context.startActivity(ControlAccessibilityService.settingsIntent(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
                            Modifier.filterTouchesWhenObscured(),
                            icon = DsR.drawable.ic_open_in_new,
                        )
                        Body(stringResource(R.string.onb_access_hint))
                        Body(stringResource(R.string.onb_restricted))
                    }
                    PillButton(
                        stringResource(if (state.accessibilityEnabled) R.string.onb_continue else R.string.onb_later),
                        { onEvent(OnboardingEvent.Next) },
                        filled = state.accessibilityEnabled,
                    )
                    if (!state.accessibilityEnabled) Body(stringResource(R.string.onb_partial))
                }

                OnboardingStep.SAFETY -> {
                    Title(stringResource(R.string.onb_safety_title))
                    Body(stringResource(R.string.onb_safety_body))
                    PillButton(stringResource(R.string.onb_safety_accept), { onEvent(OnboardingEvent.AcceptSafety) }, Modifier.filterTouchesWhenObscured())
                }
            }
        }
    }
}

@Composable
private fun Title(text: String) = Text(text, style = MaterialTheme.typography.headlineSmall, color = Oz.colors.ink, modifier = Modifier.semantics { heading() })

@Composable
private fun Body(text: String) = Text(text, style = MaterialTheme.typography.bodyLarge, color = Oz.colors.ink)
