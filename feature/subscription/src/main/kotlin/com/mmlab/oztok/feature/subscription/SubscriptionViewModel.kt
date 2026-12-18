package com.mmlab.oztok.feature.subscription

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mmlab.oztok.core.domain.plan.Plan
import com.mmlab.oztok.core.domain.repo.BalanceRepository
import com.mmlab.oztok.core.domain.repo.BillingRepository
import com.mmlab.oztok.core.domain.repo.PlanRepository
import com.mmlab.oztok.core.domain.repo.ProductPrice
import com.mmlab.oztok.core.domain.repo.PurchaseStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SubscriptionUiState(
    val loading: Boolean = true,
    val plans: List<Plan> = emptyList(),
    val prices: Map<String, ProductPrice> = emptyMap(),
    val currentPlanId: String = "free",
    val status: PurchaseStatus = PurchaseStatus.IDLE,
)

sealed interface SubscriptionEvent {
    data object Load : SubscriptionEvent
    data class Buy(val productId: String) : SubscriptionEvent
    data object Restore : SubscriptionEvent
}

/** قائمة الخطط من Remote Config بأسعارها من Google Play. */
@HiltViewModel
class SubscriptionViewModel @Inject constructor(private val plans: PlanRepository, private val billing: BillingRepository, balance: BalanceRepository) :
    ViewModel() {
    private val loading = MutableStateFlow(true)

    val uiState: StateFlow<SubscriptionUiState> = combine(plans.catalog, billing.prices, billing.status, balance.balance, loading) {
            catalog,
            prices,
            status,
            b,
            l,
        ->
        SubscriptionUiState(loading = l, plans = catalog.paidPlans, prices = prices, currentPlanId = b.planId, status = status)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), SubscriptionUiState())

    init {
        onEvent(SubscriptionEvent.Load)
    }

    fun onEvent(event: SubscriptionEvent) {
        when (event) {
            SubscriptionEvent.Load -> viewModelScope.launch {
                loading.value = true
                plans.refresh()
                billing.loadPrices(plans.catalog.value.paidPlans.mapNotNull { it.productId })
                loading.value = false
            }

            is SubscriptionEvent.Buy -> viewModelScope.launch { billing.purchase(event.productId) }

            SubscriptionEvent.Restore -> viewModelScope.launch { billing.restore() }
        }
    }

    private companion object {
        const val STOP_TIMEOUT = 5_000L
    }
}
