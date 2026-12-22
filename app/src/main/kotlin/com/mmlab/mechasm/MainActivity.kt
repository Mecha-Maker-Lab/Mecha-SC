package com.mmlab.mechasm

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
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
import com.mmlab.mechasm.ads.AdsManager
import com.mmlab.mechasm.core.control.ControlBus
import com.mmlab.mechasm.core.control.ControlDispatcher
import com.mmlab.mechasm.core.control.PressRouter
import com.mmlab.mechasm.core.control.controlMethodOf
import com.mmlab.mechasm.core.domain.repo.CrashLogRepository
import com.mmlab.mechasm.core.domain.repo.DarkStyle
import com.mmlab.mechasm.core.domain.repo.ThemeMode
import com.mmlab.mechasm.crash.CrashGuard
import com.mmlab.mechasm.crash.Telemetry
import com.mmlab.mechasm.designsystem.component.PillButton
import com.mmlab.mechasm.designsystem.component.WallBreakIntro
import com.mmlab.mechasm.designsystem.theme.LocalMechaFeedback
import com.mmlab.mechasm.designsystem.theme.Oz
import com.mmlab.mechasm.designsystem.theme.OzTheme
import com.mmlab.mechasm.designsystem.theme.Spacing
import com.mmlab.mechasm.links.ActivitySettingsActions
import com.mmlab.mechasm.links.IntroSound
import com.mmlab.mechasm.links.rememberAppFeedback
import com.mmlab.mechasm.nav.AdBreakRoute
import com.mmlab.mechasm.nav.OnboardingRoute
import com.mmlab.mechasm.play.PlayEngagement
import com.mmlab.mechasm.shell.AppShell
import com.mmlab.mechasm.shell.ShellCallbacks
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * النشاط الوحيد: مقدمة كسر الجدار (تُتخطى باللمس بعد ظهور الشعار)، ثم الإعداد الأولي أو الهيكل.
 * يفتح الاستراحة الإعلانية إن طلبتها خدمة التحكم.
 */
@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    @Inject lateinit var ads: AdsManager

    @Inject lateinit var crashLog: CrashLogRepository

    @Inject lateinit var crashGuard: CrashGuard

    @Inject lateinit var telemetry: Telemetry

    @Inject lateinit var play: PlayEngagement

    @Inject lateinit var bus: ControlBus

    @Inject lateinit var router: PressRouter

    @Inject lateinit var dispatcher: ControlDispatcher

    private val viewModel: MainViewModel by viewModels()

    // وجهة مطلوبة من نية: الاستراحة الإعلانية من خدمة التحكم
    private val pendingDestination = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        splash.setKeepOnScreenCondition { viewModel.uiState.value == null }
        if (savedInstanceState == null) consumeIntent(intent)
        val actions = ActivitySettingsActions(this, ads, crashLog)
        val skipIntro = savedInstanceState == null && pendingDestination.value != null
        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            state?.let { AppRoot(it, actions, skipIntro) }
        }
    }

    // تجربة الأزرار تعمل حتى قبل السماح بخدمة Accessibility: الضغطات تصل إلى نشاطنا ما دام ظاهرًا
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val method = controlMethodOf(event)
        if (method == null || method != bus.trying.value) return super.dispatchKeyEvent(event)
        router.onKey(method, event, dispatcher::onInput)
        return true
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        consumeIntent(intent)
    }

    private fun consumeIntent(intent: Intent?) {
        intent?.getStringExtra(EXTRA_DESTINATION)?.takeIf { it == DESTINATION_AD_BREAK }?.let { pendingDestination.value = it }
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
            // المقدمة لا تُعاد عند الفتح للاستراحة الإعلانية
            var introDone by rememberSaveable { mutableStateOf(skipIntro) }
            SystemBars(dark)
            CompositionLocalProvider(LocalMechaFeedback provides rememberAppFeedback(s.haptics, s.uiSounds)) {
                if (!introDone) {
                    val sounds = remember { IntroSound(this@MainActivity) }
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
            if (p == DESTINATION_AD_BREAK) nav.navigate(AdBreakRoute) { launchSingleTop = true }
            pendingDestination.value = null
        }
        // الإعلانات: الموافقة (UMP) أولًا؛ لا شيء قبل نهاية أول تشغيل ولا في نسخة المالك ولا في الوضع الآمن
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
                // بعد الاستراحة الإعلانية نعيد المستخدم إلى التطبيق الذي كان يتحكم فيه
                onAdBreakFinished = { moveTaskToBack(true) },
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
        const val EXTRA_DESTINATION = "com.mmlab.mechasm.extra.DESTINATION"
        const val DESTINATION_AD_BREAK = "ad_break"
    }
}
