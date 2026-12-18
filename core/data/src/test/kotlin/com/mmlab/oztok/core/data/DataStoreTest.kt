package com.mmlab.oztok.core.data

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.mmlab.oztok.core.data.balance.DataStoreLedgerStore
import com.mmlab.oztok.core.data.settings.DataStoreSettingsRepository
import com.mmlab.oztok.core.domain.balance.LedgerState
import com.mmlab.oztok.core.domain.balance.PendingOp
import com.mmlab.oztok.core.domain.repo.DarkStyle
import com.mmlab.oztok.core.domain.repo.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** الحفظ المحلي الحقيقي في DataStore: الإعدادات ونسخة الرصيد دون إنترنت. */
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

    @Test(timeout = 20_000)
    fun ledgerSurvivesRestart() = runBlocking {
        val store = DataStoreLedgerStore(context)
        assertThat(store.load()).isEqualTo(LedgerState())
        val state = LedgerState(pending = listOf(PendingOp("op-1", 42L)))
        store.save(state)
        assertThat(DataStoreLedgerStore(context).load()).isEqualTo(state)
    }
}
