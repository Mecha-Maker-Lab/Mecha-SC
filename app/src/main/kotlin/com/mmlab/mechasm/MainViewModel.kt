package com.mmlab.mechasm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mmlab.mechasm.core.domain.edition.Edition
import com.mmlab.mechasm.core.domain.repo.Settings
import com.mmlab.mechasm.core.domain.repo.SettingsChange
import com.mmlab.mechasm.core.domain.repo.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MainUiState(val settings: Settings, val adsActive: Boolean) {
    val needsOnboarding: Boolean get() = !settings.onboardingDone
}

@HiltViewModel
class MainViewModel @Inject constructor(private val settings: SettingsRepository, edition: Edition) : ViewModel() {
    /** null حتى تُقرأ الإعدادات؛ تبقى شاشة النظام ظاهرة حتى ذلك. */
    val uiState: StateFlow<MainUiState?> = settings.settings.map { MainUiState(it, adsActive = !edition.ownerUnlocked && it.onboardingDone) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        // يبقى ViewModel عبر تغييرات الإعداد، فيُحسب كل فتح للتطبيق جلسةً واحدة
        viewModelScope.launch { settings.apply(SettingsChange.NewSession) }
    }
}
