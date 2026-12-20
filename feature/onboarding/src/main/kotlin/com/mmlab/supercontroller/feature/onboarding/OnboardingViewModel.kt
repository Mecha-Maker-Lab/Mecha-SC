package com.mmlab.supercontroller.feature.onboarding

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mmlab.supercontroller.core.control.CarConnectionMonitor
import com.mmlab.supercontroller.core.control.PairedDevice
import com.mmlab.supercontroller.core.domain.repo.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** خطوات أول تشغيل بالترتيب المطلوب. */
enum class OnboardingStep { SAFETY, ACCESSIBILITY, DEVICE }

data class OnboardingUiState(
    val step: OnboardingStep = OnboardingStep.SAFETY,
    val accessibilityEnabled: Boolean = false,
    val bluetoothPermission: Boolean = false,
    val devices: List<PairedDevice> = emptyList(),
    val selectedAddress: String? = null,
    val finished: Boolean = false,
)

sealed interface OnboardingEvent {
    data object AcceptSafety : OnboardingEvent
    data object ContinueFromAccessibility : OnboardingEvent

    /** عند العودة للشاشة من إعدادات النظام أو بعد نتيجة الإذن. */
    data class Refresh(val accessibilityEnabled: Boolean) : OnboardingEvent
    data class SelectDevice(val device: PairedDevice) : OnboardingEvent
    data object Finish : OnboardingEvent
}

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val car: CarConnectionMonitor,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val mutableState = MutableStateFlow(
        OnboardingUiState(step = saved.get<String>(KEY_STEP)?.let { runCatching { OnboardingStep.valueOf(it) }.getOrNull() } ?: OnboardingStep.SAFETY),
    )
    val uiState: StateFlow<OnboardingUiState> = mutableState.asStateFlow()

    init {
        // نبدأ من أول خطوة لم تكتمل (مثلًا بعد إغلاق التطبيق في المنتصف)
        viewModelScope.launch {
            val s = settings.current()
            val first = when {
                !s.safetyAccepted -> OnboardingStep.SAFETY
                else -> mutableState.value.step.coerceAtLeast(OnboardingStep.ACCESSIBILITY)
            }
            go(first)
            mutableState.update { it.copy(selectedAddress = s.carDeviceAddress) }
        }
    }

    fun onEvent(event: OnboardingEvent) {
        when (event) {
            OnboardingEvent.AcceptSafety -> viewModelScope.launch {
                settings.setSafetyAccepted()
                go(OnboardingStep.ACCESSIBILITY)
            }

            OnboardingEvent.ContinueFromAccessibility -> if (mutableState.value.accessibilityEnabled) go(OnboardingStep.DEVICE)

            is OnboardingEvent.Refresh -> mutableState.update {
                it.copy(
                    accessibilityEnabled = event.accessibilityEnabled,
                    bluetoothPermission = car.hasPermission(),
                    devices = car.pairedDevices(),
                )
            }

            is OnboardingEvent.SelectDevice -> viewModelScope.launch {
                settings.setCarDevice(event.device.address, event.device.name)
                mutableState.update { it.copy(selectedAddress = event.device.address) }
            }

            OnboardingEvent.Finish -> viewModelScope.launch {
                if (mutableState.value.selectedAddress == null) return@launch
                settings.setOnboardingDone()
                car.checkCurrentConnection()
                mutableState.update { it.copy(finished = true) }
            }
        }
    }

    private fun go(step: OnboardingStep) {
        saved[KEY_STEP] = step.name
        mutableState.update { it.copy(step = step) }
    }

    private companion object {
        const val KEY_STEP = "step"
    }
}
