package com.mmlab.oztok.core.domain.repo

import com.mmlab.oztok.core.domain.balance.DeductResult
import com.mmlab.oztok.core.domain.plan.PlanCatalog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** إعدادات المستخدم المحفوظة على الجهاز. */
data class Settings(
    val enabled: Boolean = true,
    val carDeviceAddress: String? = null,
    val carDeviceName: String? = null,
    val reversed: Boolean = false,
    val safetyAccepted: Boolean = false,
    val onboardingDone: Boolean = false,
)

interface SettingsRepository {
    val settings: Flow<Settings>
    suspend fun current(): Settings
    suspend fun setEnabled(value: Boolean)
    suspend fun setCarDevice(address: String, name: String)
    suspend fun setReversed(value: Boolean)
    suspend fun setSafetyAccepted()
    suspend fun setOnboardingDone()
}

/** ما تعرضه الشاشة الرئيسية عن الرصيد. remaining = null ⇒ بلا حد. */
data class BalanceView(
    val loaded: Boolean,
    val planId: String,
    val remaining: Int?,
    val quota: Int,
    val nextResetMillis: Long?,
    val isSubscriber: Boolean,
)

interface BalanceRepository {
    val balance: StateFlow<BalanceView>

    /** خصم ضغطة (محليًا فورًا، ثم مزامنة في الخلفية). */
    suspend fun deduct(): DeductResult

    /** إرسال الخصومات المنتظرة للخادم. يُرجع true عند النجاح. */
    suspend fun sync(): Boolean
}

interface PlanRepository {
    val catalog: StateFlow<PlanCatalog>
    suspend fun refresh()
}

/** الحساب: تسجيل الدخول بحساب Google إلزامي. */
interface AuthRepository {
    val userId: StateFlow<String?>
}
