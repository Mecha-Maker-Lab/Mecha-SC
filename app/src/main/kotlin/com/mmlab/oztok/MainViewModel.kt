package com.mmlab.oztok

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mmlab.oztok.core.data.FirebaseGate
import com.mmlab.oztok.core.domain.config.AppFeatures
import com.mmlab.oztok.core.domain.repo.AuthRepository
import com.mmlab.oztok.core.domain.repo.BalanceRepository
import com.mmlab.oztok.core.domain.repo.PlanRepository
import com.mmlab.oztok.core.domain.repo.Settings
import com.mmlab.oztok.core.domain.repo.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MainUiState(val settings: Settings, val needsOnboarding: Boolean, val isSubscriber: Boolean) {
    /** لا إعلانات في الجلسة الأولى ولا للمشتركين (الإعلان بمكافأة مستثنى لأنه بطلب المستخدم). */
    val adsAllowed: Boolean get() = !isSubscriber && settings.sessionCount >= 2
}

@HiltViewModel
class MainViewModel @Inject constructor(
    private val settings: SettingsRepository,
    balance: BalanceRepository,
    auth: AuthRepository,
    plans: PlanRepository,
    gate: FirebaseGate,
    features: AppFeatures,
) : ViewModel() {
    /** null حتى تُقرأ الإعدادات؛ تبقى شاشة النظام ظاهرة حتى ذلك. */
    val state: StateFlow<MainUiState?> = combine(settings.settings, auth.userId, balance.balance) { s, uid, b ->
        MainUiState(
            settings = s,
            // تسجيل الدخول إلزامي متى كان Firebase مهيأ، إلا في نسخة التجربة
            needsOnboarding = !s.onboardingDone || (gate.available && uid == null && !features.guestMode),
            isSubscriber = b.isSubscriber,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        // يبقى ViewModel عبر تغييرات الإعداد، فيُحسب كل فتح للتطبيق جلسةً واحدة
        viewModelScope.launch {
            settings.incrementSession()
            plans.refresh()
        }
    }

    fun welcomeDone() {
        viewModelScope.launch { settings.setWelcomeShown() }
    }
}
