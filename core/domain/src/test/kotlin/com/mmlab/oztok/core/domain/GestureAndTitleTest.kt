package com.mmlab.oztok.core.domain

import com.google.common.truth.Truth.assertThat
import com.mmlab.oztok.core.domain.balance.HeadUnitTitle
import com.mmlab.oztok.core.domain.control.ControlAction
import com.mmlab.oztok.core.domain.control.GestureSpec
import com.mmlab.oztok.core.domain.plan.Plan
import com.mmlab.oztok.core.domain.plan.PlanCatalog
import com.mmlab.oztok.core.domain.plan.ResetPeriod
import org.junit.Test

class GestureAndTitleTest {
    @Test fun `next swipes up through the middle of the screen`() {
        val s = GestureSpec.strokeFor(ControlAction.NEXT_VIDEO, 1000, 2000)
        assertThat(s).isEqualTo(GestureSpec.Stroke(500f, 1500f, 500f, 500f, 60L))
    }

    @Test fun `previous swipes down`() {
        val s = GestureSpec.strokeFor(ControlAction.PREVIOUS_VIDEO, 1000, 2000)
        assertThat(s).isEqualTo(GestureSpec.Stroke(500f, 500f, 500f, 1500f, 60L))
    }

    @Test fun `toggle taps the centre`() {
        val s = GestureSpec.strokeFor(ControlAction.TOGGLE_PLAY, 1080, 2340)
        assertThat(s).isEqualTo(GestureSpec.Stroke(540f, 1170f, 540f, 1170f, 1L))
    }

    @Test fun `swipe is fast and within latency budget`() {
        assertThat(GestureSpec.SWIPE_DURATION_MS).isLessThan(GestureSpec.LATENCY_TARGET_MS)
    }

    @Test fun `head unit title shows remaining or app name`() {
        assertThat(HeadUnitTitle.format(7, "OzTok — {remaining} left")).isEqualTo("OzTok — 7 left")
        assertThat(HeadUnitTitle.format(0, "OzTok — {remaining} left")).isEqualTo("OzTok — 0 left")
        assertThat(HeadUnitTitle.format(null, "OzTok — {remaining} left")).isEqualTo("OzTok")
    }

    @Test fun `plan names fall back to english then id`() {
        val p = Plan("pro", null, ResetPeriod.MONTHLY, "oztok_pro", mapOf("en" to "Unlimited", "ar" to "بلا حد"))
        assertThat(p.displayName("ar")).isEqualTo("بلا حد")
        assertThat(p.displayName("fr")).isEqualTo("Unlimited")
        assertThat(Plan("x").displayName("ar")).isEqualTo("x")
        assertThat(p.isUnlimited).isTrue()
        assertThat(p.isFree).isFalse()
        assertThat(Plan("free", 5, productId = null).isFree).isTrue()
        assertThat(Plan("free", 5).isUnlimited).isFalse()
    }

    @Test fun `catalog finds plans and falls back to free`() {
        val pro = Plan("pro", null, productId = "oztok_pro")
        val c = PlanCatalog(PlanCatalog.DEFAULT.plans + pro, "free", 10)
        assertThat(c.plan("pro")).isEqualTo(pro)
        assertThat(c.plan("missing").id).isEqualTo("free")
        assertThat(c.plan(null).id).isEqualTo("free")
        assertThat(c.paidPlans).containsExactly(pro)
        assertThat(c.planForProduct("oztok_pro")).isEqualTo(pro)
        assertThat(c.planForProduct("nope")).isNull()
    }
}
