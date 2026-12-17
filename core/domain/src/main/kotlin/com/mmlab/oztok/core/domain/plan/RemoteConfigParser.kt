package com.mmlab.oztok.core.domain.plan

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * تحليل مفاتيح Remote Config:
 * - `oztok_plans`: JSON بالشكل {"freePlanId":"free","plans":[{"id":..,"quota":..,"period":"WEEKLY","productId":..,"name":{"en":..,"ar":..}}]}
 * - `oztok_reward_scrolls`: عدد صحيح موجب.
 * أي قيمة غير صالحة ⇒ نرجع [fallback] بدل تعطيل التطبيق.
 */
object RemoteConfigParser {
    const val KEY_PLANS = "oztok_plans"
    const val KEY_REWARD_SCROLLS = "oztok_reward_scrolls"

    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private data class PlansJson(val freePlanId: String, val plans: List<Plan>)

    fun parse(plansJson: String, rewardScrolls: Long, fallback: PlanCatalog = PlanCatalog.DEFAULT): PlanCatalog {
        val parsed = runCatching { json.decodeFromString(PlansJson.serializer(), plansJson) }.getOrNull() ?: return fallback
        val valid = parsed.plans.isNotEmpty() &&
            parsed.plans.map { it.id }.toSet().size == parsed.plans.size &&
            parsed.plans.any { it.id == parsed.freePlanId && it.isFree } &&
            parsed.plans.all { (it.quota ?: 1) >= 0 }
        if (!valid) return fallback
        val reward = if (rewardScrolls in 1..Int.MAX_VALUE.toLong()) rewardScrolls.toInt() else fallback.rewardScrolls
        return PlanCatalog(plans = parsed.plans, freePlanId = parsed.freePlanId, rewardScrolls = reward)
    }
}
