package com.mmlab.supercontroller.feature.onboarding

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mmlab.supercontroller.core.domain.control.ControlMethod
import com.mmlab.supercontroller.core.domain.repo.ControlGoal
import com.mmlab.supercontroller.core.domain.repo.QuickMode
import com.mmlab.supercontroller.core.domain.repo.SettingsChange
import com.mmlab.supercontroller.core.domain.repo.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** خطوات أول تشغيل: ترحيب ميكا (مرة) ← سؤال واحد ← إفصاح الوصول ← تحذير السلامة. */
enum class OnboardingStep { WELCOME, GOAL, ACCESSIBILITY, SAFETY }

data class OnboardingUiState(
    val step: OnboardingStep = OnboardingStep.WELCOME,
    val goal: ControlGoal? = null,
    val accessibilityEnabled: Boolean = false,
    val finished: Boolean = false,
)

sealed interface OnboardingEvent {
    data object Next : OnboardingEvent
    data class ChooseGoal(val goal: ControlGoal) : OnboardingEvent
    data class Refresh(val accessibilityEnabled: Boolean) : OnboardingEvent
    data object AcceptSafety : OnboardingEvent
}

@HiltViewModel
class OnboardingViewModel @Inject constructor(private val settings: SettingsRepository, private val saved: SavedStateHandle) : ViewModel() {
    private val state = MutableStateFlow(
        OnboardingUiState(step = saved.get<String>(KEY_STEP)?.let { runCatching { OnboardingStep.valueOf(it) }.getOrNull() } ?: OnboardingStep.WELCOME),
    )
    val uiState: StateFlow<OnboardingUiState> = state.asStateFlow()

    init {
        // ترحيب ميكا مرة واحدة فقط
        viewModelScope.launch {
            if (settings.current().welcomeShown && state.value.step == OnboardingStep.WELCOME) go(OnboardingStep.GOAL)
        }
    }

    fun onEvent(e: OnboardingEvent) {
        when (e) {
            OnboardingEvent.Next -> when (state.value.step) {
                OnboardingStep.WELCOME -> viewModelScope.launch {
                    settings.setWelcomeShown()
                    go(OnboardingStep.GOAL)
                }

                OnboardingStep.ACCESSIBILITY -> go(OnboardingStep.SAFETY)

                else -> Unit
            }

            is OnboardingEvent.ChooseGoal -> viewModelScope.launch {
                prepare(e.goal)
                state.update { it.copy(goal = e.goal) }
                // البيت لا يحتاج خدمة الوصول: نتخطاها (التطبيق يعمل جزئيًا بدونها)
                go(if (e.goal == ControlGoal.HOME) OnboardingStep.SAFETY else OnboardingStep.ACCESSIBILITY)
            }

            is OnboardingEvent.Refresh -> state.update { it.copy(accessibilityEnabled = e.accessibilityEnabled) }

            OnboardingEvent.AcceptSafety -> viewModelScope.launch {
                settings.setSafetyAccepted()
                settings.setOnboardingDone()
                state.update { it.copy(finished = true) }
            }
        }
    }

    /** يجهّز الإعداد المناسب للهدف مباشرة. */
    private suspend fun prepare(goal: ControlGoal) {
        settings.apply(SettingsChange.Goal(goal))
        when (goal) {
            ControlGoal.CAR -> {
                settings.setMethodEnabled(ControlMethod.BLUETOOTH_MEDIA, true)
                settings.apply(SettingsChange.Mode(QuickMode.CAR))
            }

            ControlGoal.APPS -> {
                settings.setMethodEnabled(ControlMethod.BLUETOOTH_MEDIA, true)
                settings.setMethodEnabled(ControlMethod.VOLUME_BUTTONS, true)
            }

            ControlGoal.HOME -> settings.apply(SettingsChange.Mode(QuickMode.HOME))
        }
    }

    private fun go(step: OnboardingStep) {
        saved[KEY_STEP] = step.name
        state.update { it.copy(step = step) }
    }

    private companion object {
        const val KEY_STEP = "step"
    }
}
