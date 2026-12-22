package com.mmlab.mechasm.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mmlab.mechasm.core.domain.control.BindingRepository
import com.mmlab.mechasm.core.domain.repo.CrashLogRepository
import com.mmlab.mechasm.core.domain.repo.Settings
import com.mmlab.mechasm.core.domain.repo.SettingsChange
import com.mmlab.mechasm.core.domain.repo.SettingsRepository
import com.mmlab.mechasm.core.domain.voice.VoiceTrainer
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(val settings: Settings = Settings(), val hasCrashReport: Boolean = false)

sealed interface SettingsEvent {
    data class Change(val change: SettingsChange) : SettingsEvent
    data object ClearData : SettingsEvent
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val crashLog: CrashLogRepository,
    private val bindings: BindingRepository,
    private val voice: VoiceTrainer,
) : ViewModel() {
    val uiState: StateFlow<SettingsUiState> = settings.settings.map { SettingsUiState(it, crashLog.report() != null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), SettingsUiState())

    fun onEvent(event: SettingsEvent) {
        viewModelScope.launch {
            when (event) {
                is SettingsEvent.Change -> settings.apply(event.change)

                // كل ما حفظه التطبيق، والإعدادات آخرًا لأن مسحها يعيد أول تشغيل. الرصيد يبقى: ليس بيانات شخصية
                SettingsEvent.ClearData -> {
                    voice.clear()
                    bindings.reset()
                    crashLog.clear()
                    settings.clear()
                }
            }
        }
    }

    private companion object {
        const val STOP_TIMEOUT = 5_000L
    }
}
