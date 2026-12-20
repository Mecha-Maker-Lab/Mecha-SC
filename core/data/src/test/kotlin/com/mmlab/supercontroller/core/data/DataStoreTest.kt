package com.mmlab.supercontroller.core.data

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.mmlab.supercontroller.core.data.ads.DataStoreAdBreakRepository
import com.mmlab.supercontroller.core.data.settings.DataStoreSettingsRepository
import com.mmlab.supercontroller.core.domain.ads.AdBreakSchedule
import com.mmlab.supercontroller.core.domain.ads.AdBreakState
import com.mmlab.supercontroller.core.domain.ads.ScrollResult
import com.mmlab.supercontroller.core.domain.repo.DarkStyle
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
    fun settingsDefaultsAndRoundTrip() = runBlocking {
        val repo = DataStoreSettingsRepository(context, scope)
        val defaults = repo.current()
        assertThat(defaults.enabled).isTrue()
        assertThat(defaults.themeMode).isEqualTo(ThemeMode.SYSTEM)
        assertThat(defaults.darkStyle).isEqualTo(DarkStyle.PURE_BLACK)
        // عدّاد الجلسات يبقى بعد المسح عمدًا، لذلك نقيس الزيادة لا القيمة المطلقة
        val before = defaults.sessionCount

        repo.setEnabled(false)
        repo.setCarDevice("AA:BB", "My Car")
        repo.setReversed(true)
        repo.setSafetyAccepted()
        repo.setOnboardingDone()
        repo.setWelcomeShown()
        repo.setThemeMode(ThemeMode.DARK)
        repo.setDarkStyle(DarkStyle.SOFT_BLACK)
        repo.incrementSession()
        repo.incrementSession()

        val s = repo.settings.first { it.sessionCount == before + 2 }
        assertThat(s.enabled).isFalse()
        assertThat(s.carDeviceAddress).isEqualTo("AA:BB")
        assertThat(s.carDeviceName).isEqualTo("My Car")
        assertThat(s.reversed).isTrue()
        assertThat(s.safetyAccepted).isTrue()
        assertThat(s.onboardingDone).isTrue()
        assertThat(s.welcomeShown).isTrue()
        assertThat(s.themeMode).isEqualTo(ThemeMode.DARK)
        assertThat(s.darkStyle).isEqualTo(DarkStyle.SOFT_BLACK)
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
    fun adBreakCounterSurvivesRestartAndAlternates() = runBlocking {
        val repo = DataStoreAdBreakRepository(context, scope)
        // نصل إلى بداية فترة الخمسين أيًا كانت الحالة المحفوظة من اختبار سابق
        var s = repo.snapshot()
        while (AdBreakSchedule.threshold(s) != 50 || s.scrollsSinceBreak != 0) {
            do {
                val result = repo.onScroll()
            } while (result != ScrollResult.BreakDue)
            repo.complete()
            s = repo.snapshot()
        }
        repeat(10) { repo.onScroll() }
        assertThat(repo.untilBreak.first { it == 40 }).isEqualTo(40)

        // بعد "إعادة التشغيل" يكمل العدّ من حيث توقف
        val again = reopenedWith(AdBreakState(scrollsSinceBreak = 10, intervalIndex = s.intervalIndex))
        repeat(40) { assertThat(again.onScroll()).isInstanceOf(ScrollResult.Allowed::class.java) }
        assertThat(again.onScroll()).isEqualTo(ScrollResult.BreakDue)

        // الاستراحة المستحقة تبقى مستحقة بعد إعادة التشغيل، ثم تأتي فترة الثلاثين
        val due = reopenedWith(AdBreakState(scrollsSinceBreak = 50, intervalIndex = s.intervalIndex))
        assertThat(due.onScroll()).isEqualTo(ScrollResult.BreakDue)
        due.complete()
        assertThat(due.untilBreak.first { it == 30 }).isEqualTo(30)
    }
}
