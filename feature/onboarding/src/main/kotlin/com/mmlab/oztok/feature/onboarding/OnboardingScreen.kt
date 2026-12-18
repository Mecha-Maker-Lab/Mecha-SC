package com.mmlab.oztok.feature.onboarding

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mmlab.oztok.core.control.TikTokAccessibilityService
import com.mmlab.oztok.core.domain.repo.ErrorKind
import com.mmlab.oztok.designsystem.R as DsR
import com.mmlab.oztok.designsystem.component.MechanicalLoader
import com.mmlab.oztok.designsystem.component.OzMood
import com.mmlab.oztok.designsystem.component.OzRobot
import com.mmlab.oztok.designsystem.component.PillButton
import com.mmlab.oztok.designsystem.component.PlainItem
import com.mmlab.oztok.designsystem.component.RivetedCard
import com.mmlab.oztok.designsystem.component.StatusLine
import com.mmlab.oztok.designsystem.theme.Oz
import com.mmlab.oztok.designsystem.theme.Spacing

/** شاشة أول تشغيل: السلامة ← الدخول ← Accessibility ← اختيار السيارة. */
@Composable
fun OnboardingRoute(onDone: () -> Unit, viewModel: OnboardingViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.onEvent(OnboardingEvent.Refresh(TikTokAccessibilityService.isEnabled(context)))
    }
    LaunchedEffect(state.finished) { if (state.finished) onDone() }
    OnboardingScreen(state, viewModel::onEvent)
}

@Composable
fun OnboardingScreen(state: OnboardingUiState, onEvent: (OnboardingEvent) -> Unit) {
    val c = Oz.colors
    Column(
        Modifier.fillMaxSize().background(c.background).safeDrawingPadding().verticalScroll(rememberScrollState()).padding(Spacing.screen),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = Spacing.contentMaxWidth).fillMaxWidth()) {
            Text(
                stringResource(R.string.onb_step, (state.step.ordinal + 1).toString(), OnboardingStep.entries.size.toString()),
                style = MaterialTheme.typography.labelMedium,
                color = c.inkMuted,
            )
            Spacer(Modifier.height(Spacing.md))
            when (state.step) {
                OnboardingStep.SAFETY -> SafetyStep(onEvent)
                OnboardingStep.SIGN_IN -> SignInStep(state, onEvent)
                OnboardingStep.ACCESSIBILITY -> AccessibilityStep(state, onEvent)
                OnboardingStep.DEVICE -> DeviceStep(state, onEvent)
            }
        }
    }
}

@Composable
private fun StepHeader(title: String, body: String, mood: OzMood) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        OzRobot(mood, Modifier.size(width = 120.dp, height = 144.dp), description = stringResource(R.string.oz_explaining))
        Spacer(Modifier.height(Spacing.md))
        Text(title, style = MaterialTheme.typography.headlineSmall, color = Oz.colors.ink, modifier = Modifier.semantics { heading() })
        Spacer(Modifier.height(Spacing.sm))
        Text(body, style = MaterialTheme.typography.bodyLarge, color = Oz.colors.inkMuted)
        Spacer(Modifier.height(Spacing.lg))
    }
}

@Composable
private fun SafetyStep(onEvent: (OnboardingEvent) -> Unit) {
    StepHeader(stringResource(R.string.onb_safety_title), stringResource(R.string.onb_safety_body), OzMood.EXPLAINING)
    StatusLine(DsR.drawable.ic_warning, stringResource(R.string.onb_safety_body), Oz.colors.warning)
    Spacer(Modifier.height(Spacing.lg))
    PillButton(stringResource(R.string.onb_safety_accept), { onEvent(OnboardingEvent.AcceptSafety) }, Modifier.fillMaxWidth())
}

@Composable
private fun SignInStep(state: OnboardingUiState, onEvent: (OnboardingEvent) -> Unit) {
    StepHeader(stringResource(R.string.onb_signin_title), stringResource(R.string.onb_signin_body), OzMood.WAVING)
    state.error?.let {
        StatusLine(DsR.drawable.ic_error, errorText(it), Oz.colors.error)
        Spacer(Modifier.height(Spacing.md))
    }
    if (state.signingIn) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { MechanicalLoader(stringResource(R.string.onb_signin_title)) }
    } else {
        PillButton(
            stringResource(if (state.error == null) R.string.onb_signin_button else R.string.retry),
            { onEvent(OnboardingEvent.SignIn) },
            Modifier.fillMaxWidth(),
        )
        if (state.canSkipSignIn) {
            Spacer(Modifier.height(Spacing.sm))
            PillButton(stringResource(R.string.onb_signin_skip), { onEvent(OnboardingEvent.SkipSignIn) }, Modifier.fillMaxWidth(), filled = false)
        }
    }
}

