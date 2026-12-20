package com.mmlab.supercontroller.core.domain

import com.google.common.truth.Truth.assertThat
import com.mmlab.supercontroller.core.domain.ads.AdBreakSchedule
import com.mmlab.supercontroller.core.domain.ads.AdBreakState
import com.mmlab.supercontroller.core.domain.ads.ScrollResult
import org.junit.Test

class AdBreakScheduleTest {
    /** يمرّر حتى يحين الإعلان ويُرجع عدد التمريرات التي مرّت. */
    private fun scrollUntilBreak(start: AdBreakState): Pair<AdBreakState, Int> {
        var s = start
        var passed = 0
        while (true) {
            val (next, r) = AdBreakSchedule.onScroll(s)
            s = next
            if (r == ScrollResult.BreakDue) return s to passed
            passed++
        }
    }

    @Test fun `intervals alternate 50 then 30`() {
        var s = AdBreakState()
        val seen = mutableListOf<Int>()
        repeat(5) {
            val (due, passed) = scrollUntilBreak(s)
            seen += passed
            s = AdBreakSchedule.complete(due)
        }
        assertThat(seen).containsExactly(50, 30, 50, 30, 50).inOrder()
    }

    @Test fun `allowed reports scrolls left`() {
        val (s1, r1) = AdBreakSchedule.onScroll(AdBreakState())
        assertThat(r1).isEqualTo(ScrollResult.Allowed(49))
        assertThat(s1.scrollsSinceBreak).isEqualTo(1)
        val (_, last) = AdBreakSchedule.onScroll(AdBreakState(scrollsSinceBreak = 49))
        assertThat(last).isEqualTo(ScrollResult.Allowed(0))
    }

    @Test fun `due state does not count more scrolls`() {
        val due = AdBreakState(scrollsSinceBreak = 50)
        val (next, r) = AdBreakSchedule.onScroll(due)
        assertThat(r).isEqualTo(ScrollResult.BreakDue)
        assertThat(next).isEqualTo(due)
        assertThat(AdBreakSchedule.isDue(due)).isTrue()
        assertThat(AdBreakSchedule.untilBreak(due)).isEqualTo(0)
    }

    @Test fun `complete resets count and moves to next interval`() {
        val done = AdBreakSchedule.complete(AdBreakState(scrollsSinceBreak = 50, intervalIndex = 0))
        assertThat(done).isEqualTo(AdBreakState(0, 1))
        assertThat(AdBreakSchedule.untilBreak(done)).isEqualTo(30)
        assertThat(AdBreakSchedule.complete(AdBreakState(30, 1))).isEqualTo(AdBreakState(0, 0))
    }

    @Test fun `complete before due changes nothing`() {
        val s = AdBreakState(scrollsSinceBreak = 10)
        assertThat(AdBreakSchedule.complete(s)).isEqualTo(s)
    }

    @Test fun `corrupt saved values stay safe`() {
        assertThat(AdBreakSchedule.threshold(AdBreakState(0, -1))).isEqualTo(30)
        assertThat(AdBreakSchedule.threshold(AdBreakState(0, 7))).isEqualTo(30)
        assertThat(AdBreakSchedule.untilBreak(AdBreakState(scrollsSinceBreak = 999))).isEqualTo(0)
    }

    @Test fun `ads start from the second session`() {
        assertThat(AdBreakSchedule.adsAllowed(0)).isFalse()
        assertThat(AdBreakSchedule.adsAllowed(1)).isFalse()
        assertThat(AdBreakSchedule.adsAllowed(2)).isTrue()
    }
}
