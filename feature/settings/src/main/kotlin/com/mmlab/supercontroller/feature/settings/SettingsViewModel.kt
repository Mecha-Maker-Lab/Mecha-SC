package com.mmlab.supercontroller.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mmlab.supercontroller.core.domain.automation.Automation
import com.mmlab.supercontroller.core.domain.automation.AutomationCodec
import com.mmlab.supercontroller.core.domain.automation.AutomationRepository
import com.mmlab.supercontroller.core.domain.automation.RunHistoryRepository
import com.mmlab.supercontroller.core.domain.control.BindingRepository
import com.mmlab.supercontroller.core.domain.control.Bindings
import com.mmlab.supercontroller.core.domain.repo.CommandStatsRepository
import com.mmlab.supercontroller.core.domain.repo.CrashLogRepository
import com.mmlab.supercontroller.core.domain.repo.CredentialRepository
import com.mmlab.supercontroller.core.domain.repo.DarkStyle
import com.mmlab.supercontroller.core.domain.repo.Settings
import com.mmlab.supercontroller.core.domain.repo.SettingsChange
import com.mmlab.supercontroller.core.domain.repo.SettingsRepository
import com.mmlab.supercontroller.core.domain.repo.ThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

data class SettingsUiState(val settings: Settings = Settings(), val hasCrashReport: Boolean = false)

sealed interface SettingsEvent {
    data class SetTheme(val mode: ThemeMode) : SettingsEvent
    data class SetDarkStyle(val style: DarkStyle) : SettingsEvent
    data class Change(val change: SettingsChange) : SettingsEvent
    data class SetHaptics(val on: Boolean) : SettingsEvent
    data class SetSound(val on: Boolean) : SettingsEvent
    data object ClearData : SettingsEvent
    data class Import(val text: String) : SettingsEvent
}

/** ملف نسخة الإعدادات: الربط والأتمتة فقط، ولا أي بيانات اعتماد. */
@Serializable
data class SettingsBackup(val format: Int = 1, val bindings: Map<String, String> = emptyMap(), val automations: List<Automation> = emptyList())

enum class BackupResult { IMPORTED, INVALID }

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val crashLog: CrashLogRepository,
    private val bindings: BindingRepository,
    private val automations: AutomationRepository,
    private val history: RunHistoryRepository,
    private val stats: CommandStatsRepository,
    private val credentials: CredentialRepository,
    private val devices: java.util.Optional<com.mmlab.supercontroller.core.domain.devices.DeviceHub>,
) : ViewModel() {
    val uiState: StateFlow<SettingsUiState> = settings.settings.map { SettingsUiState(it, crashLog.report() != null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), SettingsUiState())

    private val resultsFlow = MutableSharedFlow<BackupResult>(extraBufferCapacity = 2)
    val results: SharedFlow<BackupResult> = resultsFlow

    fun onEvent(event: SettingsEvent) {
        viewModelScope.launch {
            when (event) {
                is SettingsEvent.SetTheme -> settings.setThemeMode(event.mode)

                is SettingsEvent.SetDarkStyle -> settings.setDarkStyle(event.style)

                is SettingsEvent.Change -> settings.apply(event.change)

                is SettingsEvent.SetHaptics -> settings.setHaptics(event.on)

                is SettingsEvent.SetSound -> settings.setCommandSound(event.on)

                // «امسح بياناتي» على الهاتف: الإعدادات والربط والأتمتة والسجل والإحصاءات وبيانات الاعتماد
                SettingsEvent.ClearData -> {
                    settings.clear()
                    bindings.reset()
                    automations.all().forEach { automations.delete(it.id) }
                    history.purgeOlderThan(Long.MAX_VALUE)
                    stats.clear()
                    devices.orElse(null)?.forgetAll()
                    credentials.clear()
                    crashLog.clear()
                }

                is SettingsEvent.Import -> resultsFlow.emit(import(event.text))
            }
        }
    }

    /** نص ملف النسخة (بلا أسرار: ترويسات Webhook تُحذف). */
    suspend fun exportText(): String {
        val b = bindings.overrides.first().map { (k, v) -> Bindings.encodeKey(k) to Bindings.encode(v) }.toMap()
        val list = automations.all().map(AutomationCodec::stripSecrets)
        return json.encodeToString(SettingsBackup.serializer(), SettingsBackup(bindings = b, automations = list))
    }

    private suspend fun import(text: String): BackupResult {
        if (text.length > MAX_FILE) return BackupResult.INVALID
        val backup = runCatching { json.decodeFromString(SettingsBackup.serializer(), text) }.getOrNull() ?: return BackupResult.INVALID
        if (backup.format != 1) return BackupResult.INVALID
        backup.bindings.forEach { (k, v) ->
            val key = Bindings.decodeKey(k) ?: return@forEach
            val (ok, a) = Bindings.decode(v)
            if (ok) bindings.set(key, a)
        }
        backup.automations.forEach { automations.save(it) }
        return BackupResult.IMPORTED
    }

    private companion object {
        const val STOP_TIMEOUT = 5_000L
        const val MAX_FILE = 1024 * 1024
        val json = Json(AutomationCodec.json) { }
    }
}
