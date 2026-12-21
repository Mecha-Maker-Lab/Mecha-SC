package com.mmlab.supercontroller.core.domain

import com.google.common.truth.Truth.assertThat
import com.mmlab.supercontroller.core.domain.ads.AdBreakSchedule
import com.mmlab.supercontroller.core.domain.ads.AdBreakState
import com.mmlab.supercontroller.core.domain.ads.CommandResult
import com.mmlab.supercontroller.core.domain.monetization.AdsRules
import org.junit.Test

class AdBreakTest {
    @Test fun breakAfterExactly25Commands() {
        var s = AdBreakState()
        repeat(25) { i ->
            val (n, r) = AdBreakSchedule.onCommand(s)
            assertThat(r).isEqualTo(CommandResult.Allowed(24 - i))
            s = n
        }
        assertThat(AdBreakSchedule.onCommand(s).second).isEqualTo(CommandResult.BreakDue)
    }

    @Test fun dueStateDoesNotCountFurther() {
        val due = AdBreakState(25)
        assertThat(AdBreakSchedule.onCommand(due).first).isEqualTo(due)
    }

    @Test fun completeResetsOnlyWhenDue() {
        assertThat(AdBreakSchedule.complete(AdBreakState(25))).isEqualTo(AdBreakState())
        assertThat(AdBreakSchedule.complete(AdBreakState(10))).isEqualTo(AdBreakState(10))
    }

    @Test fun corruptValuesAreClamped() {
        assertThat(AdBreakSchedule.untilBreak(AdBreakState(999))).isEqualTo(0)
        assertThat(AdBreakSchedule.untilBreak(AdBreakState(-5))).isEqualTo(25)
        assertThat(AdBreakSchedule.onCommand(AdBreakState(-5)).first).isEqualTo(AdBreakState(1))
    }

    @Test fun noAdsInFirstSessionOwnerTvOrPaid() {
        assertThat(AdsRules.active(sessionCount = 1, isTv = false, ownerUnlocked = false, adsRemoved = false)).isFalse()
        assertThat(AdsRules.active(2, isTv = false, ownerUnlocked = false, adsRemoved = false)).isTrue()
        assertThat(AdsRules.active(2, isTv = true, ownerUnlocked = false, adsRemoved = false)).isFalse()
        assertThat(AdsRules.active(2, isTv = false, ownerUnlocked = true, adsRemoved = false)).isFalse()
        assertThat(AdsRules.active(2, isTv = false, ownerUnlocked = false, adsRemoved = true)).isFalse()
    }
}
