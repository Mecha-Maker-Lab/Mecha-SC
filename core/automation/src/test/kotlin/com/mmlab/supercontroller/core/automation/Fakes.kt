package com.mmlab.supercontroller.core.automation

import android.content.Intent
import com.mmlab.supercontroller.core.control.AppLinks
import com.mmlab.supercontroller.core.domain.ads.AdBreakSchedule
import com.mmlab.supercontroller.core.domain.ads.AdBreakState
import com.mmlab.supercontroller.core.domain.ads.CommandResult
import com.mmlab.supercontroller.core.domain.automation.ActionResult
import com.mmlab.supercontroller.core.domain.automation.Automation
import com.mmlab.supercontroller.core.domain.automation.AutomationRepository
import com.mmlab.supercontroller.core.domain.automation.TriggerEvent
import com.mmlab.supercontroller.core.domain.control.ControlMethod
import com.mmlab.supercontroller.core.domain.devices.Device
import com.mmlab.supercontroller.core.domain.devices.DeviceHub
import com.mmlab.supercontroller.core.domain.devices.Scene
import com.mmlab.supercontroller.core.domain.repo.AdBreakRepository
import com.mmlab.supercontroller.core.domain.repo.CommandStatsRepository
import com.mmlab.supercontroller.core.domain.repo.DailyStats
import com.mmlab.supercontroller.core.domain.repo.DarkStyle
import com.mmlab.supercontroller.core.domain.repo.Settings
import com.mmlab.supercontroller.core.domain.repo.SettingsChange
import com.mmlab.supercontroller.core.domain.repo.SettingsRepository
import com.mmlab.supercontroller.core.domain.repo.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf

/** إعدادات في الذاكرة تسجّل التغييرات المطلوبة. */
class FakeSettings(var s: Settings = Settings()) : SettingsRepository {
    val changes = mutableListOf<SettingsChange>()
    override val settings = MutableStateFlow(s)
    override suspend fun current() = s
    override suspend fun setEnabled(value: Boolean) = Unit
    override suspend fun setCarDevice(address: String, name: String) = Unit
    override suspend fun setReversed(value: Boolean) = Unit
    override suspend fun setSafetyAccepted() = Unit
    override suspend fun setOnboardingDone() = Unit
    override suspend fun setWelcomeShown() = Unit
    override suspend fun setThemeMode(mode: ThemeMode) = Unit
    override suspend fun setDarkStyle(style: DarkStyle) = Unit
    override suspend fun incrementSession() = Unit
    override suspend fun setMethodEnabled(method: ControlMethod, enabled: Boolean) {
        s = s.copy(enabledMethods = if (enabled) s.enabledMethods + method else s.enabledMethods - method)
    }
    override suspend fun setHaptics(enabled: Boolean) = Unit
    override suspend fun setCommandSound(enabled: Boolean) = Unit
    override suspend fun apply(change: SettingsChange) {
        changes += change
    }
    override suspend fun clear() = Unit
}

/** مستودع أتمتة في الذاكرة. */
class FakeAutomations(vararg initial: Automation) : AutomationRepository {
    private val flow = MutableStateFlow(initial.toList())
    override val automations: Flow<List<Automation>> = flow
    override suspend fun all() = flow.value
    override suspend fun get(id: String) = flow.value.firstOrNull { it.id == id }
    override suspend fun save(automation: Automation) {
        flow.value = flow.value.filterNot { it.id == automation.id } + automation
    }
    override suspend fun delete(id: String) {
        flow.value = flow.value.filterNot { it.id == id }
    }
    override suspend fun restore(id: String) = Unit
}

/** مركز أجهزة وهمي يسجّل الأوامر. */
class FakeHub : DeviceHub {
    val calls = mutableListOf<String>()
    override val devices: Flow<List<Device>> = flowOf(emptyList())
    override val scenes: Flow<List<Scene>> = flowOf(emptyList())
    override val events: Flow<TriggerEvent> = emptyFlow()
    override suspend fun power(deviceId: String, on: Boolean) = ActionResult.Done.also { calls += "power:$deviceId:$on" }
    override suspend fun runScene(sceneId: String) = ActionResult.Done.also { calls += "scene:$sceneId" }
    override suspend fun setValue(deviceId: String, attribute: String, value: String) = ActionResult.Done.also { calls += "set:$deviceId:$attribute=$value" }
    override suspend fun forgetAll() = Unit
}

class FakeAdBreaks : AdBreakRepository {
    private var state = AdBreakState()
    override val untilBreak: StateFlow<Int> = MutableStateFlow(AdBreakSchedule.untilBreak(state))
    override suspend fun onCommand(): CommandResult {
        val (next, r) = AdBreakSchedule.onCommand(state)
        state = next
        return r
    }
    override suspend fun complete() = Unit
}

class FakeStats : CommandStatsRepository {
    override suspend fun record(method: String, app: String, atUtcMs: Long) = Unit
    override fun lastDays(days: Int): Flow<List<DailyStats>> = flowOf(emptyList())
    override suspend fun clear() = Unit
}

class FakeLinks : AppLinks {
    override fun adBreakIntent() = Intent("ad_break")
    override fun homeIntent() = Intent("home")
}
