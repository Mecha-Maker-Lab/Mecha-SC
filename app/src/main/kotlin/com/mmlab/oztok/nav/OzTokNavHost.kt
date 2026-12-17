package com.mmlab.oztok.nav

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.mmlab.oztok.feature.home.HomeRoute as HomeScreenRoute
import com.mmlab.oztok.feature.onboarding.OnboardingRoute as OnboardingScreenRoute
import com.mmlab.oztok.feature.rewarded.RewardedRoute as RewardedScreenRoute
import com.mmlab.oztok.feature.settings.SettingsActions
import com.mmlab.oztok.feature.settings.SettingsRoute as SettingsScreenRoute
import com.mmlab.oztok.feature.subscription.SubscriptionRoute as SubscriptionScreenRoute

@Composable
fun OzTokNavHost(
    nav: NavHostController,
    startOnboarding: Boolean,
    settingsActions: SettingsActions,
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
                onSubscribe = { nav.navigate(SubscriptionRoute) { launchSingleTop = true } },
                onWatchAd = { nav.navigate(RewardedRoute) { launchSingleTop = true } },
                banner = banner,
            )
        }
        composable<SettingsRoute> { SettingsScreenRoute(onBack = { nav.popBackStack() }, actions = settingsActions) }
        composable<SubscriptionRoute> { SubscriptionScreenRoute(onBack = { nav.popBackStack() }) }
        composable<RewardedRoute> {
            RewardedScreenRoute(
                onBack = { nav.popBackStack() },
                onSubscribe = { nav.navigate(SubscriptionRoute) { popUpTo<RewardedRoute> { inclusive = true } } },
            )
        }
    }
}
