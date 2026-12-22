package com.mmlab.mechasm

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import com.github.takahirom.roborazzi.captureRoboImage
import com.mmlab.mechasm.core.domain.control.ControlMethod
import com.mmlab.mechasm.core.domain.repo.InterstitialState
import com.mmlab.mechasm.designsystem.component.ArmorBackground
import com.mmlab.mechasm.designsystem.component.WallBreakIntro
import com.mmlab.mechasm.designsystem.theme.OzTheme
import com.mmlab.mechasm.feature.adbreak.AdBreakScreen
import com.mmlab.mechasm.feature.adbreak.AdBreakUiState
import com.mmlab.mechasm.feature.onboarding.OnboardingStep
import com.mmlab.mechasm.feature.settings.SettingsPage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

// لقطات مرجعية: عربي (RTL) وأردو (RTL) وإنجليزي × فاتح/كحلي ليلي/أسود خالص/تباين عالٍ، وخط 200%، ولوحي.
// Application عادي بدل MechaSmApp حتى لا تعمل Hilt والإعلانات في الاختبار.
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi", application = Application::class)
class ScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private fun shot(name: String, dark: Boolean = false, navy: Boolean = true, hc: Boolean = false, content: @Composable () -> Unit) {
        compose.setContent { OzTheme(dark = dark, navy = navy, highContrast = hc, reducedMotion = true) { ArmorBackground { content() } } }
        compose.onNode(isRoot()).captureRoboImage("src/test/screenshots/$name.png")
    }

    // المرحلة الأخيرة من المقدمة: العنوان البراق في منتصف عبور الضوء، والاسم بالعربية تحته
    @Test
    @Config(qualifiers = "+ar-ldrtl")
    fun intro_title_ar() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            OzTheme(dark = true, navy = false, highContrast = false, reducedMotion = false) {
                WallBreakIntro("intro", stringResource(R.string.app_name), stringResource(R.string.splash_subtitle), stringResource(R.string.splash_tagline)) {}
            }
        }
        compose.mainClock.advanceTimeBy(INTRO_TITLE_MS)
        compose.onNode(isRoot()).captureRoboImage("src/test/screenshots/intro_title_ar.png")
    }

    @Test
    @Config(qualifiers = "+ar-ldrtl")
    fun home_ar_light() = shot("home_ar_light") { Shots.Home() }

    @Test
    @Config(qualifiers = "+ar-ldrtl")
    fun home_ar_navy() = shot("home_ar_navy", dark = true) { Shots.Home() }

    @Test
    @Config(qualifiers = "+ar-ldrtl")
    fun home_ar_pureBlack() = shot("home_ar_pureBlack", dark = true, navy = false) { Shots.Home() }

    @Test
    @Config(qualifiers = "+ar-ldrtl")
    fun home_ar_highContrast() = shot("home_ar_highContrast", hc = true) { Shots.Home() }

    @Test
    @Config(qualifiers = "+en")
    fun home_en_light() = shot("home_en_light") { Shots.Home() }

    @Test
    @Config(qualifiers = "+ur-ldrtl")
    fun home_ur_light() = shot("home_ur_light") { Shots.Home() }

    @Test
    @Config(qualifiers = "ar-ldrtl-w411dp-h1700dp-xxhdpi")
    fun home_ar_full() = shot("home_ar_full") { Shots.Home() }

    @Test
    @Config(qualifiers = "+ar-ldrtl")
    fun home_ar_needsPermission() = shot("home_ar_needsPermission") { Shots.Home(Shots.home.copy(accessibilityEnabled = false, powered = false)) }

    @Test
    @Config(qualifiers = "+ar-ldrtl-w1280dp-h800dp-land-mdpi")
    fun home_ar_tablet() = shot("home_ar_tablet") { Shots.Home() }

    @Test
    @Config(qualifiers = "+ar-ldrtl")
    fun settings_ar_light() = shot("settings_ar_light") { Shots.SettingsHome() }

    @Test
    @Config(qualifiers = "+en")
    fun settings_en_navy() = shot("settings_en_navy", dark = true) { Shots.SettingsHome() }

    @Test
    @Config(qualifiers = "+ar-ldrtl", fontScale = 2.0f)
    fun settings_ar_font200() = shot("settings_ar_font200") { Shots.SettingsHome() }

    @Test
    @Config(qualifiers = "+ar-ldrtl")
    fun settings_ar_look() = shot("settings_ar_look", dark = true) { Shots.Page(SettingsPage.LOOK) }

    @Test
    @Config(qualifiers = "+ar-ldrtl")
    fun settings_ar_help() = shot("settings_ar_help") { Shots.Page(SettingsPage.HELP) }

    @Test
    @Config(qualifiers = "+ar-ldrtl")
    fun settings_ar_privacy() = shot("settings_ar_privacy") { Shots.Page(SettingsPage.PRIVACY) }

    @Test
    @Config(qualifiers = "+ar-ldrtl")
    fun settings_ar_faq() = shot("settings_ar_faq") { Shots.Page(SettingsPage.FAQ) }

    @Test
    @Config(qualifiers = "ar-ldrtl-w411dp-h1200dp-xxhdpi")
    fun method_ar_volume() = shot("method_ar_volume") { Shots.Method(ControlMethod.VOLUME_BUTTONS) }

    @Test
    @Config(qualifiers = "+ar-ldrtl")
    fun method_ar_voice() = shot("method_ar_voice") { Shots.Method(ControlMethod.VOICE) }

    @Test
    @Config(qualifiers = "+en")
    fun method_en_autoScroll() = shot("method_en_autoScroll", dark = true) { Shots.Method(ControlMethod.AUTO_SCROLL) }

    @Test
    @Config(qualifiers = "+ar-ldrtl")
    fun onboarding_ar_method() = shot("onboarding_ar_method") { Shots.Onboarding(OnboardingStep.METHOD) }

    @Test
    @Config(qualifiers = "+ar-ldrtl")
    fun onboarding_ar_permission() = shot("onboarding_ar_permission") { Shots.Onboarding(OnboardingStep.PERMISSION) }

    @Test
    @Config(qualifiers = "+ar-ldrtl")
    fun onboarding_ar_try() = shot("onboarding_ar_try") { Shots.Onboarding(OnboardingStep.TRY) }

    @Test
    @Config(qualifiers = "+ar-ldrtl")
    fun onboarding_ar_tryDone() = shot("onboarding_ar_tryDone", dark = true) { Shots.Onboarding(OnboardingStep.TRY, done = true) }

    @Test
    @Config(qualifiers = "+ja")
    fun onboarding_ja_method() = shot("onboarding_ja_method") { Shots.Onboarding(OnboardingStep.METHOD) }

    @Test
    @Config(qualifiers = "+en")
    fun adbreak_en_light() = shot("adbreak_en_light") { AdBreakScreen(AdBreakUiState(InterstitialState.READY), {}, {}) }

    @Test
    @Config(qualifiers = "+ar-ldrtl")
    fun adbreak_ar_unavailable() = shot("adbreak_ar_unavailable", dark = true) { AdBreakScreen(AdBreakUiState(InterstitialState.UNAVAILABLE), {}, {}) }

    private companion object {
        // نهاية تكسّر الجدار وظهور العلامة واختفائها (3900ms) + منتصف عبور الضوء الأول
        const val INTRO_TITLE_MS = 5000L
    }
}
