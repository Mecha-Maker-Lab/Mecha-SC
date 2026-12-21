package com.mmlab.supercontroller

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.mmlab.supercontroller.core.domain.repo.InterstitialState
import com.mmlab.supercontroller.designsystem.component.WallBreakIntro
import com.mmlab.supercontroller.designsystem.theme.OzTheme
import com.mmlab.supercontroller.feature.adbreak.AdBreakScreen
import com.mmlab.supercontroller.feature.adbreak.AdBreakUiState
import com.mmlab.supercontroller.feature.devices.PcTab
import com.mmlab.supercontroller.feature.onboarding.OnboardingScreen
import com.mmlab.supercontroller.feature.onboarding.OnboardingStep
import com.mmlab.supercontroller.feature.onboarding.OnboardingUiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

// لقطات مرجعية: عربي (RTL) وأردو (RTL) وإنجليزي × فاتح/كحلي ليلي/أسود خالص/تباين عالٍ، وخط 200%، ولوحي.
// Application عادي بدل SuperControllerApp حتى لا تعمل Hilt والإعلانات في الاختبار.
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi", application = Application::class)
class ScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private fun shot(name: String, dark: Boolean = false, navy: Boolean = true, hc: Boolean = false, content: @Composable () -> Unit) {
        compose.setContent { OzTheme(dark = dark, navy = navy, highContrast = hc, reducedMotion = true) { content() } }
        compose.onNode(isRoot()).captureRoboImage("src/test/screenshots/$name.png")
    }

    // صفحة طويلة لتظهر بطاقة الحساب والمزامنة
    @Test
    @Config(qualifiers = "ar-ldrtl-w411dp-h2200dp-xxhdpi")
    fun settings_sync_ar_light() = shot("settings_sync_ar_light") { Shots.SettingsSync() }

    // النافذة خارج شجرة الجذر: لقطة الشاشة كلها
    @Test
    @Config(qualifiers = "+ar-ldrtl")
    @OptIn(com.github.takahirom.roborazzi.ExperimentalRoborazziApi::class)
    fun tv_remote_ar_light() {
        compose.setContent { OzTheme(dark = false, navy = true, highContrast = false, reducedMotion = true) { Shots.TvRemote() } }
        captureScreenRoboImage("src/test/screenshots/tv_remote_ar_light.png")
    }

    @Test
    @Config(qualifiers = "+ar-ldrtl")
    @OptIn(com.github.takahirom.roborazzi.ExperimentalRoborazziApi::class)
    fun pc_touchpad_ar_light() {
        compose.setContent { OzTheme(dark = false, navy = true, highContrast = false, reducedMotion = true) { Shots.PcPanel(PcTab.TOUCHPAD) } }
        captureScreenRoboImage("src/test/screenshots/pc_touchpad_ar_light.png")
    }

    // المرحلة الأخيرة من المقدمة: العنوان البراق في منتصف عبور الضوء، والاسم بالعربية تحته
    @Test
    @Config(qualifiers = "+ar-ldrtl")
    fun intro_title_ar() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            OzTheme(dark = true, navy = false, highContrast = false, reducedMotion = false) {
                WallBreakIntro("intro", stringResource(R.string.app_name), stringResource(R.string.splash_subtitle)) {}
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
    fun devices_ar_light() = shot("devices_ar_light") { Shots.Devices() }

    @Test
    @Config(qualifiers = "+en")
    fun devices_en_navy() = shot("devices_en_navy", dark = true) { Shots.Devices() }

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
    @Config(qualifiers = "+ar-ldrtl")
    fun home_ar_needsAccessibility() = shot("home_ar_needsAccessibility") {
        Shots.Home(Shots.home.copy(accessibilityEnabled = false, carConnected = false, adsAllowed = false))
    }

    @Test
    @Config(qualifiers = "+ar-ldrtl-w1280dp-h800dp-land-mdpi")
    fun home_ar_tablet() = shot("home_ar_tablet") { Shots.Home() }

    @Test
    @Config(qualifiers = "+ar-ldrtl")
    fun automations_ar_light() = shot("automations_ar_light") { Shots.Automations() }

    @Test
    @Config(qualifiers = "+ur-ldrtl")
    fun automations_ur_navy() = shot("automations_ur_navy", dark = true) { Shots.Automations() }

    @Test
    @Config(qualifiers = "+ar-ldrtl")
    fun store_ar_light() = shot("store_ar_light") { Shots.Store() }

    @Test
    @Config(qualifiers = "+ar-ldrtl")
    fun settings_ar_light() = shot("settings_ar_light") { Shots.Settings() }

    @Test
    @Config(qualifiers = "+en")
    fun settings_en_pureBlack() = shot("settings_en_pureBlack", dark = true, navy = false) { Shots.Settings() }

    @Test
    @Config(qualifiers = "+ar-ldrtl", fontScale = 2.0f)
    fun settings_ar_font200() = shot("settings_ar_font200") { Shots.Settings() }

    @Test
    @Config(qualifiers = "+ar-ldrtl")
    fun onboarding_ar_goal() = shot("onboarding_ar_goal") { OnboardingScreen(OnboardingUiState(step = OnboardingStep.GOAL)) {} }

    @Test
    @Config(qualifiers = "+ar-ldrtl")
    fun onboarding_ar_access() = shot("onboarding_ar_access") { OnboardingScreen(OnboardingUiState(step = OnboardingStep.ACCESSIBILITY)) {} }

    @Test
    @Config(qualifiers = "+en")
    fun adbreak_en_light() = shot("adbreak_en_light") { AdBreakScreen(AdBreakUiState(InterstitialState.READY), {}, {}) }

    @Test
    @Config(qualifiers = "+ar-ldrtl")
    fun adbreak_ar_unavailable() = shot("adbreak_ar_unavailable", dark = true) { AdBreakScreen(AdBreakUiState(InterstitialState.UNAVAILABLE), {}, {}) }

    private companion object {
        // نهاية تكسّر الجدار وظهور العلامة واختفائها (3900ms) + منتصف عبور الضوء الأول
        const val INTRO_TITLE_MS = 4550L
    }
}
