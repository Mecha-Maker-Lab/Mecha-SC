package com.mmlab.supercontroller

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import com.github.takahirom.roborazzi.captureRoboImage
import com.mmlab.supercontroller.core.domain.repo.InterstitialState
import com.mmlab.supercontroller.core.domain.repo.Settings
import com.mmlab.supercontroller.designsystem.theme.OzTheme
import com.mmlab.supercontroller.feature.adbreak.AdBreakScreen
import com.mmlab.supercontroller.feature.adbreak.AdBreakUiState
import com.mmlab.supercontroller.feature.home.HomeScreen
import com.mmlab.supercontroller.feature.home.HomeUiState
import com.mmlab.supercontroller.feature.settings.SettingsActions
import com.mmlab.supercontroller.feature.settings.SettingsScreen
import com.mmlab.supercontroller.feature.settings.SettingsUiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

// لقطات مرجعية: عربي/إنجليزي × فاتح/أسود خالص/أسود ناعم، وخط 200%، وجهاز لوحي.
// Application عادي بدل SuperControllerApp حتى لا تعمل Hilt والإعلانات في الاختبار.
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi", application = Application::class)
class ScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private val home = HomeUiState(
        enabled = true,
        untilBreak = 37,
        adsAllowed = true,
        accessibilityEnabled = true,
        carName = "My Car",
        carConnected = true,
    )

    private object NoActions : SettingsActions {
        override val versionName = "1.0.0"
        override val adPrivacyRequired = true
        override fun contact(attachCrashReport: Boolean) = Unit
        override fun share() = Unit
        override fun moreApps() = Unit
        override fun licenses() = Unit
        override fun privacyPolicy() = Unit
        override fun adPrivacyChoices() = Unit
    }

    private fun shot(name: String, dark: Boolean = false, soft: Boolean = false, content: @Composable () -> Unit) {
        compose.setContent { OzTheme(dark = dark, softBlack = soft, reducedMotion = true) { content() } }
        compose.onNode(isRoot()).captureRoboImage("src/test/screenshots/$name.png")
    }

    @Composable private fun HomeShot(state: HomeUiState = home) = HomeScreen(state, {}, {}, {})

    @Composable private fun SettingsShot() = SettingsScreen(
        SettingsUiState(settings = Settings(carDeviceAddress = "00:11", carDeviceName = "My Car", onboardingDone = true)),
        {},
        {},
        NoActions,
    )

    @Test
    @Config(qualifiers = "+ar-ldrtl")
    fun home_ar_light() = shot("home_ar_light") { HomeShot() }

    @Test
    @Config(qualifiers = "+ar-ldrtl")
    fun home_ar_pureBlack() = shot("home_ar_pureBlack", dark = true) { HomeShot() }

    @Test
    @Config(qualifiers = "+ar-ldrtl")
    fun home_ar_softBlack() = shot("home_ar_softBlack", dark = true, soft = true) { HomeShot() }

    @Test
    @Config(qualifiers = "+en")
    fun home_en_light() = shot("home_en_light") { HomeShot() }

    @Test
    @Config(qualifiers = "+ar-ldrtl")
    fun home_ar_needsAccessibility() = shot("home_ar_needsAccessibility") {
        HomeShot(home.copy(accessibilityEnabled = false, carConnected = false, adsAllowed = false))
    }

    @Test
    @Config(qualifiers = "+ar-ldrtl")
    fun settings_ar_light() = shot("settings_ar_light") { SettingsShot() }

    @Test
    @Config(qualifiers = "+en")
    fun settings_en_pureBlack() = shot("settings_en_pureBlack", dark = true) { SettingsShot() }

    @Test
    @Config(qualifiers = "+ar-ldrtl", fontScale = 2.0f)
    fun settings_ar_font200() = shot("settings_ar_font200") { SettingsShot() }

    @Test
    @Config(qualifiers = "+ar-ldrtl-w1280dp-h800dp-land-mdpi")
    fun home_ar_tablet() = shot("home_ar_tablet") { HomeShot() }

    @Test
    @Config(qualifiers = "+en")
    fun adbreak_en_light() = shot("adbreak_en_light") {
        AdBreakScreen(AdBreakUiState(InterstitialState.READY), {}, {})
    }

    @Test
    @Config(qualifiers = "+ar-ldrtl")
    fun adbreak_ar_softBlack() = shot("adbreak_ar_softBlack", dark = true, soft = true) {
        AdBreakScreen(AdBreakUiState(InterstitialState.READY), {}, {})
    }

    @Test
    @Config(qualifiers = "+ar-ldrtl")
    fun adbreak_ar_unavailable() = shot("adbreak_ar_unavailable") {
        AdBreakScreen(AdBreakUiState(InterstitialState.UNAVAILABLE), {}, {})
    }
}
