package com.mmlab.supercontroller.shell

import android.content.res.Configuration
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.mmlab.supercontroller.R
import com.mmlab.supercontroller.core.domain.control.ControlMethod
import com.mmlab.supercontroller.designsystem.R as DsR
import com.mmlab.supercontroller.designsystem.component.ArmorBackground
import com.mmlab.supercontroller.designsystem.component.BottomDeck
import com.mmlab.supercontroller.designsystem.component.DeckTab
import com.mmlab.supercontroller.designsystem.component.SideDeck
import com.mmlab.supercontroller.designsystem.theme.Motion
import com.mmlab.supercontroller.designsystem.theme.Oz
import com.mmlab.supercontroller.devices.DevicesHost
import com.mmlab.supercontroller.devices.GamepadHost
import com.mmlab.supercontroller.driving.DrivingRoute as DrivingScreen
import com.mmlab.supercontroller.feature.adbreak.AdBreakRoute as AdBreakScreen
import com.mmlab.supercontroller.feature.automations.AutomationsNav
import com.mmlab.supercontroller.feature.automations.AutomationsRoute as AutomationsScreen
import com.mmlab.supercontroller.feature.automations.EditorRoute as EditorScreen
import com.mmlab.supercontroller.feature.home.HomeNav
import com.mmlab.supercontroller.feature.home.HomeRoute as HomeScreen
import com.mmlab.supercontroller.feature.home.MethodRoute as MethodScreen
import com.mmlab.supercontroller.feature.home.UnderZeroScreen
import com.mmlab.supercontroller.feature.onboarding.OnboardingRoute as OnboardingScreen
import com.mmlab.supercontroller.feature.settings.SettingsActions
import com.mmlab.supercontroller.feature.settings.SettingsNav
import com.mmlab.supercontroller.feature.settings.SettingsPage
import com.mmlab.supercontroller.feature.settings.SettingsPageRoute as SettingsPageScreen
import com.mmlab.supercontroller.feature.settings.SettingsRoute as SettingsScreen
import com.mmlab.supercontroller.feature.store.StoreRoute as StoreScreen
import com.mmlab.supercontroller.mika.MikaEntry
import com.mmlab.supercontroller.mika.MikaPanel
import com.mmlab.supercontroller.nav.AdBreakRoute
import com.mmlab.supercontroller.nav.AutomationsTab
import com.mmlab.supercontroller.nav.ControlTab
import com.mmlab.supercontroller.nav.DevicesRoute
import com.mmlab.supercontroller.nav.DrivingRoute
import com.mmlab.supercontroller.nav.EditorRoute
import com.mmlab.supercontroller.nav.GamepadRoute
import com.mmlab.supercontroller.nav.MethodRoute
import com.mmlab.supercontroller.nav.OnboardingRoute
import com.mmlab.supercontroller.nav.ReadinessRoute
import com.mmlab.supercontroller.nav.SearchTab
import com.mmlab.supercontroller.nav.SettingsPageRoute
import com.mmlab.supercontroller.nav.SettingsTab
import com.mmlab.supercontroller.nav.StoreTab
import com.mmlab.supercontroller.nav.UnderZeroRoute
import com.mmlab.supercontroller.readiness.ReadinessRoute as ReadinessScreen
import com.mmlab.supercontroller.search.SearchRoute as SearchScreen
import com.mmlab.supercontroller.search.SearchTarget
import kotlin.reflect.KClass

/** تبويب أعلى: مسار + أيقونة + عنوان. */
private data class Tab(val route: Any, val type: KClass<*>, val icon: Int, val label: Int)

private val phoneTabs = listOf(
    Tab(ControlTab, ControlTab::class, DsR.drawable.ic_control, R.string.tab_control),
    Tab(AutomationsTab, AutomationsTab::class, DsR.drawable.ic_bolt, R.string.tab_automations),
    Tab(SearchTab, SearchTab::class, DsR.drawable.ic_search, R.string.tab_search),
    Tab(StoreTab, StoreTab::class, DsR.drawable.ic_store, R.string.tab_store),
    Tab(SettingsTab, SettingsTab::class, DsR.drawable.ic_settings, R.string.tab_settings),
)

/** التلفاز: بلا متجر (لا شراء على التلفاز). */
private val tvTabs = phoneTabs.filter { it.route != StoreTab }

/** ما يحتاجه الهيكل من النشاط. */
data class ShellCallbacks(
    val settingsActions: SettingsActions,
    /** تنبيهات أسفل الشاشة: تحديث جاهز، أو الوضع الآمن. */
    val notices: @Composable () -> Unit,
    /** بعد حفظ أتمتة جديدة: إعلان بيني إن كانت الإعلانات فعّالة. */
    val onNewAutomationSaved: () -> Unit,
    /** اكتملت الاستراحة الإعلانية: نعود للتطبيق المتحكَّم به. */
    val onAdBreakFinished: () -> Unit,
    val onEntitlementChanged: () -> Unit,
    /** أجهزة Bluetooth المقترنة لمحرر الأتمتة. */
    val pairedDevices: () -> List<com.mmlab.supercontroller.core.control.PairedDevice>,
)

/**
 * الهيكل: جدار الدرع خلف كل الشاشات، ولوحة التبويبات أسفل الهاتف أو على جانب الشاشات العريضة والتلفاز.
 */
