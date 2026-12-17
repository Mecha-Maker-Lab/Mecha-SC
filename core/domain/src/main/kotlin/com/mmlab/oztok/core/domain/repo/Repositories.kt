package com.mmlab.oztok.core.domain.repo

import com.mmlab.oztok.core.domain.balance.DeductResult
import com.mmlab.oztok.core.domain.plan.PlanCatalog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** المظهر: يتبع النظام افتراضيًا. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** نمط الداكن: أسود خالص (افتراضي) أو أسود ناعم. */
enum class DarkStyle { PURE_BLACK, SOFT_BLACK }

/** إعدادات المستخدم المحفوظة على الجهاز. */
data class Settings(
    val enabled: Boolean = true,
    val carDeviceAddress: String? = null,
    val carDeviceName: String? = null,
    val reversed: Boolean = false,
    val safetyAccepted: Boolean = false,
    val onboardingDone: Boolean = false,
    val welcomeShown: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val darkStyle: DarkStyle = DarkStyle.PURE_BLACK,
    /** عدد مرات فتح التطبيق: لا إعلانات في الجلسة الأولى الكاملة. */
    val sessionCount: Int = 0,
)

interface SettingsRepository {
    val settings: Flow<Settings>
    suspend fun current(): Settings
    suspend fun setEnabled(value: Boolean)
    suspend fun setCarDevice(address: String, name: String)
    suspend fun setReversed(value: Boolean)
    suspend fun setSafetyAccepted()
    suspend fun setOnboardingDone()
    suspend fun setWelcomeShown()
    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setDarkStyle(style: DarkStyle)
    suspend fun incrementSession()

    /** مسح بيانات هذا الهاتف (الإعدادات والاختيارات). الرصيد على الخادم لا يتأثر. */
    suspend fun clear()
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

/** الحساب: تسجيل الدخول بحساب Google إلزامي (عبر Credential Manager ثم Firebase Auth). */
interface AuthRepository {
    val userId: StateFlow<String?>
    suspend fun signInWithGoogle(): AppResult<Unit>
    suspend fun signOut()
}

/** منتج اشتراك من Google Play بسعره المحلي. */
data class ProductPrice(val productId: String, val formattedPrice: String, val billingPeriod: String)

/** حالة آخر عملية شراء تظهر للمستخدم. */
enum class PurchaseStatus { IDLE, PENDING, VERIFYING, ACTIVE, FAILED }

/** اشتراكات Google Play: الأسعار، والشراء، والاستعادة. التحقق والمنح على الخادم فقط. */
interface BillingRepository {
    val prices: StateFlow<Map<String, ProductPrice>>
    val status: StateFlow<PurchaseStatus>
    suspend fun loadPrices(productIds: List<String>)
    suspend fun purchase(productId: String): AppResult<Unit>

    /** إعادة إرسال الاشتراكات النشطة للخادم (عند كل تشغيل، وبعد إعادة التثبيت). */
    suspend fun restore(): AppResult<Unit>
}

/** حالة الإعلان بمكافأة. */
enum class RewardedState { LOADING, READY, SHOWING, REWARDED, UNAVAILABLE }

/** الإعلان بمكافأة: اختياري دائمًا، ويبدأ فقط بعد نقرة المستخدم. المكافأة يمنحها الخادم (SSV). */
interface RewardedAds {
    val state: StateFlow<RewardedState>
    fun load()
    fun show()
}

/** سجل الأعطال المحلي: بيانات تقنية فقط (لا نصوص المستخدم)، آخر 5 أعطال. */
interface CrashLogRepository {
    fun record(error: Throwable, lastScreens: List<String>)

    /** نص تقني جاهز للإرفاق برسالة "تواصل معنا"، أو null إن لم توجد أعطال. */
    fun report(): String?
    fun hasUnreadCrash(): Boolean
    fun markRead()
    fun clear()
}
