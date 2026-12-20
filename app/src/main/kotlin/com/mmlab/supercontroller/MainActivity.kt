package com.mmlab.supercontroller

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.mmlab.supercontroller.ads.AdsManager
import com.mmlab.supercontroller.ads.BannerAd
import com.mmlab.supercontroller.core.domain.repo.CrashLogRepository
import com.mmlab.supercontroller.core.domain.repo.DarkStyle
import com.mmlab.supercontroller.core.domain.repo.ThemeMode
import com.mmlab.supercontroller.crash.CrashGuard
import com.mmlab.supercontroller.crash.Telemetry
import com.mmlab.supercontroller.designsystem.component.AnimatedSplash
import com.mmlab.supercontroller.designsystem.component.OzWelcomeScreen
import com.mmlab.supercontroller.designsystem.component.PillButton
import com.mmlab.supercontroller.designsystem.theme.Oz
import com.mmlab.supercontroller.designsystem.theme.OzTheme
import com.mmlab.supercontroller.designsystem.theme.Spacing
import com.mmlab.supercontroller.links.ActivitySettingsActions
import com.mmlab.supercontroller.nav.AdBreakRoute
import com.mmlab.supercontroller.nav.OnboardingRoute
import com.mmlab.supercontroller.nav.SuperControllerNavHost
import com.mmlab.supercontroller.play.PlayEngagement
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * النشاط الوحيد: شاشة البداية المتحركة، ترحيب Oz لأول مرة، ثم التنقل.
 * يفتح شاشة الاستراحة الإعلانية إن جاء من خدمة الجلسة عند حلول موعد الإعلان.
 */
