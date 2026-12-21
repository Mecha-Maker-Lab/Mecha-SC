package com.mmlab.supercontroller

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mmlab.supercontroller.core.domain.monetization.AdsPolicy
import com.mmlab.supercontroller.core.domain.repo.Settings
import com.mmlab.supercontroller.core.domain.repo.SettingsRepository
import com.mmlab.supercontroller.server.EntitlementSync
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MainUiState(val settings: Settings, val adsActive: Boolean) {
    val needsOnboarding: Boolean get() = !settings.onboardingDone
}

@HiltViewModel
class MainViewModel @Inject constructor(private val settings: SettingsRepository, private val ads: AdsPolicy, private val sync: EntitlementSync) :
    ViewModel() {
    private val adsActive = MutableStateFlow(false)

    /** null حتى تُقرأ الإعدادات؛ تبقى شاشة النظام ظاهرة حتى ذلك. */
    val uiState: StateFlow<MainUiState?> = combine(settings.settings, adsActive) { s, a -> MainUiState(s, a) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        // يبقى ViewModel عبر تغييرات الإعداد، فيُحسب كل فتح للتطبيق جلسةً واحدة
        viewModelScope.launch {
            settings.incrementSession()
            sync.sync()
            refreshAds()
        }
    }

    /** بعد شراء أو مكافأة: تتغير حالة الإعلانات. */
    fun refreshAds() {
        viewModelScope.launch { adsActive.value = ads.adsActive() }
    }
}
