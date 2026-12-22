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
import kotlinx.coroutines.flow.first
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
    val powered: Boolean = true,
    val proMode: Boolean = false,
    val cardOrder: List<String> = emptyList(),
    val pinned: Set<String> = emptySet(),
    val guide: GuideStep? = null,
    val offerBubble: Boolean = false,
)

/** خطوات البداية: تفعيل التحكم، ثم أول أمر ناجح. */
enum class GuideStep { ACCESS, FIRST_COMMAND }

object HomeTips {
    const val GUIDE = "home"
    const val BUBBLE = "bubble_offer"
}

sealed interface HomeEvent {
    data class Resumed(val accessibilityEnabled: Boolean) : HomeEvent
    data class SetMethod(val method: ControlMethod, val enabled: Boolean) : HomeEvent
    data class SetMode(val mode: QuickMode?) : HomeEvent
    data class SetPower(val on: Boolean) : HomeEvent
    data class MoveCard(val key: String, val by: Int) : HomeEvent
    data class PinCard(val key: String, val pinned: Boolean) : HomeEvent
    data object EnableBubble : HomeEvent
    data class TipSeen(val tip: String) : HomeEvent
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
        val succeeded = HomeTips.GUIDE in s.seenTips
        HomeUiState(
            accessibilityEnabled = access,
            methods = s.enabledMethods,
            quickMode = s.quickMode,
            balance = b,
            adsAllowed = !edition.ownerUnlocked && AdBreakSchedule.adsAllowed(s.sessionCount),
            untilBreak = left,
            carConnected = connected,
            powered = s.enabled,
            proMode = s.proMode,
            cardOrder = s.cardOrder,
            pinned = s.pinnedCards,
            guide = when {
                succeeded -> null
                !access -> GuideStep.ACCESS
                else -> GuideStep.FIRST_COMMAND
            },
            offerBubble = succeeded && !s.mikaBubble && HomeTips.BUBBLE !in s.seenTips,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), HomeUiState())

    init {
        // أول أمر ناجح يُعرف من عدّاد الأوامر، وعنده ينتهي الدليل للأبد
        viewModelScope.launch {
            adBreaks.untilBreak.first { it < AdBreakSchedule.INTERVAL }
            settings.apply(SettingsChange.TipSeen(HomeTips.GUIDE))
        }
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

    @Suppress("CyclomaticComplexMethod") // توزيع أحداث بلا منطق
    fun onEvent(event: HomeEvent) {
        when (event) {
            is HomeEvent.Resumed -> accessibility.value = event.accessibilityEnabled

            is HomeEvent.SetMethod -> viewModelScope.launch { settings.setMethodEnabled(event.method, event.enabled) }

            is HomeEvent.SetMode -> change(SettingsChange.Mode(event.mode))

            is HomeEvent.SetPower -> viewModelScope.launch { settings.setEnabled(event.on) }

            is HomeEvent.MoveCard -> viewModelScope.launch {
                val s = settings.current()
                settings.apply(SettingsChange.CardOrder(HomeCards.move(s.cardOrder, s.pinnedCards, event.key, event.by)))
            }

            is HomeEvent.PinCard -> change(SettingsChange.PinCard(event.key, event.pinned))

            HomeEvent.EnableBubble -> change(SettingsChange.MikaBubble(true), SettingsChange.TipSeen(HomeTips.BUBBLE))

            is HomeEvent.TipSeen -> change(SettingsChange.TipSeen(event.tip))
        }
    }

    private fun change(vararg changes: SettingsChange) = viewModelScope.launch { changes.forEach { settings.apply(it) } }

    private companion object {
        const val STOP_TIMEOUT = 5_000L
    }
}
