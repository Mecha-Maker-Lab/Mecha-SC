package com.mmlab.mechasm

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.mmlab.mechasm.core.control.TryEvent
import com.mmlab.mechasm.core.control.TryState
import com.mmlab.mechasm.core.domain.control.BindingKey
import com.mmlab.mechasm.core.domain.control.Command
import com.mmlab.mechasm.core.domain.control.ControlInput
import com.mmlab.mechasm.core.domain.control.ControlMethod
import com.mmlab.mechasm.core.domain.control.DefaultBindings
import com.mmlab.mechasm.core.domain.control.KeyCodes
import com.mmlab.mechasm.core.domain.control.PressType
import com.mmlab.mechasm.core.domain.repo.Settings
import com.mmlab.mechasm.designsystem.R as DsR
import com.mmlab.mechasm.designsystem.component.BottomDeck
import com.mmlab.mechasm.designsystem.component.DeckTab
import com.mmlab.mechasm.feature.home.HomeNav
import com.mmlab.mechasm.feature.home.HomeScreen
import com.mmlab.mechasm.feature.home.HomeUiState
import com.mmlab.mechasm.feature.onboarding.OnboardingScreen
import com.mmlab.mechasm.feature.onboarding.OnboardingStep
import com.mmlab.mechasm.feature.onboarding.OnboardingUiState
import com.mmlab.mechasm.feature.settings.MethodScreen
import com.mmlab.mechasm.feature.settings.MethodUiState
import com.mmlab.mechasm.feature.settings.SettingsActions
import com.mmlab.mechasm.feature.settings.SettingsNav
import com.mmlab.mechasm.feature.settings.SettingsPage
import com.mmlab.mechasm.feature.settings.SettingsPageScreen
import com.mmlab.mechasm.feature.settings.SettingsScreen
import com.mmlab.mechasm.feature.settings.SettingsUiState
import com.mmlab.mechasm.feature.settings.VoiceUi

/** حالات ثابتة مشتركة بين لقطات المراجعة ولقطات المتجر (الشاشات الحقيقية نفسها). */
object Shots {
    val home = HomeUiState(balance = 25)

    // وصلت ضغطة واحدة من زر رفع الصوت فانتقل فيديو التدريب
    private val tried = TryState(index = 1, last = TryEvent(ControlInput(ControlMethod.VOLUME_BUTTONS, KeyCodes.VOLUME_UP.toString()), Command.NEXT))

    object NoActions : SettingsActions {
        override val versionName = "1.0.0"
        override val adPrivacyRequired = true
        override fun contact(attachDeviceInfo: Boolean, attachCrashReport: Boolean) = Unit
        override fun share() = Unit
        override fun rate() = Unit
        override fun moreApps() = Unit
        override fun licenses() = Unit
        override fun privacyPolicy() = Unit
        override fun adPrivacyChoices() = Unit
        override fun batteryOptimizationSettings() = Unit
    }

    @Composable fun Home(state: HomeUiState = home) = Framed(0) { HomeScreen(state, {}, HomeNav({}, {})) }

    @Composable fun SettingsHome() = Framed(1) { SettingsScreen(setOf(ControlMethod.VOLUME_BUTTONS, ControlMethod.BLUETOOTH), SettingsNav()) }

    @Composable fun Page(page: SettingsPage) = SettingsPageScreen(page, SettingsUiState(Settings(onboardingDone = true)), {}, NoActions, SettingsNav())

    @Composable fun Method(method: ControlMethod) = MethodScreen(
        when (method) {
            ControlMethod.VOICE -> MethodUiState(method, enabled = true, voice = VoiceUi(mapOf(Command.NEXT to 3, Command.LIKE to 1), recording = Command.LIKE))

            ControlMethod.AUTO_SCROLL -> MethodUiState(method, enabled = true)

            else -> MethodUiState(
                method,
                enabled = true,
                presses = DefaultBindings.standard,
                custom = mapOf(BindingKey(method, KeyCodes.VOLUME_DOWN.toString(), PressType.SINGLE) to Command.PREVIOUS),
                feed = tried,
            )
        },
        {},
        {},
    )

    @Composable fun Onboarding(step: OnboardingStep, done: Boolean = false) = OnboardingScreen(
        OnboardingUiState(step = step, feed = if (done) tried else TryState()),
    ) {}

    /** الشاشة داخل هيكل التطبيق: الخلفية ولوحة التبويبين. */
    @Composable private fun Framed(tab: Int, content: @Composable () -> Unit) = Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) { content() }
        val tabs = listOf(R.string.tab_home to DsR.drawable.ic_home, R.string.tab_settings to DsR.drawable.ic_settings)
        BottomDeck(tabs.mapIndexed { i, (label, icon) -> DeckTab(stringResource(label), icon, i == tab) {} })
    }
}
