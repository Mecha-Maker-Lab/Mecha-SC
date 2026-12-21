package com.mmlab.supercontroller.feature.store

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mmlab.supercontroller.core.domain.automation.Clock
import com.mmlab.supercontroller.core.domain.edition.Edition
import com.mmlab.supercontroller.core.domain.monetization.EntitlementRepository
import com.mmlab.supercontroller.core.domain.monetization.EntitlementRules
import com.mmlab.supercontroller.core.domain.monetization.PurchaseResult
import com.mmlab.supercontroller.core.domain.monetization.RewardKind
import com.mmlab.supercontroller.core.domain.monetization.RewardedAds
import com.mmlab.supercontroller.core.domain.monetization.StoreGateway
import com.mmlab.supercontroller.core.domain.monetization.StoreState
import com.mmlab.supercontroller.core.domain.monetization.Tier
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class StoreUiState(
    val owner: Boolean = false,
    val store: StoreState = StoreState.Loading,
    val tier: Tier = Tier.NONE,
    val busy: Boolean = false,
    val rewardsAvailable: Boolean = false,
)

@HiltViewModel
class StoreViewModel @Inject constructor(
    private val gateway: StoreGateway,
    private val rewarded: RewardedAds,
    entitlements: EntitlementRepository,
    edition: Edition,
    clock: Clock,
) : ViewModel() {
    private val busy = MutableStateFlow(false)
    private val tier = MutableStateFlow(Tier.NONE)
    private val resultsFlow = MutableSharedFlow<PurchaseResult>(extraBufferCapacity = 2)
    val results: SharedFlow<PurchaseResult> = resultsFlow

    val uiState: StateFlow<StoreUiState> = combine(gateway.state, tier, busy) { s, t, b ->
        StoreUiState(edition.ownerUnlocked, s, t, b, rewarded.available)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), StoreUiState(owner = edition.ownerUnlocked))

    init {
        viewModelScope.launch { gateway.refresh() }
        viewModelScope.launch {
            entitlements.entitlement.collect { tier.value = EntitlementRules.effectiveTier(it, entitlements.installId(), clock.nowUtcMs()) }
        }
    }

    // عملية واحدة في كل مرة؛ الزر يتعطل حتى يرد الخادم
    private fun busyWhile(block: suspend () -> PurchaseResult) {
        if (busy.value) return
        viewModelScope.launch {
            busy.value = true
            resultsFlow.emit(runCatching { block() }.getOrDefault(PurchaseResult.FAILED))
            busy.value = false
        }
    }

    fun buy(host: Any, productId: String) = busyWhile { gateway.buy(host, productId) }

    fun restore() = busyWhile { gateway.restore() }

    fun reward(host: Any, kind: RewardKind) = busyWhile {
        if (rewarded.show(host, kind)) PurchaseResult.PENDING else PurchaseResult.CANCELLED
    }

    private companion object {
        const val STOP_TIMEOUT = 5_000L
    }
}
