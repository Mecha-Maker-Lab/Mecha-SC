package com.mmlab.oztok.core.domain.plan

import java.time.Instant
import java.time.ZoneOffset
import java.time.ZonedDateTime

/**
 * حساب موعد تجديد الرصيد. الفترة تبدأ من [periodStart] وتتجدد كل أسبوع أو كل شهر (بتوقيت UTC،
 * وهو نفس منطق الخادم في Cloud Functions).
 */
object QuotaReset {
    fun nextReset(periodStart: Instant, period: ResetPeriod, now: Instant): Instant {
        var start = periodStart.atZone(ZoneOffset.UTC)
        var next = advance(start, period)
        // نقفز فترات كاملة إن مرّت أكثر من فترة دون فتح التطبيق
        while (!next.toInstant().isAfter(now)) {
            start = next
            next = advance(start, period)
        }
        return next.toInstant()
    }

    /** بداية الفترة الحالية التي تحتوي [now]. */
    fun currentPeriodStart(periodStart: Instant, period: ResetPeriod, now: Instant): Instant {
        var start = periodStart.atZone(ZoneOffset.UTC)
        while (!advance(start, period).toInstant().isAfter(now)) start = advance(start, period)
        return start.toInstant()
    }

    fun isDue(nextReset: Instant, now: Instant): Boolean = !now.isBefore(nextReset)

    private fun advance(start: ZonedDateTime, period: ResetPeriod): ZonedDateTime = when (period) {
        ResetPeriod.WEEKLY -> start.plusWeeks(1)
        ResetPeriod.MONTHLY -> start.plusMonths(1)
    }
}
