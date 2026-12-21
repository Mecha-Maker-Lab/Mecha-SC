package com.mmlab.supercontroller.core.domain.monetization

/** نتيجة خصم رمز لتشغيل أتمتة. */
enum class SpendResult { Spent, Unlimited, Empty }

/** المحفظة: الجهاز يصرف من إيجار موقَّع فقط، ولا يمنح نفسه رموزًا أبدًا. */
fun interface TokenWallet {
    /** [runId] مفتاح عدم التكرار: نفس التشغيل لا يُخصم مرتين حتى مع إعادة المحاولة. */
    suspend fun spend(runId: String): SpendResult
}

/** مستويات الاشتراك (التطبيق كله). */
enum class Tier { NONE, BASIC, ADVANCED, PRO }

/**
 * إيجار رموز موقَّع من الخادم: حصة + انتهاء، مربوط بالتثبيت. يُصرف دون اتصال ويُسوّى عند الاتصال.
 * [unlimited] لـ Pro مع حد استخدام عادل يومي [dailyCap].
 */
data class Lease(
    val leaseId: String,
    val installId: String,
    val allowance: Int,
    val issuedAtUtcMs: Long,
    val expiresAtUtcMs: Long,
    val unlimited: Boolean = false,
    val dailyCap: Int = 0,
)

/** صرف واحد محلي ينتظر التسوية. */
data class Spend(val runId: String, val leaseId: String, val atUtcMs: Long)

/**
 * دفتر الإيجار (منطق خالص). الصرف المحلي يُحفظ قبل التنفيذ، ويُرسل بمفتاح [Spend.runId] للتسوية؛
 * الخادم يقبل كل runId مرة واحدة فقط، فلا صرف مزدوج.
 */
object LeaseLedger {
    /** هل الإيجار صالح لهذا التثبيت الآن؟ (التوقيع يُتحقق منه قبل الوصول هنا). */
    fun usable(lease: Lease?, installId: String, nowUtcMs: Long): Boolean =
        lease != null && lease.installId == installId && nowUtcMs < lease.expiresAtUtcMs && nowUtcMs >= lease.issuedAtUtcMs - CLOCK_SKEW_MS

    /** المتبقي من الإيجار بعد الصرف المحلي غير المُسوّى. */
    fun remaining(lease: Lease, pending: List<Spend>): Int = (lease.allowance - pending.count { it.leaseId == lease.leaseId }).coerceAtLeast(0)

    /** محاولة صرف: تُرجع الدفتر الجديد ونتيجة الصرف. نفس runId مرتين ⇒ لا خصم ثانٍ. */
    fun spend(lease: Lease?, installId: String, pending: List<Spend>, runId: String, nowUtcMs: Long, dayStartUtcMs: Long): Pair<List<Spend>, SpendResult> {
        if (pending.any { it.runId == runId }) return pending to SpendResult.Spent
        if (!usable(lease, installId, nowUtcMs)) return pending to SpendResult.Empty
        lease!!
        if (lease.unlimited) {
            // Pro: حد الاستخدام العادل اليومي يُعدّ محليًا ويتحقق منه الخادم عند التسوية
            val today = pending.count { it.leaseId == lease.leaseId && it.atUtcMs >= dayStartUtcMs }
            if (lease.dailyCap in 1..today) return pending to SpendResult.Empty
            return pending + Spend(runId, lease.leaseId, nowUtcMs) to SpendResult.Unlimited
        }
        if (remaining(lease, pending) <= 0) return pending to SpendResult.Empty
        return pending + Spend(runId, lease.leaseId, nowUtcMs) to SpendResult.Spent
    }

    /** بعد تسوية ناجحة: نحذف ما أكّده الخادم فقط (ما لم يُرسل يبقى للمرة القادمة). */
    fun afterReconcile(pending: List<Spend>, acceptedRunIds: Set<String>): List<Spend> = pending.filterNot { it.runId in acceptedRunIds }

    /** تسامح فرق الساعة بين الجهاز والخادم. */
    const val CLOCK_SKEW_MS = 5 * 60 * 1000L
}

/**
 * الاستحقاق الموقَّع من الخادم (Ed25519): المستوى، وانتهاؤه، والتثبيت، و«ساعة بلا إعلانات».
 * الجهاز يخزّنه كذاكرة مؤقتة فقط؛ الخادم هو مصدر الحقيقة.
 */
data class Entitlement(
    val installId: String,
    val tier: Tier,
    val expiresAtUtcMs: Long,
    val adFreeUntilUtcMs: Long = 0,
    val extraSlots: Int = 0,
    val balance: Int = 0,
)

/** قواعد الاستحقاق (منطق خالص). */
object EntitlementRules {
    /** المستوى الفعّال: NONE إن انتهى أو كان لتثبيت آخر. */
    fun effectiveTier(e: Entitlement?, installId: String, nowUtcMs: Long): Tier =
        if (e == null || e.installId != installId || nowUtcMs >= e.expiresAtUtcMs) Tier.NONE else e.tier

    /** أي اشتراك يزيل الإعلانات؛ وكذلك ساعة المكافأة. */
    fun adsRemoved(e: Entitlement?, installId: String, nowUtcMs: Long): Boolean = effectiveTier(e, installId, nowUtcMs) != Tier.NONE ||
        (e != null && e.installId == installId && nowUtcMs < e.adFreeUntilUtcMs)

    /** خانات الأتمتة: 5 مجانًا + المكافآت؛ Advanced وPro بلا حد. */
    fun automationSlots(e: Entitlement?, installId: String, nowUtcMs: Long, freeSlots: Int): Int? = when (effectiveTier(e, installId, nowUtcMs)) {
        Tier.ADVANCED, Tier.PRO -> null
        else -> freeSlots + (e?.takeIf { it.installId == installId }?.extraSlots ?: 0)
    }

    /** المنحة اليومية: 20 مجانًا، ومضاعفة في Basic وما فوق. */
    fun dailyGrant(tier: Tier, base: Int): Int = if (tier == Tier.NONE) base else base * 2
}

/** حالة الاستحقاق والرصيد للواجهة (التنفيذ يتحقق من التوقيع قبل أي قيمة). */
interface EntitlementRepository {
    val entitlement: kotlinx.coroutines.flow.Flow<Entitlement?>
    suspend fun installId(): String

    /** المتبقي من الإيجار الحالي (null إن لم يوجد إيجار صالح). */
    suspend fun leaseRemaining(): Int?
}
