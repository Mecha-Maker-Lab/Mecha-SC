package com.mmlab.oztok.core.domain

import com.google.common.truth.Truth.assertThat
import com.mmlab.oztok.core.domain.balance.DeductResult
import com.mmlab.oztok.core.domain.control.ControlAction
import com.mmlab.oztok.core.domain.control.ControlEngine
import com.mmlab.oztok.core.domain.control.Decision
import com.mmlab.oztok.core.domain.control.ForegroundCheck
import com.mmlab.oztok.core.domain.control.MediaKeyCodes
import com.mmlab.oztok.core.domain.repo.BalanceRepository
import com.mmlab.oztok.core.domain.repo.BalanceView
import com.mmlab.oztok.core.domain.repo.Settings
import com.mmlab.oztok.core.domain.repo.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Test

class ControlEngineTest {
    private class FakeSettings(var s: Settings = Settings(enabled = true)) : SettingsRepository {
        override val settings = MutableStateFlow(s)
        override suspend fun current() = s
        override suspend fun setEnabled(value: Boolean) {
            s = s.copy(enabled = value)
        }
        override suspend fun setCarDevice(address: String, name: String) = Unit
        override suspend fun setReversed(value: Boolean) {
            s = s.copy(reversed = value)
        }
        override suspend fun setSafetyAccepted() = Unit
        override suspend fun setOnboardingDone() = Unit
        override suspend fun setWelcomeShown() = Unit
        override suspend fun setThemeMode(mode: com.mmlab.oztok.core.domain.repo.ThemeMode) = Unit
        override suspend fun setDarkStyle(style: com.mmlab.oztok.core.domain.repo.DarkStyle) = Unit
        override suspend fun incrementSession() = Unit
        override suspend fun clear() = Unit
    }

    private class FakeBalance(var left: Int) : BalanceRepository {
        var deductions = 0
        override val balance: StateFlow<BalanceView> = MutableStateFlow(BalanceView(true, "free", left, 10, null, false))
        override suspend fun deduct(): DeductResult {
            if (left == 0) return DeductResult.Exhausted
            deductions++
            left--
            return DeductResult.Allowed(left)
        }
        override suspend fun sync() = true
    }

    private val tiktok = ForegroundCheck { true }
    private val other = ForegroundCheck { false }

    @Test fun nextPerformsAndDeducts() = runTest {
        val b = FakeBalance(2)
        val d = ControlEngine(FakeSettings(), b).onKey(MediaKeyCodes.NEXT, tiktok)
        assertThat(d).isEqualTo(Decision.Perform(ControlAction.NEXT_VIDEO, 1, counted = true))
        assertThat(b.deductions).isEqualTo(1)
    }

    @Test fun playPauseIsFree() = runTest {
        val b = FakeBalance(0)
        val d = ControlEngine(FakeSettings(), b).onKey(MediaKeyCodes.PLAY_PAUSE, tiktok)
        assertThat(d).isEqualTo(Decision.Perform(ControlAction.TOGGLE_PLAY, null, counted = false))
        assertThat(b.deductions).isEqualTo(0)
    }

    @Test fun rapidPressesEachCount() = runTest {
        val b = FakeBalance(10)
        val e = ControlEngine(FakeSettings(), b)
        repeat(5) { e.onKey(MediaKeyCodes.NEXT, tiktok) }
        assertThat(b.deductions).isEqualTo(5)
    }

    @Test fun nothingHappensOutsideTikTok() = runTest {
        val b = FakeBalance(5)
        assertThat(ControlEngine(FakeSettings(), b).onKey(MediaKeyCodes.NEXT, other)).isEqualTo(Decision.Ignore)
        assertThat(b.deductions).isEqualTo(0)
    }

    @Test fun mainSwitchOffIgnoresEverything() = runTest {
        val b = FakeBalance(5)
        val e = ControlEngine(FakeSettings(Settings(enabled = false)), b)
        assertThat(e.onKey(MediaKeyCodes.NEXT, tiktok)).isEqualTo(Decision.Ignore)
        assertThat(e.onKey(MediaKeyCodes.PLAY_PAUSE, tiktok)).isEqualTo(Decision.Ignore)
    }

    @Test fun reverseSettingIsApplied() = runTest {
        val e = ControlEngine(FakeSettings(Settings(enabled = true, reversed = true)), FakeBalance(5))
        assertThat((e.onKey(MediaKeyCodes.NEXT, tiktok) as Decision.Perform).action).isEqualTo(ControlAction.PREVIOUS_VIDEO)
    }

    @Test fun emptyBalanceStopsScrolling() = runTest {
        assertThat(ControlEngine(FakeSettings(), FakeBalance(0)).onKey(MediaKeyCodes.NEXT, tiktok)).isEqualTo(Decision.Exhausted)
    }
}
