package com.mmlab.supercontroller

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.rememberNavController
import com.mmlab.supercontroller.ads.AdsManager
import com.mmlab.supercontroller.core.automation.AutomationRuntime
import com.mmlab.supercontroller.core.automation.Speaker
import com.mmlab.supercontroller.core.control.CarConnectionMonitor
import com.mmlab.supercontroller.core.devices.cloud.CloudSetup
import com.mmlab.supercontroller.core.domain.repo.CrashLogRepository
import com.mmlab.supercontroller.core.domain.repo.DarkStyle
import com.mmlab.supercontroller.core.domain.repo.ThemeMode
import com.mmlab.supercontroller.core.sync.GoogleAuth
import com.mmlab.supercontroller.crash.CrashGuard
import com.mmlab.supercontroller.crash.Telemetry
import com.mmlab.supercontroller.designsystem.component.PillButton
import com.mmlab.supercontroller.designsystem.component.WallBreakIntro
import com.mmlab.supercontroller.designsystem.theme.LocalMechaFeedback
import com.mmlab.supercontroller.designsystem.theme.Oz
import com.mmlab.supercontroller.designsystem.theme.OzTheme
import com.mmlab.supercontroller.designsystem.theme.Spacing
import com.mmlab.supercontroller.feature.settings.SettingsPage
import com.mmlab.supercontroller.links.ActivitySettingsActions
import com.mmlab.supercontroller.links.rememberAppFeedback
import com.mmlab.supercontroller.mika.MikaBubble
import com.mmlab.supercontroller.mika.MikaSounds
import com.mmlab.supercontroller.mika.WakeWordController
import com.mmlab.supercontroller.nav.AdBreakRoute
import com.mmlab.supercontroller.nav.AutomationsTab
import com.mmlab.supercontroller.nav.DevicesRoute
import com.mmlab.supercontroller.nav.DrivingRoute
import com.mmlab.supercontroller.nav.EditorRoute
import com.mmlab.supercontroller.nav.OnboardingRoute
import com.mmlab.supercontroller.nav.SettingsPageRoute
import com.mmlab.supercontroller.nav.StoreTab
import com.mmlab.supercontroller.play.PlayEngagement
import com.mmlab.supercontroller.shell.AppShell
import com.mmlab.supercontroller.shell.ShellCallbacks
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * النشاط الوحيد: مقدمة كسر الجدار (تُتخطى باللمس بعد ظهور الشعار)، ثم الإعداد الأولي أو الهيكل.
 * يفتح الاستراحة الإعلانية أو شاشة من اختصار إن طُلبت عبر النية.
 */
