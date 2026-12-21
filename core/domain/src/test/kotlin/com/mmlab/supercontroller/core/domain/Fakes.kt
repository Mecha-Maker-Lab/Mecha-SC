package com.mmlab.supercontroller.core.domain

import com.mmlab.supercontroller.core.domain.ads.AdBreakSchedule
import com.mmlab.supercontroller.core.domain.ads.AdBreakState
import com.mmlab.supercontroller.core.domain.ads.CommandResult
import com.mmlab.supercontroller.core.domain.repo.AdBreakRepository
import com.mmlab.supercontroller.core.domain.repo.DarkStyle
import com.mmlab.supercontroller.core.domain.repo.Settings
import com.mmlab.supercontroller.core.domain.repo.SettingsRepository
import com.mmlab.supercontroller.core.domain.repo.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** إعدادات في الذاكرة للاختبارات. */
class FakeSettings(var s: Settings = Settings(enabled = true, sessionCount = 2)) : SettingsRepository {
    override val settings = MutableStateFlow(s)
    override suspend fun current() = s
    override suspend fun setEnabled(value: Boolean) {
        s = s.copy(enabled = value)
    }
    override suspend fun setCarDevice(address: String, name: String) = Unit
    override suspend fun setReversed(value: Boolean) = Unit
    override suspend fun setSafetyAccepted() = Unit
    override suspend fun setOnboardingDone() = Unit
    override suspend fun setWelcomeShown() = Unit
    override suspend fun setThemeMode(mode: ThemeMode) = Unit
    override suspend fun setDarkStyle(style: DarkStyle) = Unit
    override suspend fun incrementSession() {
        s = s.copy(sessionCount = s.sessionCount + 1)
    }
    override suspend fun setMethodEnabled(method: com.mmlab.supercontroller.core.domain.control.ControlMethod, enabled: Boolean) {
        s = s.copy(enabledMethods = if (enabled) s.enabledMethods + method else s.enabledMethods - method)
    }
    override suspend fun setHaptics(enabled: Boolean) {
        s = s.copy(haptics = enabled)
    }
    override suspend fun setCommandSound(enabled: Boolean) {
        s = s.copy(commandSound = enabled)
    }
    override suspend fun apply(change: com.mmlab.supercontroller.core.domain.repo.SettingsChange) = Unit
    override suspend fun clear() = Unit
}

/** عدّاد استراحات حقيقي (منطق AdBreakSchedule) في الذاكرة. */
class FakeAdBreaks(var state: AdBreakState = AdBreakState()) : AdBreakRepository {
    override val untilBreak: StateFlow<Int> = MutableStateFlow(AdBreakSchedule.untilBreak(state))
    override suspend fun onCommand(): CommandResult {
        val (next, r) = AdBreakSchedule.onCommand(state)
        state = next
        return r
    }
    override suspend fun complete() {
        state = AdBreakSchedule.complete(state)
    }
}
