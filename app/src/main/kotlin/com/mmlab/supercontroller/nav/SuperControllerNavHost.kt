package com.mmlab.supercontroller.nav

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.mmlab.supercontroller.feature.adbreak.AdBreakRoute as AdBreakScreenRoute
import com.mmlab.supercontroller.feature.home.HomeRoute as HomeScreenRoute
import com.mmlab.supercontroller.feature.onboarding.OnboardingRoute as OnboardingScreenRoute
import com.mmlab.supercontroller.feature.settings.SettingsActions
import com.mmlab.supercontroller.feature.settings.SettingsRoute as SettingsScreenRoute

/**
 * @param onAdBreakFinished اكتملت الاستراحة الإعلانية: يعيد النشاط المستخدم إلى TikTok.
 */
@Composable
fun SuperControllerNavHost(
    nav: NavHostController,
    startOnboarding: Boolean,
    settingsActions: SettingsActions,
    onAdBreakFinished: () -> Unit,
    banner: @Composable () -> Unit,
) {
    NavHost(nav, startDestination = if (startOnboarding) OnboardingRoute else HomeRoute) {
        composable<OnboardingRoute> {
            OnboardingScreenRoute(onDone = {
                nav.navigate(HomeRoute) { popUpTo<OnboardingRoute> { inclusive = true } }
            })
        }
        composable<HomeRoute> {
            HomeScreenRoute(
                onSettings = { nav.navigate(SettingsRoute) { launchSingleTop = true } },
                banner = banner,
            )
        }
        composable<SettingsRoute> { SettingsScreenRoute(onBack = { nav.popBackStack() }, actions = settingsActions) }
        composable<AdBreakRoute> {
            AdBreakScreenRoute(
                onBack = { nav.popBackStack() },
                onFinished = {
                    nav.popBackStack()
                    onAdBreakFinished()
                },
            )
        }
    }
}
