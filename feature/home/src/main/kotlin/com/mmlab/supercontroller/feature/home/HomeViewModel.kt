package com.mmlab.supercontroller.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mmlab.supercontroller.core.control.CarConnectionMonitor
import com.mmlab.supercontroller.core.domain.ads.AdBreakSchedule
import com.mmlab.supercontroller.core.domain.automation.Clock
import com.mmlab.supercontroller.core.domain.control.ControlMethod
import com.mmlab.supercontroller.core.domain.edition.Edition
import com.mmlab.supercontroller.core.domain.monetization.EntitlementRepository
import com.mmlab.supercontroller.core.domain.monetization.EntitlementRules
import com.mmlab.supercontroller.core.domain.monetization.Tier
import com.mmlab.supercontroller.core.domain.repo.AdBreakRepository
import com.mmlab.supercontroller.core.domain.repo.QuickMode
import com.mmlab.supercontroller.core.domain.repo.SettingsChange
import com.mmlab.supercontroller.core.domain.repo.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** الرصيد كما يُعرض: غير محدود (المالك أو Pro)، أو رقم من الإيجار الموقَّع، أو غير معروف قبل أول اتصال. */
sealed interface Balance {
    data object Unlimited : Balance
    data class Tokens(val count: Int) : Balance
    data object Unknown : Balance
}

data class HomeUiState(
    val accessibilityEnabled: Boolean = true,
    val methods: Set<ControlMethod> = setOf(ControlMethod.BLUETOOTH_MEDIA),
    val quickMode: QuickMode? = null,
    val balance: Balance = Balance.Unknown,
    val adsAllowed: Boolean = false,
    val untilBreak: Int = AdBreakSchedule.INTERVAL,
    val carConnected: Boolean = false,
    val showTip: Boolean = false,
)

sealed interface HomeEvent {
    data class Resumed(val accessibilityEnabled: Boolean) : HomeEvent
    data class SetMethod(val method: ControlMethod, val enabled: Boolean) : HomeEvent
    data class SetMode(val mode: QuickMode) : HomeEvent
    data object TipSeen : HomeEvent
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val settings: SettingsRepository,
    adBreaks: AdBreakRepository,
    car: CarConnectionMonitor,
    private val entitlements: EntitlementRepository,
    private val edition: Edition,
    private val clock: Clock,
) : ViewModel() {
    private val accessibility = MutableStateFlow(true)
    private val balance = MutableStateFlow<Balance>(Balance.Unknown)

    val uiState: StateFlow<HomeUiState> = combine(settings.settings, adBreaks.untilBreak, accessibility, car.carConnected, balance) {
            s,
            left,
            access,
            connected,
            b,
        ->
        HomeUiState(
            accessibilityEnabled = access,
            methods = s.enabledMethods,
            quickMode = s.quickMode,
            balance = b,
            adsAllowed = !edition.ownerUnlocked && AdBreakSchedule.adsAllowed(s.sessionCount),
            untilBreak = left,
            carConnected = connected,
            showTip = TIP !in s.seenTips,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), HomeUiState())

    init {
        // الرصيد يتبع الاستحقاق الموقَّع؛ لا يُحسب محليًا أبدًا
        viewModelScope.launch {
            entitlements.entitlement.map { e ->
                val tier = EntitlementRules.effectiveTier(e, entitlements.installId(), clock.nowUtcMs())
                when {
                    edition.ownerUnlocked || tier == Tier.PRO -> Balance.Unlimited
                    else -> entitlements.leaseRemaining()?.let { Balance.Tokens(it) } ?: Balance.Unknown
                }
            }.collect { balance.value = it }
        }
    }

    fun onEvent(event: HomeEvent) {
        when (event) {
            is HomeEvent.Resumed -> accessibility.value = event.accessibilityEnabled

            is HomeEvent.SetMethod -> viewModelScope.launch { settings.setMethodEnabled(event.method, event.enabled) }

            is HomeEvent.SetMode -> viewModelScope.launch {
                val next = if (uiState.value.quickMode == event.mode) null else event.mode
                settings.apply(SettingsChange.Mode(next))
            }

            HomeEvent.TipSeen -> viewModelScope.launch { settings.apply(SettingsChange.TipSeen(TIP)) }
        }
    }

    private companion object {
        const val STOP_TIMEOUT = 5_000L
        const val TIP = "home"
    }
}