@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    @Inject lateinit var ads: AdsManager

    @Inject lateinit var crashLog: CrashLogRepository

    @Inject lateinit var crashGuard: CrashGuard

    @Inject lateinit var telemetry: Telemetry

    @Inject lateinit var play: PlayEngagement

    @Inject lateinit var runtime: AutomationRuntime

    @Inject lateinit var car: CarConnectionMonitor

    @Inject lateinit var google: GoogleAuth

    @Inject lateinit var cloud: CloudSetup

    @Inject lateinit var wake: WakeWordController

    @Inject lateinit var speaker: Speaker

    @Inject lateinit var bubble: MikaBubble

    @Inject lateinit var returning: ReturningUser

    private val viewModel: MainViewModel by viewModels()

    // وجهة مطلوبة من نية: الاستراحة الإعلانية من خدمة التحكم، أو اختصارات التطبيق
    private val pendingDestination = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        splash.setKeepOnScreenCondition { viewModel.uiState.value == null }
        if (savedInstanceState == null) consumeIntent(intent)
        // تطبيق مفتوح ⇒ يسمح النظام ببدء خدمة المقدمة إن احتاجتها أتمتة
        runtime.start()
        val actions = ActivitySettingsActions(this, ads, crashLog, google, speaker)
        val skipIntro = savedInstanceState == null && pendingDestination.value != null
        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            state?.let { AppRoot(it, actions, skipIntro) }
        }
    }

    // خدمة كلمة التنبيه لا تبدأ إلا والتطبيق ظاهر (قيد Android على الميكروفون)
    override fun onStart() {
        super.onStart()
        wake.sync()
        bubble.appOpened()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        consumeIntent(intent)
    }

    private fun consumeIntent(intent: Intent?) {
        intent?.getStringExtra(EXTRA_DESTINATION)?.takeIf { it in DESTINATIONS }?.let { pendingDestination.value = it }
        // العودة من صفحة دخول منصة سحابية: نسلّم النتيجة لشاشة الأجهزة ونفتحها
        val data = intent?.data
        if (data?.scheme == CLOUD_SCHEME && data.host == CLOUD_HOST) {
            cloud.onReturn(data.getQueryParameter("result"), data.getQueryParameter("platform"), data.getQueryParameter("code"))
            pendingDestination.value = DESTINATION_DEVICES
        }
    }

    @Composable
    private fun AppRoot(state: MainUiState, actions: ActivitySettingsActions, skipIntro: Boolean) {
        val s = state.settings
        val dark = when (s.themeMode) {
            ThemeMode.SYSTEM -> isSystemInDarkTheme()
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
        }
        OzTheme(dark = dark, navy = s.darkStyle == DarkStyle.NAVY_NIGHT, highContrast = s.highContrast) {
            // المقدمة لا تُعاد عند الفتح من اختصار أو للاستراحة الإعلانية
            var introDone by rememberSaveable { mutableStateOf(skipIntro) }
            SystemBars(dark)
            CompositionLocalProvider(LocalMechaFeedback provides rememberAppFeedback(s.haptics, s.uiSounds)) {
                if (!introDone) {
                    val sounds = remember { MikaSounds(this@MainActivity) }
                    DisposableEffect(Unit) { onDispose(sounds::release) }
                    WallBreakIntro(
                        stringResource(R.string.splash_description),
                        stringResource(R.string.app_name),
                        stringResource(R.string.splash_subtitle),
                        stringResource(R.string.splash_tagline),
                        onStart = sounds::intro,
                    ) { introDone = true }
                } else {
                    MainContent(state, actions, skipIntro)
                    // بعد إعادة التثبيت: الحساب والمشتريات تعود بصمت (مرة لكل تثبيت)
                    LaunchedEffect(Unit) { returning.run(this@MainActivity) }
                }
            }
        }
    }

    @Composable
    private fun MainContent(state: MainUiState, actions: ActivitySettingsActions, openedFromIntent: Boolean) {
        val nav = rememberNavController()
        val safeMode by crashGuard.safeMode.collectAsStateWithLifecycle()
        val updateReady by play.updateDownloaded.collectAsStateWithLifecycle()
        val pending by pendingDestination.collectAsStateWithLifecycle()
        val startOnboarding = remember { state.needsOnboarding }
        val scope = rememberCoroutineScope()

        TrackScreens(nav)
        // بعد مسح البيانات: نعود إلى الإعداد الأولي
        LaunchedEffect(state.needsOnboarding) {
            if (state.needsOnboarding && nav.currentDestination?.hasRoute(OnboardingRoute::class) == false) {
                nav.navigate(OnboardingRoute) { popUpTo(nav.graph.id) { inclusive = true } }
            }
        }
        LaunchedEffect(pending, state.needsOnboarding) {
            val p = pending ?: return@LaunchedEffect
            if (state.needsOnboarding) return@LaunchedEffect
            when (p) {
                DESTINATION_AD_BREAK -> nav.navigate(AdBreakRoute) { launchSingleTop = true }
                DESTINATION_DRIVING -> nav.navigate(DrivingRoute) { launchSingleTop = true }
                DESTINATION_AUTOMATIONS -> nav.navigate(AutomationsTab) { launchSingleTop = true }
                DESTINATION_NEW_AUTOMATION -> nav.navigate(EditorRoute())
                DESTINATION_DEVICES -> nav.navigate(DevicesRoute) { launchSingleTop = true }
                DESTINATION_MIKA_SETTINGS -> nav.navigate(SettingsPageRoute(SettingsPage.MIKA.name)) { launchSingleTop = true }
                DESTINATION_STORE -> nav.navigate(StoreTab) { launchSingleTop = true }
            }
            pendingDestination.value = null
        }
        // الإعلانات: الموافقة (UMP) أولًا؛ لا شيء في الجلسة الأولى ولا للمشتركين ولا في الوضع الآمن
        LaunchedEffect(state.adsActive, safeMode) {
            if (state.adsActive && !safeMode) ads.gatherConsent(this@MainActivity)
        }
        LaunchedEffect(Unit) {
            play.checkForUpdate(this@MainActivity)
            if (!safeMode && !openedFromIntent) play.maybeAskForReview(this@MainActivity, state.settings.sessionCount)
        }

        AppShell(
            nav,
            startOnboarding,
            ShellCallbacks(
                settingsActions = actions,
                notices = {
                    Column {
                        if (updateReady) {
                            PillButton(
                                stringResource(R.string.update_restart),
                                play::completeUpdate,
                                Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm),
                            )
                        }
                        if (safeMode) SafeModeNote()
                    }
                },
                onNewAutomationSaved = {
                    // الإعلان البيني فقط بعد حفظ أتمتة جديدة، وليس وقت التحكم أبدًا
                    if (state.adsActive && !safeMode) scope.launch { ads.showInterstitial(this@MainActivity, INTERSTITIAL_TIMEOUT_MS) }
                },
                // بعد الاستراحة الإعلانية نعيد المستخدم إلى التطبيق الذي كان يتحكم فيه
                onAdBreakFinished = { moveTaskToBack(true) },
                onEntitlementChanged = viewModel::refreshAds,
                pairedDevices = { car.pairedDevices() },
            ),
        )
    }

    @Composable
    private fun TrackScreens(nav: NavController) {
        DisposableEffect(nav) {
            val listener = NavController.OnDestinationChangedListener { _, dest, _ ->
                // اسم عام للشاشة فقط: لسجل الأعطال المحلي وللتحليلات
                val name = dest.route?.substringAfterLast('.')?.substringBefore('?')?.substringBefore('/') ?: "unknown"
                crashGuard.recordScreen(name)
                telemetry.screen(name)
            }
            nav.addOnDestinationChangedListener(listener)
            onDispose { nav.removeOnDestinationChangedListener(listener) }
        }
    }

    @Composable
    private fun SafeModeNote() {
        Text(
            stringResource(R.string.safe_mode_message),
            style = MaterialTheme.typography.bodySmall,
            color = Oz.colors.warning,
            modifier = Modifier.fillMaxWidth().padding(Spacing.md),
        )
    }

    @Composable
    private fun SystemBars(dark: Boolean) {
        val bg = Oz.colors.background.toArgb()
        DisposableEffect(dark, bg) {
            val style = if (dark) SystemBarStyle.dark(bg) else SystemBarStyle.light(bg, bg)
            enableEdgeToEdge(style, style)
            onDispose {}
        }
    }

    companion object {
        const val EXTRA_DESTINATION = "com.mmlab.supercontroller.extra.DESTINATION"
        const val DESTINATION_AD_BREAK = "ad_break"
        const val DESTINATION_DRIVING = "driving"
        const val DESTINATION_AUTOMATIONS = "automations"
        const val DESTINATION_NEW_AUTOMATION = "new_automation"
        const val DESTINATION_STORE = "store"
        const val DESTINATION_MIKA_SETTINGS = "mika_settings"

        fun intent(context: Context, destination: String): Intent =
            Intent(context, MainActivity::class.java).putExtra(EXTRA_DESTINATION, destination).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        private const val DESTINATION_DEVICES = "devices"
        private const val CLOUD_SCHEME = "supercontroller"
        private const val CLOUD_HOST = "cloud"
        private val DESTINATIONS =
            setOf(DESTINATION_AD_BREAK, DESTINATION_DRIVING, DESTINATION_AUTOMATIONS, DESTINATION_NEW_AUTOMATION, DESTINATION_STORE, DESTINATION_MIKA_SETTINGS)
        private const val INTERSTITIAL_TIMEOUT_MS = 5_000L
    }
}
