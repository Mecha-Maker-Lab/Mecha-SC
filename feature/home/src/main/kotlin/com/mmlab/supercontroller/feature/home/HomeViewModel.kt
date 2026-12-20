package com.mmlab.supercontroller.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mmlab.supercontroller.core.control.CarConnectionMonitor
import com.mmlab.supercontroller.core.domain.ads.AdBreakSchedule
import com.mmlab.supercontroller.core.domain.repo.AdBreakRepository
import com.mmlab.supercontroller.core.domain.repo.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val enabled: Boolean = true,
    /** التمريرات المتبقية قبل الإعلان القادم. */
    val untilBreak: Int = AdBreakSchedule.INTERVALS.first(),
    /** false في الجلسة الأولى الكاملة: لا إعلانات ولا عدّ. */
    val adsAllowed: Boolean = false,
    val accessibilityEnabled: Boolean = true,
    val carName: String? = null,
    val carConnected: Boolean = false,
)

sealed interface HomeEvent {
    data class SetEnabled(val enabled: Boolean) : HomeEvent
    data class Resumed(val accessibilityEnabled: Boolean) : HomeEvent
}

@HiltViewModel
class HomeViewModel @Inject constructor(private val settings: SettingsRepository, adBreaks: AdBreakRepository, private val car: CarConnectionMonitor) :
    ViewModel() {
    private val accessibility = MutableStateFlow(true)

    val uiState: StateFlow<HomeUiState> = combine(settings.settings, adBreaks.untilBreak, accessibility, car.carConnected) { s, left, access, connected ->
        HomeUiState(
            enabled = s.enabled,
            untilBreak = left,
            adsAllowed = AdBreakSchedule.adsAllowed(s.sessionCount),
            accessibilityEnabled = access,
            carName = s.carDeviceName,
            carConnected = connected,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), HomeUiState())

    fun onEvent(event: HomeEvent) {
        when (event) {
            is HomeEvent.SetEnabled -> viewModelScope.launch {
                settings.setEnabled(event.enabled)
                // عند التفعيل: إن كانت السيارة متصلة الآن تبدأ الجلسة فورًا
                if (event.enabled) car.checkCurrentConnection()
            }

            is HomeEvent.Resumed -> accessibility.value = event.accessibilityEnabled
        }
    }

    private companion object {
        const val STOP_TIMEOUT = 5_000L
    }
}
