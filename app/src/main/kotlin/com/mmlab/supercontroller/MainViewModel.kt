package com.mmlab.supercontroller

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mmlab.supercontroller.core.domain.ads.AdBreakSchedule
import com.mmlab.supercontroller.core.domain.repo.Settings
import com.mmlab.supercontroller.core.domain.repo.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MainUiState(val settings: Settings) {
    val needsOnboarding: Boolean get() = !settings.onboardingDone

    /** لا إعلانات في الجلسة الأولى الكاملة. */
    val adsAllowed: Boolean get() = AdBreakSchedule.adsAllowed(settings.sessionCount)
}

@HiltViewModel
class MainViewModel @Inject constructor(private val settings: SettingsRepository) : ViewModel() {
    /** null حتى تُقرأ الإعدادات؛ تبقى شاشة النظام ظاهرة حتى ذلك. */
    val state: StateFlow<MainUiState?> = settings.settings.map(::MainUiState).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        // يبقى ViewModel عبر تغييرات الإعداد، فيُحسب كل فتح للتطبيق جلسةً واحدة
        viewModelScope.launch { settings.incrementSession() }
    }

    fun welcomeDone() {
        viewModelScope.launch { settings.setWelcomeShown() }
    }
}