@Composable
fun AppShell(nav: NavHostController, startOnboarding: Boolean, cb: ShellCallbacks) {
    val entry by nav.currentBackStackEntryAsState()
    val dest = entry?.destination
    val tv = (LocalConfiguration.current.uiMode and Configuration.UI_MODE_TYPE_MASK) == Configuration.UI_MODE_TYPE_TELEVISION
    val tabs = if (tv) tvTabs else phoneTabs
    val onTab = tabs.any { t -> dest.isOn(t.type) }
    var mika by remember { mutableStateOf<MikaEntry?>(null) }
    val wide = tv || LocalConfiguration.current.screenWidthDp >= WIDE_DP
    val deck = tabs.map { t -> DeckTab(stringResource(t.label), t.icon, dest.isOn(t.type), magic = t.route == SearchTab) { nav.goTab(t.route) } }
    Box(Modifier.fillMaxSize()) {
        ArmorBackground(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxSize()) {
                if (onTab && wide) SideDeck(deck)
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    Box(Modifier.weight(1f)) { Graph(nav, startOnboarding, cb, tv) { mika = it } }
                    if (onTab) cb.notices()
                    if (onTab && !wide) BottomDeck(deck)
                }
            }
        }
        mika?.let { entryPoint ->
            MikaPanel(
                onDismiss = { mika = null },
                onStore = {
                    mika = null
                    nav.goTab(StoreTab)
                },
                onNewAutomation = {
                    mika = null
                    nav.navigate(EditorRoute())
                },
                entry = entryPoint,
            )
        }
    }
}

@Composable
private fun Graph(nav: NavHostController, startOnboarding: Boolean, cb: ShellCallbacks, tv: Boolean, openMika: (MikaEntry) -> Unit) {
    val reduced = Oz.reducedMotion
    NavHost(
        nav,
        startDestination = if (startOnboarding) OnboardingRoute else ControlTab,
        // الشاشات تنزلق كأبواب مدرّعة؛ ومع إيقاف الحركة تتبدّل فورًا
        enterTransition = { if (reduced) EnterTransition.None else slideIntoContainer(SlideDirection.Start, Motion.medium()) },
        exitTransition = { if (reduced) ExitTransition.None else slideOutOfContainer(SlideDirection.Start, Motion.medium()) },
        popEnterTransition = { if (reduced) EnterTransition.None else slideIntoContainer(SlideDirection.End, Motion.medium()) },
        popExitTransition = { if (reduced) ExitTransition.None else slideOutOfContainer(SlideDirection.End, Motion.medium()) },
    ) {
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
                    onMika = { openMika(MikaEntry()) },
                    onUnderZero = { nav.navigate(UnderZeroRoute) },
                    onGamepad = { nav.navigate(GamepadRoute) },
                ),
            )
        }
        composable<AutomationsTab> {
            AutomationsScreen(AutomationsNav(onEdit = { nav.navigate(EditorRoute(it.orEmpty())) }, onStore = { if (!tv) nav.goTab(StoreTab) }))
        }
        composable<StoreTab> { StoreScreen() }
        composable<SettingsTab> { SettingsScreen({ nav.navigate(SettingsPageRoute(it.name)) }) }
        composable<SettingsPageRoute> { e ->
            SettingsPageScreen(
                SettingsPage.of(e.toRoute<SettingsPageRoute>().page),
                cb.settingsActions,
                SettingsNav(
                    onBack = { nav.popBackStack() },
                    onPage = { nav.navigate(SettingsPageRoute(it.name)) },
                    onStore = { if (!tv) nav.goTab(StoreTab) },
                    onPermissions = { nav.navigate(ReadinessRoute) },
                    onMika = { openMika(MikaEntry()) },
                ),
            )
        }
        composable<GamepadRoute> {
            GamepadHost(onBack = { nav.popBackStack() }, onPhysical = { nav.navigate(MethodRoute(ControlMethod.BLUETOOTH_KEYS.name)) })
        }
        composable<UnderZeroRoute> { UnderZeroScreen(onBack = { nav.popBackStack() }) }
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
        composable<DrivingRoute> { DrivingScreen(onExit = { nav.popBackStack() }, onMika = { openMika(MikaEntry(autoListen = true)) }) }
        composable<SearchTab> {
            SearchScreen(onRun = { openMika(MikaEntry(run = it)) }, onOpen = { t ->
                when (t) {
                    SearchTarget.Control -> nav.goTab(ControlTab)
                    SearchTarget.Automations -> nav.goTab(AutomationsTab)
                    SearchTarget.Store -> nav.goTab(StoreTab)
                    SearchTarget.Settings -> nav.goTab(SettingsTab)
                    SearchTarget.Readiness -> nav.navigate(ReadinessRoute)
                    SearchTarget.Devices -> nav.navigate(DevicesRoute)
                    SearchTarget.Driving -> nav.navigate(DrivingRoute)
                    SearchTarget.Gamepad -> nav.navigate(GamepadRoute)
                    SearchTarget.UnderZero -> nav.navigate(UnderZeroRoute)
                    SearchTarget.NewAutomation -> nav.navigate(EditorRoute())
                    SearchTarget.Mika -> openMika(MikaEntry())
                    is SearchTarget.Page -> nav.navigate(SettingsPageRoute(t.page.name))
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

private const val WIDE_DP = 600
