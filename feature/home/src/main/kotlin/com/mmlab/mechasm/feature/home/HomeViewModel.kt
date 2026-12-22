package com.mmlab.mechasm.feature.home

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mmlab.mechasm.core.control.SocialLauncher
import com.mmlab.mechasm.core.domain.control.BindingKey
import com.mmlab.mechasm.core.domain.control.BindingRepository
import com.mmlab.mechasm.core.domain.control.Bindings
import com.mmlab.mechasm.core.domain.control.Command
import com.mmlab.mechasm.core.domain.control.ControlMethod
import com.mmlab.mechasm.core.domain.control.DefaultBindings
import com.mmlab.mechasm.core.domain.control.PressType
import com.mmlab.mechasm.core.domain.control.SocialApp
import com.mmlab.mechasm.core.domain.di.IoDispatcher
import com.mmlab.mechasm.core.domain.edition.Edition
import com.mmlab.mechasm.core.domain.repo.BalanceRepository
import com.mmlab.mechasm.core.domain.repo.RewardOutcome
import com.mmlab.mechasm.core.domain.repo.RewardedAds
import com.mmlab.mechasm.core.domain.repo.SettingsChange
import com.mmlab.mechasm.core.domain.repo.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** بطاقة تطبيق: [icon] أيقونته المثبّتة على الهاتف، أو null فنعرض حرفه الأول. */
@Immutable
data class AppCard(val app: SocialApp, val installed: Boolean, val icon: ImageBitmap? = null)

data class HomeUiState(
    val powered: Boolean = true,
    val accessibilityEnabled: Boolean = true,
    val methods: Set<ControlMethod> = setOf(ControlMethod.VOLUME_BUTTONS),
    /** عمل كل ضغطة على الزر الرئيسي للطريقة الأولى؛ فارغ ⇒ لا طريقة بأزرار. */
    val presses: Map<PressType, Command?> = DefaultBindings.standard,
    val apps: List<AppCard> = SocialApp.entries.map { AppCard(it, installed = true) },
    /** الأوامر المتبقية، أو null = بلا حد (نسخة المالك). */
    val balance: Int? = null,
    val adBusy: Boolean = false,
    val adMessage: RewardOutcome? = null,
)

sealed interface HomeEvent {
    data class Resumed(val accessibilityEnabled: Boolean) : HomeEvent
    data class SetPower(val on: Boolean) : HomeEvent

    /** زر «تشغيل» في بطاقة التطبيق: يشغّل التحكم ويفتح التطبيق. */
    data class Start(val app: SocialApp) : HomeEvent
    data object WatchAd : HomeEvent
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val balance: BalanceRepository,
    bindings: BindingRepository,
    private val rewarded: RewardedAds,
    private val launcher: SocialLauncher,
    edition: Edition,
    @IoDispatcher private val io: CoroutineDispatcher,
) : ViewModel() {
    private val local = MutableStateFlow(HomeUiState())

    val uiState: StateFlow<HomeUiState> = combine(local, settings.settings, balance.balance, bindings.overrides) { l, s, left, o ->
        l.copy(
            powered = s.enabled,
            methods = s.enabledMethods,
            presses = pressesOf(s.enabledMethods, Bindings.merge(DefaultBindings.all, o)),
            balance = left.takeUnless { edition.ownerUnlocked },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), HomeUiState())

    fun onEvent(event: HomeEvent) {
        when (event) {
            is HomeEvent.Resumed -> {
                local.update { it.copy(accessibilityEnabled = event.accessibilityEnabled) }
                loadApps()
            }

            is HomeEvent.SetPower -> viewModelScope.launch { settings.apply(SettingsChange.Enabled(event.on)) }

            is HomeEvent.Start -> viewModelScope.launch {
                settings.apply(SettingsChange.Enabled(true))
                launcher.startSession()
                launcher.open(event.app)
            }

            HomeEvent.WatchAd -> watchAd()
        }
    }

    // المثبّتة أولًا، وتُحدَّث عند كل عودة (قد يكون ثبّت تطبيقًا للتو)
    private fun loadApps() = viewModelScope.launch {
        val cards = withContext(io) {
            val installed = launcher.installed()
            SocialApp.entries.sortedByDescending { it in installed }.map { app ->
                AppCard(app, app in installed, if (app in installed) launcher.icon(app)?.toBitmap(ICON_PX, ICON_PX)?.asImageBitmap() else null)
            }
        }
        local.update { it.copy(apps = cards) }
    }

    private fun watchAd() {
        if (local.value.adBusy) return
        local.update { it.copy(adBusy = true, adMessage = null) }
        viewModelScope.launch {
            val outcome = rewarded.show()
            if (outcome == RewardOutcome.EARNED) balance.reward()
            local.update { it.copy(adBusy = false, adMessage = outcome) }
        }
    }

    private fun pressesOf(methods: Set<ControlMethod>, bindings: Map<BindingKey, Command>): Map<PressType, Command?> {
        val method = listOf(ControlMethod.VOLUME_BUTTONS, ControlMethod.BLUETOOTH).firstOrNull { it in methods } ?: return emptyMap()
        return DefaultBindings.presses(method, bindings)
    }

    private companion object {
        const val STOP_TIMEOUT = 5_000L
        const val ICON_PX = 144
    }
}
