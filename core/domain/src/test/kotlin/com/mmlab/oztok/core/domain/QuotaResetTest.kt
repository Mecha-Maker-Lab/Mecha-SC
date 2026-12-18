package com.mmlab.oztok.core.domain

import com.google.common.truth.Truth.assertThat
import com.mmlab.oztok.core.domain.plan.QuotaReset
import com.mmlab.oztok.core.domain.plan.ResetPeriod
import java.time.Instant
import org.junit.Test

class QuotaResetTest {
    private val start = Instant.parse("2026-01-31T10:00:00Z")

    @Test fun weeklyResetIsSevenDaysLater() = assertThat(
        QuotaReset.nextReset(start, ResetPeriod.WEEKLY, start),
    ).isEqualTo(Instant.parse("2026-02-07T10:00:00Z"))

    @Test fun monthlyResetHandlesShortMonths() = assertThat(
        QuotaReset.nextReset(start, ResetPeriod.MONTHLY, start),
    ).isEqualTo(Instant.parse("2026-02-28T10:00:00Z"))

    @Test fun skipsWholePeriodsWhenAppWasNotOpened() {
        val now = Instant.parse("2026-03-01T00:00:00Z")
        assertThat(QuotaReset.nextReset(start, ResetPeriod.WEEKLY, now)).isEqualTo(Instant.parse("2026-03-07T10:00:00Z"))
        assertThat(QuotaReset.currentPeriodStart(start, ResetPeriod.WEEKLY, now)).isEqualTo(Instant.parse("2026-02-28T10:00:00Z"))
    }

    @Test fun dueExactlyAtResetMoment() {
        val reset = Instant.parse("2026-02-07T10:00:00Z")
        assertThat(QuotaReset.isDue(reset, reset)).isTrue()
        assertThat(QuotaReset.isDue(reset, reset.minusMillis(1))).isFalse()
    }
}
