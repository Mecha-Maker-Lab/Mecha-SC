package com.mmlab.supercontroller.core.domain.monetization

import kotlinx.coroutines.flow.StateFlow

/** نوع المنتج في المتجر. */
enum class ProductKind { SUBSCRIPTION, TOKENS }

/** منتج كما يعرضه Google Play (السعر منسّق من Play، لا يُكتب في الكود أبدًا). */
data class StoreProduct(val id: String, val kind: ProductKind, val price: String, val hasTrial: Boolean = false)

/** معرّفات المنتجات الثابتة في Play Console. */
object ProductIds {
    const val BASIC = "sc_basic"
    const val ADVANCED = "sc_advanced"
    const val PRO = "sc_pro"
    const val TOKENS_500 = "sc_tokens_500"
    const val TOKENS_2000 = "sc_tokens_2000"
    const val TOKENS_10000 = "sc_tokens_10000"
    val subscriptions = listOf(BASIC, ADVANCED, PRO)
    val packs = listOf(TOKENS_500, TOKENS_2000, TOKENS_10000)

    fun tierOf(id: String): Tier? = when (id) {
        BASIC -> Tier.BASIC
        ADVANCED -> Tier.ADVANCED
        PRO -> Tier.PRO
        else -> null
    }
}

/** حالة المتجر للواجهة. */
sealed interface StoreState {
    data object Loading : StoreState
    data object Unavailable : StoreState
    data class Ready(val products: List<StoreProduct>) : StoreState
}

/** نتيجة الشراء أو الاستعادة بعد تحقق الخادم. */
enum class PurchaseResult { VERIFIED, PENDING, CANCELLED, FAILED, OFFLINE }

/**
 * بوابة المتجر: Google Play Billing في نسخة play، وفارغة في نسخة المالك (كل شيء مفتوح).
 * كل شراء يُرسل للخادم للتحقق، والامتياز لا يُمنح إلا باستحقاق موقَّع يعود منه.
 */
interface StoreGateway {
    val state: StateFlow<StoreState>
    suspend fun refresh()

    /** [host] هو النشاط الحالي (Activity) الذي تتطلبه نافذة الشراء. */
    suspend fun buy(host: Any, productId: String): PurchaseResult
    suspend fun restore(): PurchaseResult
}

/** خادم Super Controller (Firebase). كل الاستجابات موقّعة، والعميل لا يمنح نفسه شيئًا. */
interface ServerApi {
    /** هل الخادم مُعدّ في هذا البناء؟ (بناء بلا إعداد Firebase يعمل دون اتصال). */
    val configured: Boolean

    /** يتحقق من شراء ويعيد غلاف استحقاق موقّعًا (JSON) أو null. */
    suspend fun verifyPurchase(productId: String, purchaseToken: String): String?
    suspend fun entitlement(): String?
    suspend fun lease(): String?

    /** يرسل الصرف المحلي ويعيد معرّفات التشغيل التي قبلها الخادم. */
    suspend fun reconcile(runIds: List<Pair<String, String>>): Set<String>
}

/** مكافآت الإعلانات (اختيارية دائمًا). المكافأة تُمنح من الخادم بعد تحقق AdMob SSV فقط. */
enum class RewardKind { AD_FREE_HOUR, TOKENS_30, AUTOMATION_SLOT }

interface RewardedAds {
    /** هل الإعلانات المكافئة متاحة في هذا البناء والجلسة؟ */
    val available: Boolean

    /** يعرض الإعلان؛ true إن أكمله المستخدم (المنح الفعلي من الخادم). */
    suspend fun show(host: Any, reward: RewardKind): Boolean
}
