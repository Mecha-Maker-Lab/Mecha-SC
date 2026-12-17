package com.mmlab.oztok.core.domain.balance

import com.mmlab.oztok.core.domain.plan.QuotaReset
import com.mmlab.oztok.core.domain.plan.ResetPeriod
import java.time.Instant

/**
 * منطق الرصيد المحلي (بلا Android): الخصم دون إنترنت، والتجديد المحلي عند حلول موعده،
 * والتوفيق مع الخادم. الخادم هو المرجع النهائي ولا يسمح أبدًا بأن ينزل الرصيد تحت الصفر.
 */
object Ledger {

    /** الرصيد الذي يراه المستخدم الآن: رصيد الخادم (أو الحصة كاملة إن حلّ التجديد) ناقص المنتظر. null = بلا حد. */
    fun effectiveRemaining(state: LedgerState, now: Long): Int? {
        val server = state.server ?: return 0
        if (server.unlimited) return null
        if (QuotaReset.isDue(Instant.ofEpochMilli(server.nextResetMillis), Instant.ofEpochMilli(now))) {
            // تجديد محلي دون انتظار الخادم: فقط الخصومات التي حدثت بعد موعد التجديد تُحتسب على الفترة الجديدة
            val afterReset = state.pending.count { it.atMillis >= server.nextResetMillis }
            return (server.quota - afterReset).coerceAtLeast(0)
        }
        return (server.remaining - state.pending.size).coerceAtLeast(0)
    }

    /** موعد التجديد القادم كما يراه المستخدم (مع القفز فوق الفترات المنقضية). */
    fun nextReset(state: LedgerState, period: ResetPeriod, now: Long): Long? {
        val server = state.server ?: return null
        if (QuotaReset.isDue(Instant.ofEpochMilli(server.nextResetMillis), Instant.ofEpochMilli(now))) {
            return QuotaReset.nextReset(Instant.ofEpochMilli(server.periodStartMillis), period, Instant.ofEpochMilli(now)).toEpochMilli()
        }
        return server.nextResetMillis
    }

    /** خصم ضغطة واحدة. يُرجع الحالة الجديدة والنتيجة. */
    fun deduct(state: LedgerState, opId: String, now: Long): Pair<LedgerState, DeductResult> {
        val remaining = effectiveRemaining(state, now)
        if (remaining == null) return state to DeductResult.Allowed(null)
        if (remaining <= 0) return state to DeductResult.Exhausted
        val next = state.copy(pending = state.pending + PendingOp(opId, now))
        return next to DeductResult.Allowed(remaining - 1)
    }

    /** نسخة جديدة من الخادم (رد المزامنة أو مستمع Firestore): نحذف من الطابور ما طبّقه الخادم. */
    fun applyServer(state: LedgerState, server: ServerBalance, acknowledged: Collection<String> = emptyList()): LedgerState {
        val done = acknowledged.toSet() + server.recentOps
        return LedgerState(server = server, pending = state.pending.filterNot { it.id in done })
    }
}
