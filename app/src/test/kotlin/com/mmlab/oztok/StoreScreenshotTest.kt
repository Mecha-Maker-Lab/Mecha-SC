package com.mmlab.oztok

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import com.github.takahirom.roborazzi.captureRoboImage
import com.mmlab.oztok.core.domain.plan.Plan
import com.mmlab.oztok.core.domain.plan.ResetPeriod
import com.mmlab.oztok.core.domain.repo.BalanceView
import com.mmlab.oztok.core.domain.repo.ProductPrice
import com.mmlab.oztok.core.domain.repo.Settings
import com.mmlab.oztok.designsystem.theme.OzTheme
import com.mmlab.oztok.feature.home.HomeScreen
import com.mmlab.oztok.feature.home.HomeUiState
import com.mmlab.oztok.feature.rewarded.RewardedPhase
import com.mmlab.oztok.feature.rewarded.RewardedScreen
import com.mmlab.oztok.feature.rewarded.RewardedUiState
import com.mmlab.oztok.feature.settings.SettingsActions
import com.mmlab.oztok.feature.settings.SettingsScreen
import com.mmlab.oztok.feature.settings.SettingsUiState
import com.mmlab.oztok.feature.subscription.SubscriptionScreen
import com.mmlab.oztok.feature.subscription.SubscriptionUiState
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
        override fun manageSubscription() = Unit
        override fun contact(attachCrashReport: Boolean) = Unit
        override fun share() = Unit
        override fun moreApps() = Unit
        override fun licenses() = Unit
        override fun privacyPolicy() = Unit
        override fun adPrivacyChoices() = Unit
    }

    private val plans = listOf(
        Plan("free", 50, ResetPeriod.WEEKLY, null, mapOf("en" to "Free", "ar" to "مجانية")),
        Plan("plus", 1000, ResetPeriod.MONTHLY, "oztok_plus_monthly", mapOf("en" to "Plus", "ar" to "بلس")),
        Plan("pro", null, ResetPeriod.MONTHLY, "oztok_pro_monthly", mapOf("en" to "Unlimited", "ar" to "بلا حد")),
    )

    private fun capture(lang: String, device: String) {
        var screen by mutableIntStateOf(0)
        compose.setContent {
            OzTheme(dark = false, reducedMotion = true) {
                when (screen) {
                    0 -> HomeScreen(
                        HomeUiState(
                            balance = BalanceView(true, "free", 42, 50, 1_767_830_400_000, false),
                            planNames = mapOf("en" to "Free", "ar" to "مجانية"),
                            rewardScrolls = 10,
                            carName = "My Car",
                            carConnected = true,
                        ),
                        {},
                        {},
                        {},
                        {},
                        {},
                    )

                    1 -> RewardedScreen(RewardedUiState(RewardedPhase.OFFER, 10), {}, {}, {})

                    2 -> SubscriptionScreen(
                        SubscriptionUiState(
                            loading = false,
                            plans = plans,
                            prices = mapOf(
                                "oztok_plus_monthly" to ProductPrice("oztok_plus_monthly", "$1.99", "P1M"),
                                "oztok_pro_monthly" to ProductPrice("oztok_pro_monthly", "$3.99", "P1M"),
                            ),
                        ),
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
        listOf("1_home", "2_rewarded", "3_plans", "4_settings").forEachIndexed { i, name ->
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
