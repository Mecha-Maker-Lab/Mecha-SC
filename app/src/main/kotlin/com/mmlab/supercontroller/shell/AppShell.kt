package com.mmlab.supercontroller.shell

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import com.mmlab.supercontroller.R
import com.mmlab.supercontroller.designsystem.R as DsR
import com.mmlab.supercontroller.designsystem.theme.Oz
import com.mmlab.supercontroller.designsystem.theme.Spacing
import com.mmlab.supercontroller.devices.DevicesHost
import com.mmlab.supercontroller.driving.DrivingRoute as DrivingScreen
import com.mmlab.supercontroller.feature.adbreak.AdBreakRoute as AdBreakScreen
import com.mmlab.supercontroller.feature.automations.AutomationsNav
import com.mmlab.supercontroller.feature.automations.AutomationsRoute as AutomationsScreen
import com.mmlab.supercontroller.feature.automations.EditorRoute as EditorScreen
import com.mmlab.supercontroller.feature.home.HomeNav
import com.mmlab.supercontroller.feature.home.HomeRoute as HomeScreen
import com.mmlab.supercontroller.feature.home.MethodRoute as MethodScreen
import com.mmlab.supercontroller.feature.onboarding.OnboardingRoute as OnboardingScreen
import com.mmlab.supercontroller.feature.settings.SettingsActions
import com.mmlab.supercontroller.feature.settings.SettingsRoute as SettingsScreen
import com.mmlab.supercontroller.feature.store.StoreRoute as StoreScreen
import com.mmlab.supercontroller.mika.MikaPanel
import com.mmlab.supercontroller.nav.AdBreakRoute
import com.mmlab.supercontroller.nav.AutomationsTab
import com.mmlab.supercontroller.nav.ControlTab
import com.mmlab.supercontroller.nav.DevicesRoute
import com.mmlab.supercontroller.nav.DrivingRoute
import com.mmlab.supercontroller.nav.EditorRoute
import com.mmlab.supercontroller.nav.MethodRoute
import com.mmlab.supercontroller.nav.OnboardingRoute
import com.mmlab.supercontroller.nav.ReadinessRoute
import com.mmlab.supercontroller.nav.SearchRoute
import com.mmlab.supercontroller.nav.SettingsTab
import com.mmlab.supercontroller.nav.StoreTab
import com.mmlab.supercontroller.readiness.ReadinessRoute as ReadinessScreen
import com.mmlab.supercontroller.search.SearchRoute as SearchScreen
import com.mmlab.supercontroller.search.SearchTarget
import kotlin.reflect.KClass

/** تبويب أعلى: مسار + أيقونة + عنوان. */
private data class Tab(val route: Any, val type: KClass<*>, val icon: Int, val label: Int)

private val phoneTabs = listOf(
    Tab(ControlTab, ControlTab::class, DsR.drawable.ic_control, R.string.tab_control),
    Tab(AutomationsTab, AutomationsTab::class, DsR.drawable.ic_bolt, R.string.tab_automations),
    Tab(StoreTab, StoreTab::class, DsR.drawable.ic_store, R.string.tab_store),
    Tab(SettingsTab, SettingsTab::class, DsR.drawable.ic_settings, R.string.tab_settings),
)

/** التلفاز: التحكم (الحالة) والأتمتة (عرض وتشغيل) والإعدادات فقط؛ لا شراء على التلفاز. */
private val tvTabs = phoneTabs.filter { it.route != StoreTab }

/** ما يحتاجه الهيكل من النشاط. */
data class ShellCallbacks(
    val settingsActions: SettingsActions,
    val banner: @Composable () -> Unit,
    /** بعد حفظ أتمتة جديدة: إعلان بيني إن كانت الإعلانات فعّالة. */
    val onNewAutomationSaved: () -> Unit,
    /** اكتملت الاستراحة الإعلانية: نعود للتطبيق المتحكَّم به. */
    val onAdBreakFinished: () -> Unit,
    val onEntitlementChanged: () -> Unit,
    /** أجهزة Bluetooth المقترنة لمحرر الأتمتة. */
    val pairedDevices: () -> List<com.mmlab.supercontroller.core.control.PairedDevice>,
)

/**
 * الهيكل: شريط سفلي على الهاتف، وشريط جانبي على الشاشات العريضة، وشريط جانبي يعمل بالأسهم على التلفاز.
 * زر ميكا وزر البحث يظهران فوق كل التبويبات.
 */
