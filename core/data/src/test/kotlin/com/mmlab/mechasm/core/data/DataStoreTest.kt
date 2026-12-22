package com.mmlab.mechasm.core.data

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.mmlab.mechasm.core.data.ads.DataStoreBalanceRepository
import com.mmlab.mechasm.core.data.control.DataStoreBindingRepository
import com.mmlab.mechasm.core.data.settings.DataStoreSettingsRepository
import com.mmlab.mechasm.core.domain.ads.BalanceRules
import com.mmlab.mechasm.core.domain.ads.SpendResult
import com.mmlab.mechasm.core.domain.control.BindingKey
import com.mmlab.mechasm.core.domain.control.Command
import com.mmlab.mechasm.core.domain.control.ControlMethod
import com.mmlab.mechasm.core.domain.control.DefaultBindings
import com.mmlab.mechasm.core.domain.control.PressType
import com.mmlab.mechasm.core.domain.repo.DarkStyle
import com.mmlab.mechasm.core.domain.repo.Settings
import com.mmlab.mechasm.core.domain.repo.SettingsChange
import com.mmlab.mechasm.core.domain.repo.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** الحفظ المحلي الحقيقي في DataStore: الإعدادات والربط ورصيد الأوامر. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class DataStoreTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    @After
    fun tearDown() {
        runBlocking { DataStoreSettingsRepository(context, scope).clear() }
        scope.cancel()
    }

    @Test(timeout = 20_000)
    fun settingsDefaultsRoundTripAndClear() = runBlocking<Unit> {
        val repo = DataStoreSettingsRepository(context, scope)
        assertThat(repo.current()).isEqualTo(Settings())

        listOf(
            SettingsChange.Enabled(false),
            SettingsChange.OnboardingDone,
            SettingsChange.Theme(ThemeMode.LIGHT),
            SettingsChange.Dark(DarkStyle.PURE_BLACK),
            SettingsChange.HighContrast(true),
            SettingsChange.Haptics(false),
            SettingsChange.UiSounds(true),
            SettingsChange.AutoScroll(9_999),
            SettingsChange.Method(ControlMethod.BLUETOOTH, true),
            SettingsChange.Method(ControlMethod.VOLUME_BUTTONS, false),
            SettingsChange.NewSession,
        ).forEach { repo.apply(it) }

        assertThat(repo.settings.first { it.sessionCount == 1 }).isEqualTo(
            Settings(
                enabled = false,
                onboardingDone = true,
                themeMode = ThemeMode.LIGHT,
                darkStyle = DarkStyle.PURE_BLACK,
                highContrast = true,
                sessionCount = 1,
                enabledMethods = setOf(ControlMethod.BLUETOOTH),
                haptics = false,
                uiSounds = true,
                autoScrollSeconds = Settings.AUTO_SCROLL_MAX,
            ),
        )
        repo.clear()
        assertThat(repo.settings.first { !it.onboardingDone }).isEqualTo(Settings())
    }

    @Test(timeout = 20_000)
    fun bindingChangesAreSavedAndReset() = runBlocking<Unit> {
        val repo = DataStoreBindingRepository(context, scope)
        val single = BindingKey(ControlMethod.VOLUME_BUTTONS, "25", PressType.SINGLE)
        val long = single.copy(press = PressType.LONG)
        repo.set(single, Command.SAVE)
        repo.set(long, null)
        waitUntil { repo.bindings()[single] == Command.SAVE && long !in repo.bindings() }
        assertThat(repo.bindings()[single]).isEqualTo(Command.SAVE)
        assertThat(repo.bindings()).doesNotContainKey(long)
        // إعادة طريقة واحدة لا تمس غيرها
        repo.reset(ControlMethod.BLUETOOTH)
        assertThat(repo.overrides.first()).hasSize(2)
        repo.reset()
        waitUntil { repo.bindings()[single] == Command.NEXT }
        assertThat(repo.bindings()).isEqualTo(DefaultBindings.all)
    }

    // النسخة التي في الذاكرة تتبع القرص بعد لحظة
    private suspend fun waitUntil(done: suspend () -> Boolean) = withTimeout(10_000) { while (!done()) delay(20) }

    /** نسخة جديدة من المستودع (كأن التطبيق أُعيد تشغيله) بعد أن يصل الحفظ إلى القرص. */
    private suspend fun reopenedWith(expected: Int): DataStoreBalanceRepository = withTimeout(10_000) {
        var repo = DataStoreBalanceRepository(context, scope)
        while (repo.snapshot() != expected) {
            delay(20)
            repo = DataStoreBalanceRepository(context, scope)
        }
        repo
    }

    @Test(timeout = 30_000)
    fun balanceSurvivesRestart() = runBlocking {
        val repo = DataStoreBalanceRepository(context, scope)
        while (repo.spend() == SpendResult.OK) Unit
        // الرصيد الفارغ يبقى فارغًا بعد إعادة التشغيل
        val again = reopenedWith(0)
        assertThat(again.spend()).isEqualTo(SpendResult.EMPTY)
        again.refill()
        again.reward()
        repeat(10) { assertThat(again.spend()).isEqualTo(SpendResult.OK) }
        again.refund()
        val expected = BalanceRules.REFILL + BalanceRules.REWARD - 9
        assertThat(again.balance.value).isEqualTo(expected)
        assertThat(reopenedWith(expected).balance.value).isEqualTo(expected)
    }
}
