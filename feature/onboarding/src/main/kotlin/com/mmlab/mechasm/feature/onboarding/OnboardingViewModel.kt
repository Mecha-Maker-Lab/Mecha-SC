package com.mmlab.mechasm.feature.onboarding

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mmlab.mechasm.core.control.TryArea
import com.mmlab.mechasm.core.control.TryState
import com.mmlab.mechasm.core.domain.control.ControlMethod
import com.mmlab.mechasm.core.domain.repo.SettingsChange
import com.mmlab.mechasm.core.domain.repo.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** أول تشغيل ثلاث خطوات: اختر الطريقة ← اسمح بالتحكم ← جرّب زرك على فيديو تدريب. */
enum class OnboardingStep { METHOD, PERMISSION, TRY }

data class OnboardingUiState(
    val step: OnboardingStep = OnboardingStep.METHOD,
    val method: ControlMethod = ControlMethod.VOLUME_BUTTONS,
    val accessibilityEnabled: Boolean = false,
    val feed: TryState = TryState(),
    val finished: Boolean = false,
)

sealed interface OnboardingEvent {
    data class Choose(val method: ControlMethod) : OnboardingEvent
    data class Refresh(val accessibilityEnabled: Boolean) : OnboardingEvent
    data object Next : OnboardingEvent
    data object Back : OnboardingEvent

    /** خطوة التجربة ظاهرة أم لا. */
    data class Trying(val on: Boolean) : OnboardingEvent
    data object Finish : OnboardingEvent
}

@HiltViewModel
class OnboardingViewModel @Inject constructor(private val settings: SettingsRepository, private val tryArea: TryArea, private val saved: SavedStateHandle) :
    ViewModel() {
    private val local = MutableStateFlow(
        OnboardingUiState(
            step = OnboardingStep.entries.firstOrNull { it.name == saved.get<String>(KEY_STEP) } ?: OnboardingStep.METHOD,
            method = ControlMethod.entries.firstOrNull { it.name == saved.get<String>(KEY_METHOD) } ?: ControlMethod.VOLUME_BUTTONS,
        ),
    )
    val uiState: StateFlow<OnboardingUiState> = combine(local, tryArea.state) { l, feed -> l.copy(feed = feed) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, local.value)
    private var trying: Job? = null

    fun onEvent(e: OnboardingEvent) {
        when (e) {
            is OnboardingEvent.Choose -> viewModelScope.launch {
                // طريقة واحدة في البداية؛ الباقي يُضاف من الإعدادات
                ControlMethod.entries.forEach { settings.apply(SettingsChange.Method(it, it == e.method)) }
                saved[KEY_METHOD] = e.method.name
                local.update { it.copy(method = e.method) }
                go(if (local.value.accessibilityEnabled) OnboardingStep.TRY else OnboardingStep.PERMISSION)
            }

            is OnboardingEvent.Refresh -> local.update { it.copy(accessibilityEnabled = e.accessibilityEnabled) }

            OnboardingEvent.Next -> go(OnboardingStep.TRY)

            OnboardingEvent.Back -> go(OnboardingStep.METHOD)

            is OnboardingEvent.Trying -> {
                trying?.cancel()
                trying = if (e.on) viewModelScope.launch { tryArea.run(local.value.method) } else null
            }

            OnboardingEvent.Finish -> viewModelScope.launch {
                settings.apply(SettingsChange.OnboardingDone)
                local.update { it.copy(finished = true) }
            }
        }
    }

    private fun go(step: OnboardingStep) {
        saved[KEY_STEP] = step.name
        local.update { it.copy(step = step) }
    }

    private companion object {
        const val KEY_STEP = "step"
        const val KEY_METHOD = "method"
    }
}
