package com.mmlab.oztok.core.domain

import com.google.common.truth.Truth.assertThat
import com.mmlab.oztok.core.domain.balance.DeductResult
import com.mmlab.oztok.core.domain.balance.Ledger
import com.mmlab.oztok.core.domain.balance.LedgerState
import com.mmlab.oztok.core.domain.balance.PendingOp
import com.mmlab.oztok.core.domain.balance.ServerBalance
import com.mmlab.oztok.core.domain.plan.ResetPeriod
import org.junit.Test

class LedgerTest {
    private val day = 86_400_000L
    private val now = 1_000 * day
    private fun server(remaining: Int, unlimited: Boolean = false, recent: List<String> = emptyList()) =
        ServerBalance("free", remaining, unlimited, now - day, now + 6 * day, quota = 10, recentOps = recent)

    @Test fun deductsOneUnitPerPress() {
        var state = LedgerState(server(3))
        repeat(3) { i ->
            val (next, r) = Ledger.deduct(state, "op$i", now)
            assertThat(r).isEqualTo(DeductResult.Allowed(2 - i))
            state = next
        }
        assertThat(Ledger.deduct(state, "op4", now).second).isEqualTo(DeductResult.Exhausted)
    }

    @Test fun exhaustedDoesNotQueue() {
        val state = LedgerState(server(0))
        val (next, r) = Ledger.deduct(state, "x", now)
        assertThat(r).isEqualTo(DeductResult.Exhausted)
        assertThat(next.pending).isEmpty()
    }

    @Test fun unlimitedNeverDeducts() {
        val state = LedgerState(server(0, unlimited = true))
        val (next, r) = Ledger.deduct(state, "x", now)
        assertThat(r).isEqualTo(DeductResult.Allowed(null))
        assertThat(next.pending).isEmpty()
        assertThat(Ledger.effectiveRemaining(state, now)).isNull()
    }

    @Test fun noServerCopyMeansNoBalance() {
        assertThat(Ledger.deduct(LedgerState(), "x", now).second).isEqualTo(DeductResult.Exhausted)
    }

    @Test fun offlineQueueKeepsDeductingLocally() {
        var state = LedgerState(server(5))
        repeat(2) { state = Ledger.deduct(state, "o$it", now).first }
        assertThat(state.pending.map { it.id }).containsExactly("o0", "o1").inOrder()
        assertThat(Ledger.effectiveRemaining(state, now)).isEqualTo(3)
    }

    @Test fun syncResponseRemovesAcknowledgedOps() {
        var state = LedgerState(server(5))
        repeat(3) { state = Ledger.deduct(state, "o$it", now).first }
        // الخادم طبّق أول عمليتين فقط، والثالثة ضُغطت أثناء الطلب
        val synced = Ledger.applyServer(state, server(3), acknowledged = listOf("o0", "o1"))
        assertThat(synced.pending.map { it.id }).containsExactly("o2")
        assertThat(Ledger.effectiveRemaining(synced, now)).isEqualTo(2)
    }

    @Test fun snapshotWithRecentOpsAvoidsDoubleCounting() {
        var state = LedgerState(server(5))
        repeat(2) { state = Ledger.deduct(state, "o$it", now).first }
        val updated = Ledger.applyServer(state, server(3, recent = listOf("o0", "o1")))
        assertThat(updated.pending).isEmpty()
        assertThat(Ledger.effectiveRemaining(updated, now)).isEqualTo(3)
    }

    @Test fun serverCorrectionNeverGoesBelowZero() {
        val state = LedgerState(server(5), pending = List(4) { PendingOp("p$it", now) })
        val corrected = Ledger.applyServer(state, server(1))
        assertThat(Ledger.effectiveRemaining(corrected, now)).isEqualTo(0)
    }

    @Test fun localResetRefillsQuotaWhenPeriodEndsOffline() {
        val s = server(0)
        val afterReset = s.nextResetMillis + 1
        val state = LedgerState(s, pending = listOf(PendingOp("before", now), PendingOp("after", afterReset)))
        assertThat(Ledger.effectiveRemaining(state, afterReset)).isEqualTo(9)
        assertThat(Ledger.nextReset(state, ResetPeriod.WEEKLY, afterReset)).isEqualTo(s.nextResetMillis + 7 * day)
    }
}
