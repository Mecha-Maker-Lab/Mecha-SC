package com.mmlab.supercontroller.core.domain

import com.google.common.truth.Truth.assertThat
import com.mmlab.supercontroller.core.domain.ads.AdBreakSchedule
import com.mmlab.supercontroller.core.domain.ads.AdBreakState
import com.mmlab.supercontroller.core.domain.ads.ScrollResult
import com.mmlab.supercontroller.core.domain.control.ControlAction
import com.mmlab.supercontroller.core.domain.control.ControlEngine
import com.mmlab.supercontroller.core.domain.control.Decision
import com.mmlab.supercontroller.core.domain.control.ForegroundCheck
import com.mmlab.supercontroller.core.domain.control.MediaKeyCodes
import com.mmlab.supercontroller.core.domain.repo.AdBreakRepository
import com.mmlab.supercontroller.core.domain.repo.Settings
import com.mmlab.supercontroller.core.domain.repo.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Test

class ControlEngineTest {
    private class FakeSettings(var s: Settings = Settings(enabled = true, sessionCount = 2)) : SettingsRepository {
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
        override suspend fun setThemeMode(mode: com.mmlab.supercontroller.core.domain.repo.ThemeMode) = Unit
        override suspend fun setDarkStyle(style: com.mmlab.supercontroller.core.domain.repo.DarkStyle) = Unit
        override suspend fun incrementSession() = Unit
        override suspend fun clear() = Unit
    }

    /** عدّاد حقيقي (منطق AdBreakSchedule) في الذاكرة. */
    private class FakeAdBreaks(var state: AdBreakState = AdBreakState()) : AdBreakRepository {
        var scrolls = 0
        override val untilBreak: StateFlow<Int> = MutableStateFlow(AdBreakSchedule.untilBreak(state))
        override suspend fun onScroll(): ScrollResult {
            val (next, r) = AdBreakSchedule.onScroll(state)
            if (r is ScrollResult.Allowed) scrolls++
            state = next
            return r
        }
        override suspend fun complete() {
            state = AdBreakSchedule.complete(state)
        }
    }

    private val tiktok = ForegroundCheck { true }
    private val other = ForegroundCheck { false }

    @Test fun nextPerformsAndCounts() = runTest {
        val b = FakeAdBreaks()
        val d = ControlEngine(FakeSettings(), b).onKey(MediaKeyCodes.NEXT, tiktok)
        assertThat(d).isEqualTo(Decision.Perform(ControlAction.NEXT_VIDEO, 49, counted = true))
        assertThat(b.scrolls).isEqualTo(1)
    }

    @Test fun playPauseIsNotCounted() = runTest {
        val b = FakeAdBreaks(AdBreakState(scrollsSinceBreak = 50))
        val d = ControlEngine(FakeSettings(), b).onKey(MediaKeyCodes.PLAY_PAUSE, tiktok)
        assertThat(d).isEqualTo(Decision.Perform(ControlAction.TOGGLE_PLAY, null, counted = false))
        assertThat(b.scrolls).isEqualTo(0)
    }

    @Test fun rapidPressesEachCount() = runTest {
        val b = FakeAdBreaks()
        val e = ControlEngine(FakeSettings(), b)
        repeat(5) { e.onKey(MediaKeyCodes.NEXT, tiktok) }
        assertThat(b.scrolls).isEqualTo(5)
    }

    @Test fun nothingHappensOutsideTikTok() = runTest {
        val b = FakeAdBreaks()
        assertThat(ControlEngine(FakeSettings(), b).onKey(MediaKeyCodes.NEXT, other)).isEqualTo(Decision.Ignore)
        assertThat(b.scrolls).isEqualTo(0)
    }

    @Test fun mainSwitchOffIgnoresEverything() = runTest {
        val e = ControlEngine(FakeSettings(Settings(enabled = false, sessionCount = 2)), FakeAdBreaks())
        assertThat(e.onKey(MediaKeyCodes.NEXT, tiktok)).isEqualTo(Decision.Ignore)
        assertThat(e.onKey(MediaKeyCodes.PLAY_PAUSE, tiktok)).isEqualTo(Decision.Ignore)
    }

    @Test fun reverseSettingIsApplied() = runTest {
        val e = ControlEngine(FakeSettings(Settings(enabled = true, reversed = true, sessionCount = 2)), FakeAdBreaks())
        assertThat((e.onKey(MediaKeyCodes.NEXT, tiktok) as Decision.Perform).action).isEqualTo(ControlAction.PREVIOUS_VIDEO)
    }

    @Test fun fiftyScrollsThenAdBreak() = runTest {
        val e = ControlEngine(FakeSettings(), FakeAdBreaks())
        repeat(50) { assertThat(e.onKey(MediaKeyCodes.NEXT, tiktok)).isInstanceOf(Decision.Perform::class.java) }
        assertThat(e.onKey(MediaKeyCodes.NEXT, tiktok)).isEqualTo(Decision.AdBreak)
        assertThat(e.onKey(MediaKeyCodes.PREVIOUS, tiktok)).isEqualTo(Decision.AdBreak)
    }

    @Test fun afterBreakThirtyScrollsThenAdBreak() = runTest {
        val b = FakeAdBreaks(AdBreakState(scrollsSinceBreak = 50))
        val e = ControlEngine(FakeSettings(), b)
        b.complete()
        repeat(30) { assertThat(e.onKey(MediaKeyCodes.NEXT, tiktok)).isInstanceOf(Decision.Perform::class.java) }
        assertThat(e.onKey(MediaKeyCodes.NEXT, tiktok)).isEqualTo(Decision.AdBreak)
    }

    @Test fun firstSessionHasNoAdBreaks() = runTest {
        val b = FakeAdBreaks(AdBreakState(scrollsSinceBreak = 50))
        val e = ControlEngine(FakeSettings(Settings(enabled = true, sessionCount = 1)), b)
        assertThat(e.onKey(MediaKeyCodes.NEXT, tiktok)).isEqualTo(Decision.Perform(ControlAction.NEXT_VIDEO, null, counted = false))
        assertThat(b.scrolls).isEqualTo(0)
    }
}
