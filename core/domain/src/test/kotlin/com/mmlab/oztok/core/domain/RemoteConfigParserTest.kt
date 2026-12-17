package com.mmlab.oztok.core.domain

import com.google.common.truth.Truth.assertThat
import com.mmlab.oztok.core.domain.plan.PlanCatalog
import com.mmlab.oztok.core.domain.plan.RemoteConfigParser
import com.mmlab.oztok.core.domain.plan.ResetPeriod
import org.junit.Test

class RemoteConfigParserTest {
    private val valid = """
        {"freePlanId":"free","plans":[
          {"id":"free","quota":100,"period":"WEEKLY","name":{"en":"Free","ar":"مجانية"}},
          {"id":"plus","quota":3000,"period":"MONTHLY","productId":"oztok_plus"},
          {"id":"max","quota":null,"period":"MONTHLY","productId":"oztok_max","extra":"ignored"}
        ]}
    """.trimIndent()

    @Test fun parsesPlansAndReward() {
        val c = RemoteConfigParser.parse(valid, 25)
        assertThat(c.plans).hasSize(3)
        assertThat(c.freePlan.quota).isEqualTo(100)
        assertThat(c.freePlan.period).isEqualTo(ResetPeriod.WEEKLY)
        assertThat(c.freePlan.displayName("ar")).isEqualTo("مجانية")
        assertThat(c.plan("max").isUnlimited).isTrue()
        assertThat(c.planForProduct("oztok_plus")?.id).isEqualTo("plus")
        assertThat(c.paidPlans.map { it.id }).containsExactly("plus", "max")
        assertThat(c.rewardScrolls).isEqualTo(25)
    }

    @Test fun unknownPlanFallsBackToFree() = assertThat(RemoteConfigParser.parse(valid, 25).plan("gone").id).isEqualTo("free")

    @Test fun invalidJsonFallsBack() = assertThat(RemoteConfigParser.parse("{oops", 25)).isEqualTo(PlanCatalog.DEFAULT)

    @Test fun missingFreePlanFallsBack() {
        val json = """{"freePlanId":"free","plans":[{"id":"plus","quota":5,"productId":"p"}]}"""
        assertThat(RemoteConfigParser.parse(json, 25)).isEqualTo(PlanCatalog.DEFAULT)
    }

    @Test fun duplicateIdsFallBack() {
        val json = """{"freePlanId":"free","plans":[{"id":"free","quota":5},{"id":"free","quota":6}]}"""
        assertThat(RemoteConfigParser.parse(json, 25)).isEqualTo(PlanCatalog.DEFAULT)
    }

    @Test fun negativeQuotaFallsBack() {
        val json = """{"freePlanId":"free","plans":[{"id":"free","quota":-1}]}"""
        assertThat(RemoteConfigParser.parse(json, 25)).isEqualTo(PlanCatalog.DEFAULT)
    }

    @Test fun invalidRewardUsesFallbackReward() =
        assertThat(RemoteConfigParser.parse(valid, 0).rewardScrolls).isEqualTo(PlanCatalog.DEFAULT.rewardScrolls)
}
