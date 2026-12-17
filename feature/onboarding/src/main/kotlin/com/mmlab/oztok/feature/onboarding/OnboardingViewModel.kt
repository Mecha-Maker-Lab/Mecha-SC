package com.mmlab.oztok.feature.onboarding

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mmlab.oztok.core.control.CarConnectionMonitor
import com.mmlab.oztok.core.control.PairedDevice
import com.mmlab.oztok.core.domain.repo.AppResult
import com.mmlab.oztok.core.domain.repo.AuthRepository
import com.mmlab.oztok.core.domain.repo.ErrorKind
import com.mmlab.oztok.core.domain.repo.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** خطوات أول تشغيل بالترتيب المطلوب. */
enum class OnboardingStep { SAFETY, SIGN_IN, ACCESSIBILITY, DEVICE }

data class OnboardingUiState(
    val step: OnboardingStep = OnboardingStep.SAFETY,
    val signingIn: Boolean = false,
    val error: ErrorKind? = null,
    val accessibilityEnabled: Boolean = false,
    val bluetoothPermission: Boolean = false,
    val devices: List<PairedDevice> = emptyList(),
    val selectedAddress: String? = null,
    val finished: Boolean = false,
)

sealed interface OnboardingEvent {
    data object AcceptSafety : OnboardingEvent
    data object SignIn : OnboardingEvent
    data object ContinueFromAccessibility : OnboardingEvent

    /** عند العودة للشاشة من إعدادات النظام أو بعد نتيجة الإذن. */
    data class Refresh(val accessibilityEnabled: Boolean) : OnboardingEvent
    data class SelectDevice(val device: PairedDevice) : OnboardingEvent
    data object Finish : OnboardingEvent
}

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val auth: AuthRepository,
    private val car: CarConnectionMonitor,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val state = MutableStateFlow(OnboardingUiState(step = saved.get<String>(KEY_STEP)?.let(OnboardingStep::valueOf) ?: OnboardingStep.SAFETY))
    val uiState: StateFlow<OnboardingUiState> = state.asStateFlow()

    init {
        // نبدأ من أول خطوة لم تكتمل (مثلًا بعد إغلاق التطبيق في المنتصف)
        viewModelScope.launch {
            val s = settings.current()
            val first = when {
                !s.safetyAccepted -> OnboardingStep.SAFETY
                auth.userId.value == null -> OnboardingStep.SIGN_IN
                else -> state.value.step.coerceAtLeast(OnboardingStep.ACCESSIBILITY)
            }
            go(first)
            state.update { it.copy(selectedAddress = s.carDeviceAddress) }
        }
    }

    fun onEvent(event: OnboardingEvent) {
        when (event) {
            OnboardingEvent.AcceptSafety -> viewModelScope.launch {
                settings.setSafetyAccepted()
                go(if (auth.userId.value == null) OnboardingStep.SIGN_IN else OnboardingStep.ACCESSIBILITY)
            }

            OnboardingEvent.SignIn -> viewModelScope.launch {
                state.update { it.copy(signingIn = true, error = null) }
                when (val r = auth.signInWithGoogle()) {
                    is AppResult.Success -> {
                        state.update { it.copy(signingIn = false) }
                        go(OnboardingStep.ACCESSIBILITY)
                    }
                    is AppResult.Failure -> state.update { it.copy(signingIn = false, error = r.kind) }
                }
            }

            OnboardingEvent.ContinueFromAccessibility -> if (state.value.accessibilityEnabled) go(OnboardingStep.DEVICE)

            is OnboardingEvent.Refresh -> state.update {
                it.copy(
                    accessibilityEnabled = event.accessibilityEnabled,
                    bluetoothPermission = car.hasPermission(),
                    devices = car.pairedDevices(),
                )
            }

            is OnboardingEvent.SelectDevice -> viewModelScope.launch {
                settings.setCarDevice(event.device.address, event.device.name)
                state.update { it.copy(selectedAddress = event.device.address) }
            }

            OnboardingEvent.Finish -> viewModelScope.launch {
                if (state.value.selectedAddress == null) return@launch
                settings.setOnboardingDone()
                car.checkCurrentConnection()
                state.update { it.copy(finished = true) }
            }
        }
    }

    private fun go(step: OnboardingStep) {
        saved[KEY_STEP] = step.name
        state.update { it.copy(step = step, error = null) }
    }

    private companion object {
        const val KEY_STEP = "step"
    }
}
