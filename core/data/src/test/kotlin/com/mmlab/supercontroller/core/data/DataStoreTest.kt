package com.mmlab.supercontroller.core.data

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.mmlab.supercontroller.core.data.ads.DataStoreAdBreakRepository
import com.mmlab.supercontroller.core.data.settings.DataStoreSettingsRepository
import com.mmlab.supercontroller.core.domain.ads.AdBreakState
import com.mmlab.supercontroller.core.domain.ads.CommandResult
import com.mmlab.supercontroller.core.domain.repo.ControlGoal
import com.mmlab.supercontroller.core.domain.repo.DarkStyle
import com.mmlab.supercontroller.core.domain.repo.SettingsChange
import com.mmlab.supercontroller.core.domain.repo.ThemeMode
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

/** الحفظ المحلي الحقيقي في DataStore: الإعدادات وعدّاد الاستراحات الإعلانية. */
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
    fun settingsDefaultsAndRoundTrip() = runBlocking<Unit> {
        val repo = DataStoreSettingsRepository(context, scope)
        val defaults = repo.current()
        assertThat(defaults.enabled).isTrue()
        assertThat(defaults.themeMode).isEqualTo(ThemeMode.SYSTEM)
        assertThat(defaults.darkStyle).isEqualTo(DarkStyle.NAVY_NIGHT)
        // عدّاد الجلسات يبقى بعد المسح عمدًا، لذلك نقيس الزيادة لا القيمة المطلقة
        val before = defaults.sessionCount

        repo.setEnabled(false)
        repo.setCarDevice("AA:BB", "My Car")
        repo.setReversed(true)
        repo.setSafetyAccepted()
        repo.setOnboardingDone()
        repo.setWelcomeShown()
        repo.setThemeMode(ThemeMode.DARK)
        repo.setDarkStyle(DarkStyle.PURE_BLACK)
        repo.incrementSession()
        repo.incrementSession()
        repo.apply(SettingsChange.HighContrast(true))
        repo.apply(SettingsChange.Goal(ControlGoal.HOME))
        repo.apply(SettingsChange.TipSeen("home"))

        val s = repo.settings.first { it.sessionCount == before + 2 }
        assertThat(s.enabled).isFalse()
        assertThat(s.carDeviceAddress).isEqualTo("AA:BB")
        assertThat(s.carDeviceName).isEqualTo("My Car")
        assertThat(s.reversed).isTrue()
        assertThat(s.safetyAccepted).isTrue()
        assertThat(s.onboardingDone).isTrue()
        assertThat(s.welcomeShown).isTrue()
        assertThat(s.themeMode).isEqualTo(ThemeMode.DARK)
        assertThat(s.darkStyle).isEqualTo(DarkStyle.PURE_BLACK)
        assertThat(s.highContrast).isTrue()
        assertThat(s.goal).isEqualTo(ControlGoal.HOME)
        assertThat(s.seenTips).containsExactly("home")
    }

    @Test(timeout = 20_000)
    fun clearKeepsSessionCountSoAdsStayOffInFirstSession() = runBlocking {
        val repo = DataStoreSettingsRepository(context, scope)
        repo.incrementSession()
        repo.setCarDevice("AA:BB", "Car")
        val sessions = repo.settings.first { it.carDeviceAddress == "AA:BB" }.sessionCount
        repo.clear()
        val s = repo.settings.first { it.carDeviceAddress == null }
        assertThat(s.sessionCount).isEqualTo(sessions)
        assertThat(s.onboardingDone).isFalse()
    }

    /** نسخة جديدة من المستودع (كأن التطبيق أُعيد تشغيله) بعد أن يصل الحفظ إلى القرص. */
    private suspend fun reopenedWith(expected: AdBreakState): DataStoreAdBreakRepository = withTimeout(10_000) {
        var repo = DataStoreAdBreakRepository(context, scope)
        while (repo.snapshot() != expected) {
            delay(20)
            repo = DataStoreAdBreakRepository(context, scope)
        }
        repo
    }

    @Test(timeout = 30_000)
    fun adBreakCounterSurvivesRestart() = runBlocking {
        val repo = DataStoreAdBreakRepository(context, scope)
        // نبدأ من صفر أيًا كانت الحالة المحفوظة من اختبار سابق
        while (repo.snapshot().commandsSinceBreak != 0) {
            do {
                val result = repo.onCommand()
            } while (result != CommandResult.BreakDue)
            repo.complete()
        }
        repeat(10) { repo.onCommand() }
        assertThat(repo.untilBreak.first { it == 15 }).isEqualTo(15)

        // بعد "إعادة التشغيل" يكمل العدّ من حيث توقف
        val again = reopenedWith(AdBreakState(commandsSinceBreak = 10))
        repeat(15) { assertThat(again.onCommand()).isInstanceOf(CommandResult.Allowed::class.java) }
        assertThat(again.onCommand()).isEqualTo(CommandResult.BreakDue)

        // الاستراحة المستحقة تبقى مستحقة بعد إعادة التشغيل، ثم يبدأ العد من 25
        val due = reopenedWith(AdBreakState(commandsSinceBreak = 25))
        assertThat(due.onCommand()).isEqualTo(CommandResult.BreakDue)
        due.complete()
        assertThat(due.untilBreak.first { it == 25 }).isEqualTo(25)
    }
}
