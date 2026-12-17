package com.mmlab.oztok.core.domain

import com.google.common.truth.Truth.assertThat
import com.mmlab.oztok.core.domain.balance.DeductResult
import com.mmlab.oztok.core.domain.balance.Ledger
import com.mmlab.oztok.core.domain.balance.LedgerState
import com.mmlab.oztok.core.domain.balance.PendingOp
import com.mmlab.oztok.core.domain.balance.ServerBalance
import com.mmlab.oztok.core.domain.plan.ResetPeriod
import org.junit.Test

/** حدود دقيقة للرصيد: لحظة التجديد بالضبط، آخر وحدة، وغياب بيانات الخادم. */
class LedgerBoundaryTest {
    private val day = 86_400_000L
    private val start = 1_767_225_600_000L // 2026-01-01 UTC
    private val reset = start + 7 * day
    private val server = ServerBalance("free", remaining = 2, unlimited = false, periodStartMillis = start, nextResetMillis = reset, quota = 10)

    @Test fun `no server data means zero and no reset date`() {
        assertThat(Ledger.effectiveRemaining(LedgerState(), start)).isEqualTo(0)
        assertThat(Ledger.nextReset(LedgerState(), ResetPeriod.WEEKLY, start)).isNull()
        assertThat(Ledger.deduct(LedgerState(), "a", start).second).isEqualTo(DeductResult.Exhausted)
    }

    @Test fun `reset applies at the exact reset instant and not one ms before`() {
        val s = LedgerState(server)
        assertThat(Ledger.effectiveRemaining(s, reset - 1)).isEqualTo(2)
        assertThat(Ledger.effectiveRemaining(s, reset)).isEqualTo(10)
        assertThat(Ledger.nextReset(s, ResetPeriod.WEEKLY, reset - 1)).isEqualTo(reset)
        assertThat(Ledger.nextReset(s, ResetPeriod.WEEKLY, reset)).isEqualTo(reset + 7 * day)
    }

    @Test fun `op made exactly at reset counts against the new period`() {
        val s = LedgerState(server, listOf(PendingOp("old", reset - 1), PendingOp("new", reset)))
        assertThat(Ledger.effectiveRemaining(s, reset + 1)).isEqualTo(9)
    }

    @Test fun `last unit is allowed then exhausted`() {
        val one = LedgerState(server.copy(remaining = 1))
        val (after, r1) = Ledger.deduct(one, "a", start + 1)
        assertThat(r1).isEqualTo(DeductResult.Allowed(0))
        assertThat(after.pending.map { it.id }).containsExactly("a")
        val (same, r2) = Ledger.deduct(after, "b", start + 2)
        assertThat(r2).isEqualTo(DeductResult.Exhausted)
        assertThat(same).isEqualTo(after)
    }

    @Test fun `unlimited never queues ops`() {
        val s = LedgerState(server.copy(unlimited = true))
        val (after, r) = Ledger.deduct(s, "a", start)
        assertThat(r).isEqualTo(DeductResult.Allowed(null))
        assertThat(after.pending).isEmpty()
        assertThat(Ledger.effectiveRemaining(s, start)).isNull()
    }

    @Test fun `server snapshot clears acknowledged and recent ops only`() {
        val s = LedgerState(server, listOf(PendingOp("a", 1), PendingOp("b", 2), PendingOp("c", 3)))
        val next = Ledger.applyServer(s, server.copy(remaining = 1, recentOps = listOf("b")), acknowledged = listOf("a"))
        assertThat(next.pending.map { it.id }).containsExactly("c")
        assertThat(next.server?.remaining).isEqualTo(1)
    }
}
