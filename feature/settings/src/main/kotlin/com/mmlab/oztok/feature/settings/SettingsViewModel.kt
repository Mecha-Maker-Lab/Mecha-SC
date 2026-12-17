package com.mmlab.oztok.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mmlab.oztok.core.control.ButtonTestEvent
import com.mmlab.oztok.core.control.CarConnectionMonitor
import com.mmlab.oztok.core.control.ControlBus
import com.mmlab.oztok.core.control.PairedDevice
import com.mmlab.oztok.core.domain.repo.AuthRepository
import com.mmlab.oztok.core.domain.repo.BillingRepository
import com.mmlab.oztok.core.domain.repo.CrashLogRepository
import com.mmlab.oztok.core.domain.repo.DarkStyle
import com.mmlab.oztok.core.domain.repo.Settings
import com.mmlab.oztok.core.domain.repo.SettingsRepository
import com.mmlab.oztok.core.domain.repo.ThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val settings: Settings = Settings(),
    val devices: List<PairedDevice> = emptyList(),
    val bluetoothPermission: Boolean = false,
    val testing: Boolean = false,
    val lastTest: ButtonTestEvent? = null,
    val hasCrashReport: Boolean = false,
)

sealed interface SettingsEvent {
    data class SetEnabled(val value: Boolean) : SettingsEvent
    data class SetReversed(val value: Boolean) : SettingsEvent
    data class SelectCar(val device: PairedDevice) : SettingsEvent
    data class SetTheme(val mode: ThemeMode) : SettingsEvent
    data class SetDarkStyle(val style: DarkStyle) : SettingsEvent
    data object RefreshDevices : SettingsEvent
    data class SetTesting(val active: Boolean) : SettingsEvent
    data object Restore : SettingsEvent
    data object ClearData : SettingsEvent
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val car: CarConnectionMonitor,
    private val bus: ControlBus,
    private val billing: BillingRepository,
    private val auth: AuthRepository,
    private val crashLog: CrashLogRepository,
) : ViewModel() {
    private val devices = MutableStateFlow(car.pairedDevices())
    private val permission = MutableStateFlow(car.hasPermission())
    private val lastTest = MutableStateFlow<ButtonTestEvent?>(null)

    val uiState: StateFlow<SettingsUiState> = combine(settings.settings, devices, permission, bus.buttonTestMode, lastTest) { s, d, p, t, last ->
        SettingsUiState(s, d, p, t, last, crashLog.report() != null)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), SettingsUiState())

    init {
        bus.buttonTestEvents.onEach { lastTest.value = it }.launchIn(viewModelScope)
    }

    fun onEvent(event: SettingsEvent) {
        when (event) {
            is SettingsEvent.SetEnabled -> viewModelScope.launch {
                settings.setEnabled(event.value)
                if (event.value) car.checkCurrentConnection()
            }

            is SettingsEvent.SetReversed -> viewModelScope.launch { settings.setReversed(event.value) }

            is SettingsEvent.SelectCar -> viewModelScope.launch {
                settings.setCarDevice(event.device.address, event.device.name)
                car.checkCurrentConnection()
            }

            is SettingsEvent.SetTheme -> viewModelScope.launch { settings.setThemeMode(event.mode) }

            is SettingsEvent.SetDarkStyle -> viewModelScope.launch { settings.setDarkStyle(event.style) }

            SettingsEvent.RefreshDevices -> {
                permission.value = car.hasPermission()
                devices.value = car.pairedDevices()
            }

            is SettingsEvent.SetTesting -> {
                lastTest.value = null
                if (event.active) car.startButtonTest(bus) else car.endButtonTest(bus)
            }

            SettingsEvent.Restore -> viewModelScope.launch { billing.restore() }

            SettingsEvent.ClearData -> viewModelScope.launch {
                car.endButtonTest(bus)
                settings.clear()
                crashLog.clear()
                auth.signOut()
            }
        }
    }

    // الخروج من الشاشة يوقف وضع الاختبار دائمًا
    override fun onCleared() {
        if (bus.buttonTestMode.value) car.endButtonTest(bus)
    }

    private companion object {
        const val STOP_TIMEOUT = 5_000L
    }
}
