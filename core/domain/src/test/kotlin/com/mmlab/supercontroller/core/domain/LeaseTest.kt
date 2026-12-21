package com.mmlab.supercontroller.core.domain

import com.google.common.truth.Truth.assertThat
import com.mmlab.supercontroller.core.domain.monetization.Entitlement
import com.mmlab.supercontroller.core.domain.monetization.EntitlementRules
import com.mmlab.supercontroller.core.domain.monetization.Lease
import com.mmlab.supercontroller.core.domain.monetization.LeaseLedger
import com.mmlab.supercontroller.core.domain.monetization.Spend
import com.mmlab.supercontroller.core.domain.monetization.SpendResult
import com.mmlab.supercontroller.core.domain.monetization.Tier
import org.junit.Test

/** §3.20: الإيجار يُصرف دون اتصال ويُسوّى بلا صرف مزدوج. */
class LeaseTest {
    private val lease = Lease("L1", "install", allowance = 3, issuedAtUtcMs = 1000, expiresAtUtcMs = 100_000)

    @Test fun spendsOfflineUntilAllowanceEnds() {
        var p = emptyList<Spend>()
        repeat(3) { i ->
            val (n, r) = LeaseLedger.spend(lease, "install", p, "run$i", 2000, 0)
            assertThat(r).isEqualTo(SpendResult.Spent)
            p = n
        }
        assertThat(LeaseLedger.spend(lease, "install", p, "run9", 2000, 0).second).isEqualTo(SpendResult.Empty)
        assertThat(LeaseLedger.remaining(lease, p)).isEqualTo(0)
    }

    @Test fun sameRunIdIsNeverSpentTwice() {
        val (p1, _) = LeaseLedger.spend(lease, "install", emptyList(), "run1", 2000, 0)
        val (p2, r) = LeaseLedger.spend(lease, "install", p1, "run1", 2001, 0)
        assertThat(r).isEqualTo(SpendResult.Spent)
        assertThat(p2).isEqualTo(p1)
    }

    @Test fun reconcileKeepsOnlyUnconfirmed() {
        val p = listOf(Spend("a", "L1", 1), Spend("b", "L1", 2))
        assertThat(LeaseLedger.afterReconcile(p, setOf("a"))).containsExactly(Spend("b", "L1", 2))
        // تسوية مكررة بنفس المفاتيح لا تغيّر شيئًا (idempotent)
        assertThat(LeaseLedger.afterReconcile(LeaseLedger.afterReconcile(p, setOf("a")), setOf("a"))).hasSize(1)
    }

    @Test fun expiredForeignOrMissingLeaseCannotSpend() {
        assertThat(LeaseLedger.spend(lease, "install", emptyList(), "r", 100_000, 0).second).isEqualTo(SpendResult.Empty)
        assertThat(LeaseLedger.spend(lease, "other", emptyList(), "r", 2000, 0).second).isEqualTo(SpendResult.Empty)
        assertThat(LeaseLedger.spend(null, "install", emptyList(), "r", 2000, 0).second).isEqualTo(SpendResult.Empty)
        // ساعة الجهاز قبل الإصدار بكثير (تلاعب) ⇒ مرفوض
        assertThat(LeaseLedger.usable(lease, "install", 1000 - LeaseLedger.CLOCK_SKEW_MS - 1)).isFalse()
        assertThat(LeaseLedger.usable(lease, "install", 1000 - LeaseLedger.CLOCK_SKEW_MS)).isTrue()
    }

    @Test fun proIsUnlimitedWithDailyFairUseCap() {
        val pro = lease.copy(unlimited = true, dailyCap = 2)
        var p = emptyList<Spend>()
        repeat(2) { i ->
            val (n, r) = LeaseLedger.spend(pro, "install", p, "r$i", 5000, dayStartUtcMs = 4000)
            assertThat(r).isEqualTo(SpendResult.Unlimited)
            p = n
        }
        assertThat(LeaseLedger.spend(pro, "install", p, "r3", 5000, 4000).second).isEqualTo(SpendResult.Empty)
        // يوم جديد: الصرف السابق خارج اليوم
        assertThat(LeaseLedger.spend(pro, "install", p, "r4", 9000, 8000).second).isEqualTo(SpendResult.Unlimited)
    }

    @Test fun entitlementRules() {
        val e = Entitlement("install", Tier.BASIC, expiresAtUtcMs = 10_000, adFreeUntilUtcMs = 0, extraSlots = 2)
        assertThat(EntitlementRules.effectiveTier(e, "install", 5000)).isEqualTo(Tier.BASIC)
        assertThat(EntitlementRules.effectiveTier(e, "install", 10_000)).isEqualTo(Tier.NONE)
        assertThat(EntitlementRules.effectiveTier(e, "copy", 5000)).isEqualTo(Tier.NONE)
        assertThat(EntitlementRules.effectiveTier(null, "install", 5000)).isEqualTo(Tier.NONE)
        assertThat(EntitlementRules.adsRemoved(e, "install", 5000)).isTrue()
        assertThat(EntitlementRules.adsRemoved(e, "install", 20_000)).isFalse()
        val hour = Entitlement("install", Tier.NONE, 0, adFreeUntilUtcMs = 30_000)
        assertThat(EntitlementRules.adsRemoved(hour, "install", 20_000)).isTrue()
        assertThat(EntitlementRules.adsRemoved(hour, "other", 20_000)).isFalse()
        assertThat(EntitlementRules.automationSlots(e, "install", 5000, 5)).isEqualTo(7)
        assertThat(EntitlementRules.automationSlots(e.copy(tier = Tier.ADVANCED), "install", 5000, 5)).isNull()
        assertThat(EntitlementRules.automationSlots(e.copy(tier = Tier.PRO), "install", 5000, 5)).isNull()
        assertThat(EntitlementRules.automationSlots(null, "install", 5000, 5)).isEqualTo(5)
        assertThat(EntitlementRules.dailyGrant(Tier.NONE, 20)).isEqualTo(20)
        assertThat(EntitlementRules.dailyGrant(Tier.BASIC, 20)).isEqualTo(40)
    }
}
