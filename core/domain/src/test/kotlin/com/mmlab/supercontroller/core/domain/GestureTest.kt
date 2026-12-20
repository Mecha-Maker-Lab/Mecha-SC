package com.mmlab.supercontroller.core.domain

import com.google.common.truth.Truth.assertThat
import com.mmlab.supercontroller.core.domain.control.ControlAction
import com.mmlab.supercontroller.core.domain.control.GestureSpec
import org.junit.Test

class GestureTest {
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
}
