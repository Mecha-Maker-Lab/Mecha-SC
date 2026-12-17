package com.mmlab.oztok

import android.app.Application
import androidx.compose.runtime.Composable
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

// لقطات مرجعية: عربي/إنجليزي × فاتح/أسود خالص/أسود ناعم، وخط 200%، وجهاز لوحي.
// Application عادي بدل OzTokApp حتى لا تعمل Hilt والإعلانات في الاختبار.
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi", application = Application::class)
class ScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private val home = HomeUiState(
        enabled = true,
        balance = BalanceView(loaded = true, planId = "free", remaining = 37, quota = 50, nextResetMillis = 1_767_830_400_000, isSubscriber = false),
        planNames = mapOf("en" to "Free", "ar" to "مجانية"),
        rewardScrolls = 10,
        accessibilityEnabled = true,
        carName = "My Car",
        carConnected = true,
    )

    private object NoActions : SettingsActions {
        override val versionName = "1.0.0"
        override val adPrivacyRequired = true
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

    private fun shot(name: String, dark: Boolean = false, soft: Boolean = false, content: @Composable () -> Unit) {
        compose.setContent { OzTheme(dark = dark, softBlack = soft, reducedMotion = true) { content() } }
        compose.onNode(isRoot()).captureRoboImage("src/test/screenshots/$name.png")
    }

    @Composable private fun HomeShot(state: HomeUiState = home) = HomeScreen(state, {}, {}, {}, {}, {})

    @Composable private fun SettingsShot() = SettingsScreen(
        SettingsUiState(settings = Settings(carDeviceAddress = "00:11", carDeviceName = "My Car", onboardingDone = true)),
        {},
        {},
        NoActions,
    )

    @Composable private fun SubscriptionShot() = SubscriptionScreen(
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
        HomeShot(home.copy(accessibilityEnabled = false, carConnected = false, balance = home.balance.copy(remaining = 0)))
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
    @Config(qualifiers = "+ar-ldrtl")
    fun subscription_ar_light() = shot("subscription_ar_light") { SubscriptionShot() }

    @Test
    @Config(qualifiers = "+en")
    fun rewarded_en_light() = shot("rewarded_en_light") {
        RewardedScreen(RewardedUiState(RewardedPhase.OFFER, rewardScrolls = 10), {}, {}, {})
    }

    @Test
    @Config(qualifiers = "+ar-ldrtl")
    fun rewarded_ar_softBlack() = shot("rewarded_ar_softBlack", dark = true, soft = true) {
        RewardedScreen(RewardedUiState(RewardedPhase.OFFER, rewardScrolls = 10), {}, {}, {})
    }
}