@Composable
private fun AccessibilityStep(state: OnboardingUiState, onEvent: (OnboardingEvent) -> Unit) {
    val context = LocalContext.current
    StepHeader(stringResource(R.string.onb_access_title), stringResource(R.string.onb_access_body), OzMood.EXPLAINING)
    // الإفصاح البارز المطلوب من Google Play قبل فتح إعدادات Accessibility
    RivetedCard(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.onb_access_disclosure_title), style = MaterialTheme.typography.titleMedium, color = Oz.colors.ink)
        Spacer(Modifier.height(Spacing.sm))
        Text(stringResource(R.string.onb_access_disclosure), style = MaterialTheme.typography.bodyMedium, color = Oz.colors.ink)
    }
    Spacer(Modifier.height(Spacing.md))
    if (state.accessibilityEnabled) {
        StatusLine(DsR.drawable.ic_check_circle, stringResource(R.string.onb_access_done), Oz.colors.success)
        Spacer(Modifier.height(Spacing.md))
        PillButton(stringResource(R.string.onb_continue), { onEvent(OnboardingEvent.ContinueFromAccessibility) }, Modifier.fillMaxWidth())
    } else {
        Text(stringResource(R.string.onb_access_hint), style = MaterialTheme.typography.bodySmall, color = Oz.colors.inkMuted)
        Spacer(Modifier.height(Spacing.md))
        PillButton(
            stringResource(R.string.onb_access_button),
            { context.startActivity(TikTokAccessibilityService.settingsIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
            Modifier.fillMaxWidth(),
            icon = DsR.drawable.ic_open_in_new,
        )
    }
}

@Composable
private fun DeviceStep(state: OnboardingUiState, onEvent: (OnboardingEvent) -> Unit) {
    val context = LocalContext.current
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        onEvent(OnboardingEvent.Refresh(TikTokAccessibilityService.isEnabled(context)))
    }
    StepHeader(stringResource(R.string.onb_device_title), stringResource(R.string.onb_device_body), OzMood.POINTING)
    when {
        !state.bluetoothPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            Text(stringResource(R.string.onb_device_permission_body), style = MaterialTheme.typography.bodyMedium, color = Oz.colors.ink)
            Spacer(Modifier.height(Spacing.md))
            PillButton(stringResource(R.string.onb_device_permission), { permission.launch(Manifest.permission.BLUETOOTH_CONNECT) }, Modifier.fillMaxWidth())
        }

        state.devices.isEmpty() -> {
            StatusLine(DsR.drawable.ic_info, stringResource(R.string.onb_device_empty_title), Oz.colors.info)
            Text(stringResource(R.string.onb_device_empty_body), style = MaterialTheme.typography.bodyMedium, color = Oz.colors.inkMuted)
            Spacer(Modifier.height(Spacing.md))
            PillButton(
                stringResource(R.string.onb_device_open_bt),
                { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
                Modifier.fillMaxWidth(),
                icon = DsR.drawable.ic_open_in_new,
            )
        }

        else -> {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                state.devices.forEach { d -> DeviceItem(d.name, d.address == state.selectedAddress) { onEvent(OnboardingEvent.SelectDevice(d)) } }
            }
            Spacer(Modifier.height(Spacing.lg))
            PillButton(
                stringResource(R.string.onb_finish),
                { onEvent(OnboardingEvent.Finish) },
                Modifier.fillMaxWidth(),
                enabled =
                    state.selectedAddress != null,
            )
        }
    }
}

/** عنصر جهاز: الاختيار يظهر بأيقونة ونص وليس باللون وحده. */
@Composable
fun DeviceItem(name: String, selected: Boolean, onClick: () -> Unit) {
    val c = Oz.colors
    PlainItem(Modifier.fillMaxWidth().semantics { this.selected = selected }.background(if (selected) c.selected else c.surface), onClick = onClick) {
        Icon(painterResource(DsR.drawable.ic_directions_car), contentDescription = null, tint = c.ink)
        Text(name, style = MaterialTheme.typography.bodyLarge, color = c.ink, modifier = Modifier.weight(1f).padding(horizontal = Spacing.md), maxLines = 2)
        if (selected) {
            Icon(painterResource(DsR.drawable.ic_check_circle), contentDescription = null, tint = c.success)
            Text(stringResource(R.string.onb_device_selected), style = MaterialTheme.typography.labelMedium, color = c.ink)
        }
    }
}

@Composable
private fun errorText(kind: ErrorKind): String = stringResource(
    when (kind) {
        ErrorKind.NO_NETWORK -> R.string.err_no_network
        ErrorKind.CANCELLED -> R.string.err_cancelled
        ErrorKind.NOT_CONFIGURED -> R.string.err_not_configured
        ErrorKind.NOT_AVAILABLE -> R.string.err_no_account
        else -> R.string.err_generic
    },
)