@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    @Inject lateinit var ads: AdsManager

    @Inject lateinit var crashLog: CrashLogRepository

    @Inject lateinit var crashGuard: CrashGuard

    @Inject lateinit var telemetry: Telemetry

    @Inject lateinit var play: PlayEngagement

    private val viewModel: MainViewModel by viewModels()

    // وجهة مطلوبة من نية خارجية (فقط "ad_break" من خدمة الجلسة)
    private val pendingDestination = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        splash.setKeepOnScreenCondition { viewModel.state.value == null }
        if (savedInstanceState == null) consumeIntent(intent)
        val actions = ActivitySettingsActions(this, ads, crashLog)
        val openedForAdBreak = savedInstanceState == null && pendingDestination.value != null
        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            state?.let { AppRoot(it, actions, openedForAdBreak) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        consumeIntent(intent)
    }

    private fun consumeIntent(intent: Intent?) {
        if (intent?.getStringExtra(EXTRA_DESTINATION) == DESTINATION_AD_BREAK) pendingDestination.value = DESTINATION_AD_BREAK
    }

    @Composable
    private fun AppRoot(state: MainUiState, actions: ActivitySettingsActions, openedForAdBreak: Boolean) {
        val s = state.settings
        val dark = when (s.themeMode) {
            ThemeMode.SYSTEM -> isSystemInDarkTheme()
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
        }
        OzTheme(dark = dark, softBlack = s.darkStyle == DarkStyle.SOFT_BLACK) {
            // شاشة البداية المتحركة لا تُعاد عند الفتح لأجل الاستراحة الإعلانية
            var splashDone by rememberSaveable { mutableStateOf(openedForAdBreak) }
            var topBarShown by remember { mutableStateOf(false) }
            SystemBars(dark, topBar = topBarShown && splashDone && s.welcomeShown)
            when {
                !splashDone -> AnimatedSplash(stringResource(R.string.splash_description)) { splashDone = true }

                !s.welcomeShown -> OzWelcomeScreen(
                    stringResource(R.string.welcome_title),
                    stringResource(R.string.welcome_subtitle),
                    stringResource(R.string.welcome_skip),
                    stringResource(R.string.oz_description),
                    onDone = viewModel::welcomeDone,
                )

                else -> MainContent(state, actions, openedForAdBreak) { topBarShown = it }
            }
        }
    }

    @Composable
    private fun MainContent(state: MainUiState, actions: ActivitySettingsActions, openedForAdBreak: Boolean, onTopBar: (Boolean) -> Unit) {
        val nav = rememberNavController()
        // كل الشاشات عدا الإعداد الأولي تبدأ بالشريط العلوي، فتحتاج أيقونات شريط الحالة لونًا فاتحًا فوقه
        val entry by nav.currentBackStackEntryAsState()
        val topBar = entry?.destination?.hasRoute(OnboardingRoute::class) == false
        LaunchedEffect(topBar) { onTopBar(topBar) }
        val safeMode by crashGuard.safeMode.collectAsStateWithLifecycle()
        val adsReady by ads.ready.collectAsStateWithLifecycle()
        val updateReady by play.updateDownloaded.collectAsStateWithLifecycle()
        val pending by pendingDestination.collectAsStateWithLifecycle()
        val startOnboarding = remember { state.needsOnboarding }

        TrackScreens(nav)
        // بعد مسح البيانات: نعود إلى الإعداد الأولي
        LaunchedEffect(state.needsOnboarding) {
            if (state.needsOnboarding && nav.currentDestination?.hasRoute(OnboardingRoute::class) == false) {
                nav.navigate(OnboardingRoute) { popUpTo(nav.graph.id) { inclusive = true } }
            }
        }
        LaunchedEffect(pending, state.needsOnboarding) {
            if (pending == DESTINATION_AD_BREAK && !state.needsOnboarding) {
                nav.navigate(AdBreakRoute) { launchSingleTop = true }
                pendingDestination.value = null
            }
        }
        // الإعلانات: الموافقة ثم البيني مرة عند الفتح، ليس في الجلسة الأولى ولا في الوضع الآمن
        LaunchedEffect(state.adsAllowed, safeMode) {
            if (state.adsAllowed && !safeMode) {
                ads.gatherConsent(this@MainActivity)
                if (!openedForAdBreak && !interstitialShownThisProcess) {
                    interstitialShownThisProcess = true
                    ads.showInterstitial(this@MainActivity, INTERSTITIAL_TIMEOUT_MS)
                }
            }
        }
        LaunchedEffect(Unit) {
            play.checkForUpdate(this@MainActivity)
            if (!safeMode) play.maybeAskForReview(this@MainActivity, state.settings.sessionCount)
        }

        // بعد الاستراحة الإعلانية نعيد المستخدم إلى TikTok (التطبيق الذي كان ظاهرًا قبلنا)
        SuperControllerNavHost(nav, startOnboarding, actions, onAdBreakFinished = { moveTaskToBack(true) }) {
            Column {
                if (updateReady) {
                    PillButton(
                        stringResource(R.string.update_restart),
                        play::completeUpdate,
                        Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm),
                    )
                }
                when {
                    safeMode -> SafeModeNote()
                    state.adsAllowed && adsReady -> BannerAd(ads)
                }
            }
        }
    }

    @Composable
    private fun TrackScreens(nav: NavController) {
        DisposableEffect(nav) {
            val listener = NavController.OnDestinationChangedListener { _, dest, _ ->
                // اسم عام للشاشة فقط: لسجل الأعطال المحلي وللتحليلات
                val name = dest.route?.substringAfterLast('.')?.substringBefore('?') ?: "unknown"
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
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(Spacing.md),
        )
    }

    @Composable
    private fun SystemBars(dark: Boolean, topBar: Boolean) {
        val bg = Oz.colors.background.toArgb()
        val bar = Oz.colors.bar.toArgb()
        DisposableEffect(dark, topBar, bg, bar) {
            // شريط الحالة فوق الشريط العلوي (حبري في الفاتح، داكن في الداكن) ⇒ أيقونات فاتحة
            val status = if (dark || topBar) SystemBarStyle.dark(if (topBar) bar else bg) else SystemBarStyle.light(bg, bg)
            val navigation = if (dark) SystemBarStyle.dark(bg) else SystemBarStyle.light(bg, bg)
            enableEdgeToEdge(status, navigation)
            onDispose {}
        }
    }

    companion object {
        const val EXTRA_DESTINATION = "com.mmlab.supercontroller.extra.DESTINATION"
        const val DESTINATION_AD_BREAK = "ad_break"
        private const val INTERSTITIAL_TIMEOUT_MS = 5_000L

        // البيني مرة واحدة لكل تشغيل للعملية
        private var interstitialShownThisProcess = false
    }
}
