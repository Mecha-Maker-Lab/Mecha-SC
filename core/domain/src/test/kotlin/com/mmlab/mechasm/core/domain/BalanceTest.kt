package com.mmlab.mechasm.core.domain

import com.google.common.truth.Truth.assertThat
import com.mmlab.mechasm.core.domain.ads.BalanceRules
import com.mmlab.mechasm.core.domain.ads.SpendResult
import org.junit.Test

class BalanceTest {
    @Test fun emptyAfterExactly25Commands() {
        var b = BalanceRules.REFILL
        repeat(25) { i ->
            val (n, r) = BalanceRules.spend(b)
            assertThat(r).isEqualTo(SpendResult.OK)
            assertThat(n).isEqualTo(24 - i)
            b = n
        }
        assertThat(BalanceRules.spend(b)).isEqualTo(0 to SpendResult.EMPTY)
    }

    @Test fun refillOnlyWhenEmpty() {
        assertThat(BalanceRules.refill(0)).isEqualTo(25)
        assertThat(BalanceRules.refill(10)).isEqualTo(10)
    }

    @Test fun everyRewardAddsUp() {
        assertThat(BalanceRules.reward(BalanceRules.reward(7))).isEqualTo(107)
        assertThat(BalanceRules.refund(0)).isEqualTo(1)
    }

    @Test fun corruptValuesAreClamped() {
        assertThat(BalanceRules.spend(-5)).isEqualTo(0 to SpendResult.EMPTY)
        assertThat(BalanceRules.refill(-5)).isEqualTo(25)
        assertThat(BalanceRules.reward(Int.MAX_VALUE)).isEqualTo(BalanceRules.MAX)
    }
}
