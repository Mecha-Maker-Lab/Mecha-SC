package com.mmlab.supercontroller

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import com.github.takahirom.roborazzi.captureRoboImage
import com.mmlab.supercontroller.core.domain.repo.Settings
import com.mmlab.supercontroller.designsystem.theme.OzTheme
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

/**
 * لقطات المتجر الخام: الشاشات الحقيقية نفسها بلا تعديل، لكل لغة ولكل مقاس (هاتف، لوحي 7 و10 بوصات).
 * يؤطرها `tools/store_assets.py` بإطار بألوان التطبيق مع تعليق تسويقي قصير.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = Application::class)
class StoreScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private object NoActions : SettingsActions {
        override val versionName = "1.0.0"
        override val adPrivacyRequired = false
        override fun contact(attachCrashReport: Boolean) = Unit
        override fun share() = Unit
        override fun moreApps() = Unit
        override fun licenses() = Unit
        override fun privacyPolicy() = Unit
        override fun adPrivacyChoices() = Unit
    }

    private fun capture(lang: String, device: String) {
        var screen by mutableIntStateOf(0)
        compose.setContent {
            OzTheme(dark = false, reducedMotion = true) {
                when (screen) {
                    0 -> HomeScreen(
                        HomeUiState(untilBreak = 42, adsAllowed = true, carName = "My Car", carConnected = true),
                        {},
                        {},
                        {},
                    )

                    else -> SettingsScreen(
                        SettingsUiState(settings = Settings(carDeviceAddress = "00:11", carDeviceName = "My Car", onboardingDone = true)),
                        {},
                        {},
                        NoActions,
                    )
                }
            }
        }
        listOf("1_home", "2_settings").forEachIndexed { i, name ->
            screen = i
            compose.waitForIdle()
            compose.onNode(isRoot()).captureRoboImage("src/test/store/$lang/$device/$name.png")
        }
    }

    @Test
    @Config(qualifiers = "ar-ldrtl-w360dp-h640dp-xxhdpi")
    fun ar_phone() = capture("ar", "phone")

    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun en_phone() = capture("en", "phone")

    @Test
    @Config(qualifiers = "ar-ldrtl-w600dp-h960dp-xhdpi")
    fun ar_tablet7() = capture("ar", "tablet7")

    @Test
    @Config(qualifiers = "en-w600dp-h960dp-xhdpi")
    fun en_tablet7() = capture("en", "tablet7")

    @Test
    @Config(qualifiers = "ar-ldrtl-w800dp-h1280dp-xhdpi")
    fun ar_tablet10() = capture("ar", "tablet10")

    @Test
    @Config(qualifiers = "en-w800dp-h1280dp-xhdpi")
    fun en_tablet10() = capture("en", "tablet10")
}
