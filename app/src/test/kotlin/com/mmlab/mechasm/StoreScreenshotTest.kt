package com.mmlab.mechasm

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import com.github.takahirom.roborazzi.captureRoboImage
import com.mmlab.mechasm.core.domain.control.ControlMethod
import com.mmlab.mechasm.designsystem.component.ArmorBackground
import com.mmlab.mechasm.designsystem.theme.OzTheme
import com.mmlab.mechasm.feature.onboarding.OnboardingStep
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

    private val screens = listOf("1_home", "2_try", "3_methods", "4_auto", "5_settings")

    private fun capture(lang: String, device: String) {
        var screen by mutableIntStateOf(0)
        compose.setContent {
            OzTheme(dark = true, reducedMotion = true) {
                ArmorBackground {
                    when (screen) {
                        0 -> Shots.Home()
                        1 -> Shots.Onboarding(OnboardingStep.TRY, done = true)
                        2 -> Shots.Method(ControlMethod.VOLUME_BUTTONS)
                        3 -> Shots.Method(ControlMethod.AUTO_SCROLL)
                        else -> Shots.SettingsHome()
                    }
                }
            }
        }
        screens.forEachIndexed { i, name ->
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
