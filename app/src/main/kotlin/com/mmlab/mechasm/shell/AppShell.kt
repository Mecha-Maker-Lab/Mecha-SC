package com.mmlab.mechasm.shell

import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.toRoute
import com.mmlab.mechasm.R
import com.mmlab.mechasm.designsystem.R as DsR
import com.mmlab.mechasm.designsystem.component.ArmorBackground
import com.mmlab.mechasm.designsystem.component.BottomDeck
import com.mmlab.mechasm.designsystem.component.DeckTab
import com.mmlab.mechasm.designsystem.component.SideDeck
import com.mmlab.mechasm.designsystem.theme.Motion
import com.mmlab.mechasm.designsystem.theme.Oz
import com.mmlab.mechasm.feature.adbreak.AdBreakRoute as AdBreakScreen
import com.mmlab.mechasm.feature.home.HomeNav
import com.mmlab.mechasm.feature.home.HomeRoute as HomeScreen
import com.mmlab.mechasm.feature.onboarding.OnboardingRoute as OnboardingScreen
import com.mmlab.mechasm.feature.settings.MethodRoute as MethodScreen
import com.mmlab.mechasm.feature.settings.SettingsActions
import com.mmlab.mechasm.feature.settings.SettingsNav
import com.mmlab.mechasm.feature.settings.SettingsPage
import com.mmlab.mechasm.feature.settings.SettingsPageRoute as SettingsPageScreen
import com.mmlab.mechasm.feature.settings.SettingsRoute as SettingsScreen
import com.mmlab.mechasm.nav.AdBreakRoute
import com.mmlab.mechasm.nav.HomeTab
import com.mmlab.mechasm.nav.MethodRoute
import com.mmlab.mechasm.nav.OnboardingRoute
import com.mmlab.mechasm.nav.PermissionsRoute
import com.mmlab.mechasm.nav.SettingsPageRoute
import com.mmlab.mechasm.nav.SettingsTab
import com.mmlab.mechasm.readiness.PermissionsScreen
import kotlin.reflect.KClass

/** تبويب: مسار + أيقونة + عنوان. */
private data class Tab(val route: Any, val type: KClass<*>, val icon: Int, val label: Int)

private val tabs = listOf(
    Tab(HomeTab, HomeTab::class, DsR.drawable.ic_home, R.string.tab_home),
    Tab(SettingsTab, SettingsTab::class, DsR.drawable.ic_settings, R.string.tab_settings),
)

/** ما يحتاجه الهيكل من النشاط. */
data class ShellCallbacks(
    val settingsActions: SettingsActions,
    /** تنبيهات أسفل الشاشة: تحديث جاهز، أو الوضع الآمن. */
    val notices: @Composable () -> Unit,
    /** اكتملت الاستراحة الإعلانية: نعود للتطبيق المتحكَّم به. */
    val onAdBreakFinished: () -> Unit,
)

/** الهيكل: خلفية الدرع خلف كل الشاشات، والتبويبان أسفل الهاتف أو على جانب الشاشات العريضة. */
@Composable
fun AppShell(nav: NavHostController, startOnboarding: Boolean, cb: ShellCallbacks) {
    val entry by nav.currentBackStackEntryAsState()
    val dest = entry?.destination
    val onTab = tabs.any { dest.isOn(it.type) }
    val wide = LocalConfiguration.current.screenWidthDp >= WIDE_DP
    val deck = tabs.map { t -> DeckTab(stringResource(t.label), t.icon, dest.isOn(t.type)) { nav.goTab(t.route) } }
    ArmorBackground(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxSize()) {
            if (onTab && wide) SideDeck(deck)
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Box(Modifier.weight(1f)) { Graph(nav, startOnboarding, cb) }
                if (onTab) cb.notices()
                if (onTab && !wide) BottomDeck(deck)
            }
        }
    }
}

@Composable
private fun Graph(nav: NavHostController, startOnboarding: Boolean, cb: ShellCallbacks) {
    val reduced = Oz.reducedMotion
    val back: () -> Unit = { nav.popBackStack() }
    val settingsNav = SettingsNav(
        onBack = back,
        onPage = { nav.navigate(SettingsPageRoute(it.name)) },
        onMethod = { nav.navigate(MethodRoute(it.name)) },
        onPermissions = { nav.navigate(PermissionsRoute) },
    )
    NavHost(
        nav,
        startDestination = if (startOnboarding) OnboardingRoute else HomeTab,
        // الشاشات تنزلق كأبواب مدرّعة؛ ومع إيقاف الحركة تتبدّل فورًا
        enterTransition = { if (reduced) EnterTransition.None else slideIntoContainer(SlideDirection.Start, Motion.medium()) },
        exitTransition = { if (reduced) ExitTransition.None else slideOutOfContainer(SlideDirection.Start, Motion.medium()) },
        popEnterTransition = { if (reduced) EnterTransition.None else slideIntoContainer(SlideDirection.End, Motion.medium()) },
        popExitTransition = { if (reduced) ExitTransition.None else slideOutOfContainer(SlideDirection.End, Motion.medium()) },
    ) {
        composable<OnboardingRoute> {
            OnboardingScreen(onDone = { nav.navigate(HomeTab) { popUpTo<OnboardingRoute> { inclusive = true } } })
        }
        composable<HomeTab> { HomeScreen(HomeNav(onPermissions = { nav.navigate(PermissionsRoute) }, onMethods = { nav.goTab(SettingsTab) })) }
        composable<SettingsTab> { SettingsScreen(settingsNav) }
        composable<SettingsPageRoute> { SettingsPageScreen(SettingsPage.of(it.toRoute<SettingsPageRoute>().page), cb.settingsActions, settingsNav) }
        composable<MethodRoute> { MethodScreen(onBack = back) }
        composable<PermissionsRoute> { PermissionsScreen(onBack = back) }
        composable<AdBreakRoute> {
            AdBreakScreen(
                onBack = back,
                onFinished = {
                    nav.popBackStack()
                    cb.onAdBreakFinished()
                },
            )
        }
    }
}

private fun NavDestination?.isOn(type: KClass<*>): Boolean = this?.hierarchy?.any { it.hasRoute(type) } == true

/** التنقل بين التبويبات يحفظ حالة كل تبويب ولا يكدّس الشاشات. */
private fun NavHostController.goTab(route: Any) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

private const val WIDE_DP = 600
