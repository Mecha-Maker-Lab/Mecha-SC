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
import com.mmlab.supercontroller.core.domain.repo.WakeWordMode
import com.mmlab.supercontroller.core.domain.sync.SyncController
import com.mmlab.supercontroller.core.domain.sync.SyncStatus
import com.mmlab.supercontroller.core.domain.wake.EnrollResult
import com.mmlab.supercontroller.core.domain.wake.WakeWordTrainer
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

data class SettingsUiState(
    val settings: Settings = Settings(),
    val hasCrashReport: Boolean = false,
    val sync: SyncStatus = SyncStatus(),
    val wake: WakeUi = WakeUi(),
)

/** كلمة التنبيه: عدد التسجيلات، وهل نستمع الآن لتسجيل، ونتيجة آخر تسجيل. */
data class WakeUi(val samples: Int = 0, val recording: Boolean = false, val last: EnrollResult? = null)

sealed interface SettingsEvent {
    data class SetTheme(val mode: ThemeMode) : SettingsEvent
    data class SetDarkStyle(val style: DarkStyle) : SettingsEvent
    data class Change(val change: SettingsChange) : SettingsEvent
    data class SetHaptics(val on: Boolean) : SettingsEvent
    data class SetSound(val on: Boolean) : SettingsEvent

    /** alsoDrive: يحذف نسخ Drive أيضًا. في الحالتين تُفصل المزامنة كي لا يُرسل المسح المحلي حذفًا إلى Drive. */
    data class ClearData(val alsoDrive: Boolean) : SettingsEvent
    data class SetSync(val on: Boolean) : SettingsEvent
    data object SyncNow : SettingsEvent
    data object Disconnect : SettingsEvent
    data class Import(val text: String) : SettingsEvent
    data object RecordWake : SettingsEvent
    data object ClearWake : SettingsEvent
}

/** ملف نسخة الإعدادات: الربط والأتمتة فقط، ولا أي بيانات اعتماد. */
@Serializable
data class SettingsBackup(val format: Int = 1, val bindings: Map<String, String> = emptyMap(), val automations: List<Automation> = emptyList())

/** رسائل قصيرة تظهر أسفل الإعدادات. */
enum class SettingsMessage { IMPORTED, INVALID, DRIVE_CLEAR_FAILED }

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
    private val sync: SyncController,
    private val wake: WakeWordTrainer,
) : ViewModel() {
    private val wakeLocal = MutableStateFlow(WakeUi())
    val uiState: StateFlow<SettingsUiState> = combine(settings.settings, sync.status, wake.samples, wakeLocal) { s, st, n, w ->
        SettingsUiState(s, crashLog.report() != null, st, w.copy(samples = n))
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), SettingsUiState())

    private val resultsFlow = MutableSharedFlow<SettingsMessage>(extraBufferCapacity = 2)
    val results: SharedFlow<SettingsMessage> = resultsFlow

    fun onEvent(event: SettingsEvent) {
        viewModelScope.launch {
            when (event) {
                is SettingsEvent.SetTheme -> settings.setThemeMode(event.mode)

                is SettingsEvent.SetDarkStyle -> settings.setDarkStyle(event.style)

                is SettingsEvent.Change -> settings.apply(event.change)

                is SettingsEvent.SetHaptics -> settings.setHaptics(event.on)

                is SettingsEvent.SetSound -> settings.setCommandSound(event.on)

                // «امسح بياناتي» من الهاتف (ومن Drive إن اختار): الإعدادات والربط والأتمتة والسجل والإحصاءات وبيانات الاعتماد
                is SettingsEvent.ClearData -> {
                    if (event.alsoDrive && !sync.clearRemote()) {
                        resultsFlow.emit(SettingsMessage.DRIVE_CLEAR_FAILED)
                        return@launch
                    }
                    sync.disconnect()
                    settings.clear()
                    bindings.reset()
                    automations.all().forEach { automations.delete(it.id) }
                    history.purgeOlderThan(Long.MAX_VALUE)
                    stats.clear()
                    devices.orElse(null)?.forgetAll()
                    credentials.clear()
                    crashLog.clear()
                    wake.clear()
                }

                // تسجيل مرة واحدة؛ بعد اكتمال الثلاث يبدأ «سجّل من جديد» بمسح القديم
                SettingsEvent.RecordWake -> {
                    if (wakeLocal.value.recording) return@launch
                    if (wake.samples.value >= WAKE_SAMPLES) wake.clear()
                    wakeLocal.value = WakeUi(recording = true)
                    wakeLocal.value = WakeUi(last = wake.record())
                }

                SettingsEvent.ClearWake -> {
                    wake.clear()
                    settings.apply(SettingsChange.WakeWord(WakeWordMode.OFF))
                    wakeLocal.value = WakeUi()
                }

                is SettingsEvent.Import -> resultsFlow.emit(import(event.text))

                is SettingsEvent.SetSync -> sync.setEnabled(event.on)

                SettingsEvent.SyncNow -> sync.requestSync()

                SettingsEvent.Disconnect -> sync.disconnect()
            }
        }
    }

    /** نص ملف النسخة (بلا أسرار: ترويسات Webhook تُحذف). */
    suspend fun exportText(): String {
        val b = bindings.overrides.first().map { (k, v) -> Bindings.encodeKey(k) to Bindings.encode(v) }.toMap()
        val list = automations.all().map(AutomationCodec::stripSecrets)
        return json.encodeToString(SettingsBackup.serializer(), SettingsBackup(bindings = b, automations = list))
    }

    private suspend fun import(text: String): SettingsMessage {
        if (text.length > MAX_FILE) return SettingsMessage.INVALID
        val backup = runCatching { json.decodeFromString(SettingsBackup.serializer(), text) }.getOrNull() ?: return SettingsMessage.INVALID
        if (backup.format != 1) return SettingsMessage.INVALID
        backup.bindings.forEach { (k, v) ->
            val key = Bindings.decodeKey(k) ?: return@forEach
            val (ok, a) = Bindings.decode(v)
            if (ok) bindings.set(key, a)
        }
        backup.automations.forEach { automations.save(it) }
        return SettingsMessage.IMPORTED
    }

    private companion object {
        const val STOP_TIMEOUT = 5_000L
        const val WAKE_SAMPLES = 3
        const val MAX_FILE = 1024 * 1024
        val json = Json(AutomationCodec.json) { }
    }
}