@Composable
fun AppShell(nav: NavHostController, startOnboarding: Boolean, cb: ShellCallbacks) {
    val entry by nav.currentBackStackEntryAsState()
    val dest = entry?.destination
    val tv = (LocalConfiguration.current.uiMode and Configuration.UI_MODE_TYPE_MASK) == Configuration.UI_MODE_TYPE_TELEVISION
    val tabs = if (tv) tvTabs else phoneTabs
    val onTab = tabs.any { t -> dest.isOn(t.type) }
    var mika by rememberSaveable { mutableStateOf(false) }
    val type = when {
        !onTab -> NavigationSuiteType.None
        tv -> NavigationSuiteType.NavigationRail
        else -> NavigationSuiteScaffoldDefaults.calculateFromAdaptiveInfo(currentWindowAdaptiveInfo())
    }
    val c = Oz.colors
    NavigationSuiteScaffold(
        navigationSuiteItems = {
            tabs.forEach { t ->
                item(
                    selected = dest.isOn(t.type),
                    onClick = { nav.goTab(t.route) },
                    // الأيقونة مع العنوان دائمًا
                    icon = { Icon(painterResource(t.icon), null) },
                    label = { Text(stringResource(t.label)) },
                    alwaysShowLabel = true,
                )
            }
        },
        layoutType = type,
    ) {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f)) { Graph(nav, startOnboarding, cb, tv) { mika = true } }
                if (onTab) cb.banner()
            }
            if (onTab && !tv) {
                Column(
                    Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(Spacing.md),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    SmallFloatingActionButton(onClick = { nav.navigate(SearchRoute) }, containerColor = c.surface, contentColor = c.ink) {
                        Icon(painterResource(DsR.drawable.ic_search), stringResource(R.string.search_title))
                    }
                    FloatingActionButton(onClick = { mika = true }, containerColor = c.accent, contentColor = c.onAccent) {
                        Icon(painterResource(DsR.drawable.ic_mic), stringResource(R.string.mika_name))
                    }
                }
            }
        }
    }
    if (mika) {
        MikaPanel(
            onDismiss = { mika = false },
            onStore = {
                mika = false
                nav.goTab(StoreTab)
            },
            onNewAutomation = {
                mika = false
                nav.navigate(EditorRoute())
            },
        )
    }
}

@Composable
private fun Graph(nav: NavHostController, startOnboarding: Boolean, cb: ShellCallbacks, tv: Boolean, openMika: () -> Unit) {
    NavHost(nav, startDestination = if (startOnboarding) OnboardingRoute else ControlTab) {
        composable<OnboardingRoute> {
            OnboardingScreen(onDone = { goal ->
                nav.navigate(ControlTab) { popUpTo<OnboardingRoute> { inclusive = true } }
                // هدف «البيت» يبدأ من الأجهزة
                if (goal == com.mmlab.supercontroller.core.domain.repo.ControlGoal.HOME) nav.navigate(DevicesRoute)
            })
        }
        composable<ControlTab> {
            HomeScreen(
                HomeNav(
                    onMethod = { nav.navigate(MethodRoute(it.name)) },
                    onDevices = { nav.navigate(DevicesRoute) },
                    onReadiness = { nav.navigate(ReadinessRoute) },
                    onStore = { if (!tv) nav.goTab(StoreTab) },
                ),
                banner = {},
            )
        }
        composable<AutomationsTab> {
            AutomationsScreen(AutomationsNav(onEdit = { nav.navigate(EditorRoute(it.orEmpty())) }, onStore = { if (!tv) nav.goTab(StoreTab) }))
        }
        composable<StoreTab> { StoreScreen() }
        composable<SettingsTab> { SettingsScreen(cb.settingsActions, onStore = { if (!tv) nav.goTab(StoreTab) }) }
        composable<MethodRoute> { MethodScreen(onBack = { nav.popBackStack() }) }
        composable<EditorRoute> {
            EditorScreen(
                onBack = { nav.popBackStack() },
                onSaved = { isNew ->
                    nav.popBackStack()
                    if (isNew) cb.onNewAutomationSaved()
                },
                pairedDevices = cb.pairedDevices,
            )
        }
        composable<ReadinessRoute> { ReadinessScreen(onBack = { nav.popBackStack() }) }
        composable<DevicesRoute> { DevicesHost(onBack = { nav.popBackStack() }) }
        composable<DrivingRoute> { DrivingScreen(onExit = { nav.popBackStack() }, onMika = openMika) }
        composable<SearchRoute> {
            SearchScreen(onBack = { nav.popBackStack() }, onOpen = { t ->
                nav.popBackStack()
                when (t) {
                    SearchTarget.Control -> nav.goTab(ControlTab)
                    SearchTarget.Automations -> nav.goTab(AutomationsTab)
                    SearchTarget.Store -> nav.goTab(StoreTab)
                    SearchTarget.Settings -> nav.goTab(SettingsTab)
                    SearchTarget.Readiness -> nav.navigate(ReadinessRoute)
                    SearchTarget.Devices -> nav.navigate(DevicesRoute)
                    SearchTarget.Driving -> nav.navigate(DrivingRoute)
                    SearchTarget.NewAutomation -> nav.navigate(EditorRoute())
                    is SearchTarget.Method -> nav.navigate(MethodRoute(t.method.name))
                    is SearchTarget.Automation -> nav.navigate(EditorRoute(t.id))
                }
            })
        }
        composable<AdBreakRoute> {
            AdBreakScreen(
                onBack = { nav.popBackStack() },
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
