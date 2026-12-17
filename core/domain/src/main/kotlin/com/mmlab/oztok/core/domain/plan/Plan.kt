package com.mmlab.oztok.core.domain.plan

import kotlinx.serialization.Serializable

/** فترة تجديد الرصيد. */
@Serializable
enum class ResetPeriod { WEEKLY, MONTHLY }

/**
 * خطة اشتراك كما تأتي من Firebase Remote Config.
 * [quota] = null تعني خطة بلا حد. [productId] = null تعني الخطة المجانية.
 */
@Serializable
data class Plan(
    val id: String,
    val quota: Int? = null,
    val period: ResetPeriod = ResetPeriod.MONTHLY,
    val productId: String? = null,
    val name: Map<String, String> = emptyMap(),
) {
    val isUnlimited: Boolean get() = quota == null
    val isFree: Boolean get() = productId == null

    /** الاسم باللغة المطلوبة، ثم الإنجليزية، ثم المعرّف. */
    fun displayName(language: String): String = name[language] ?: name["en"] ?: id
}

/** كل ما يأتي من Remote Config ويخص الخطط والمكافآت. */
@Serializable
data class PlanCatalog(
    val plans: List<Plan>,
    val freePlanId: String,
    val rewardScrolls: Int,
) {
    val freePlan: Plan get() = plans.first { it.id == freePlanId }
    val paidPlans: List<Plan> get() = plans.filter { !it.isFree }

    fun plan(id: String?): Plan = plans.firstOrNull { it.id == id } ?: freePlan
    fun planForProduct(productId: String): Plan? = plans.firstOrNull { it.productId == productId }

    companion object {
        /** قيم احتياطية تُستخدم فقط قبل أول جلب ناجح من Remote Config. */
        val DEFAULT = PlanCatalog(
            plans = listOf(Plan(id = "free", quota = 50, period = ResetPeriod.WEEKLY, name = mapOf("en" to "Free", "ar" to "مجانية"))),
            freePlanId = "free",
            rewardScrolls = 10,
        )
    }
}
