package com.mmlab.oztok.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mmlab.oztok.core.control.CarConnectionMonitor
import com.mmlab.oztok.core.domain.repo.BalanceRepository
import com.mmlab.oztok.core.domain.repo.BalanceView
import com.mmlab.oztok.core.domain.repo.PlanRepository
import com.mmlab.oztok.core.domain.repo.SettingsRepository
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
    val balance: BalanceView = BalanceView(false, "free", 0, 0, null, false),
    /** اسم الخطة بالعربية والإنجليزية؛ الشاشة تختار حسب اللغة. */
    val planNames: Map<String, String> = emptyMap(),
    val planId: String = "free",
    val rewardScrolls: Int = 0,
    val accessibilityEnabled: Boolean = true,
    val carName: String? = null,
    val carConnected: Boolean = false,
    val showBanner: Boolean = false,
)

sealed interface HomeEvent {
    data class SetEnabled(val enabled: Boolean) : HomeEvent
    data class Resumed(val accessibilityEnabled: Boolean) : HomeEvent
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val settings: SettingsRepository,
    balance: BalanceRepository,
    plans: PlanRepository,
    private val car: CarConnectionMonitor,
) : ViewModel() {
    private val accessibility = MutableStateFlow(true)

    val uiState: StateFlow<HomeUiState> = combine(settings.settings, balance.balance, plans.catalog, accessibility, car.carConnected) {
            s,
            b,
            catalog,
            access,
            connected,
        ->
        val plan = catalog.plan(b.planId)
        HomeUiState(
            enabled = s.enabled,
            balance = b,
            planNames = plan.name.ifEmpty { mapOf("en" to plan.id) },
            planId = plan.id,
            rewardScrolls = catalog.rewardScrolls,
            accessibilityEnabled = access,
            carName = s.carDeviceName,
            carConnected = connected,
            // لا إعلانات للمشتركين، ولا في الجلسة الأولى الكاملة
            showBanner = b.loaded && !b.isSubscriber && s.sessionCount >= 2,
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
