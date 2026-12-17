package com.mmlab.oztok.feature.rewarded

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mmlab.oztok.core.domain.repo.BalanceRepository
import com.mmlab.oztok.core.domain.repo.PlanRepository
import com.mmlab.oztok.core.domain.repo.RewardedAds
import com.mmlab.oztok.core.domain.repo.RewardedState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** مراحل الشاشة: انتظار قرار المستخدم ← الإعلان ← انتظار منح الخادم ← تمت الإضافة. */
enum class RewardedPhase { OFFER, LOADING, UNAVAILABLE, WAITING_GRANT, GRANTED }

data class RewardedUiState(val phase: RewardedPhase = RewardedPhase.LOADING, val rewardScrolls: Int = 0)

sealed interface RewardedEvent {
    /** نقرة المستخدم الصريحة: الإعلان لا يبدأ إلا بعدها (إعلانات المكافأة اختيارية). */
    data object Watch : RewardedEvent
    data object Retry : RewardedEvent
}

@HiltViewModel
class RewardedViewModel @Inject constructor(
    private val ads: RewardedAds,
    balance: BalanceRepository,
    plans: PlanRepository,
) : ViewModel() {
    /** الرصيد لحظة فتح الشاشة: نعرف وصول المكافأة حين يزيد. */
    private val startRemaining = MutableStateFlow<Int?>(balance.balance.value.remaining)

    val uiState: StateFlow<RewardedUiState> = combine(ads.state, balance.balance, plans.catalog, startRemaining) { ad, b, catalog, start ->
        val grew = (b.remaining ?: Int.MAX_VALUE) > (start ?: 0)
        val phase = when {
            ad == RewardedState.REWARDED && grew -> RewardedPhase.GRANTED
            ad == RewardedState.REWARDED -> RewardedPhase.WAITING_GRANT
            ad == RewardedState.READY -> RewardedPhase.OFFER
            ad == RewardedState.UNAVAILABLE -> RewardedPhase.UNAVAILABLE
            else -> RewardedPhase.LOADING
        }
        RewardedUiState(phase, catalog.rewardScrolls)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), RewardedUiState())

    init { ads.load() }

    fun onEvent(event: RewardedEvent) {
        when (event) {
            RewardedEvent.Watch -> ads.show()
            RewardedEvent.Retry -> ads.load()
        }
    }

    private companion object {
        const val STOP_TIMEOUT = 5_000L
    }
}
