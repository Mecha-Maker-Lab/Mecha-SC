package com.mmlab.supercontroller.core.domain

import com.google.common.truth.Truth.assertThat
import com.mmlab.supercontroller.core.domain.control.ControlAction
import com.mmlab.supercontroller.core.domain.control.GestureSpec
import com.mmlab.supercontroller.core.domain.control.SupportedApps
import org.junit.Test

class SupportedAppsTest {
    @Test fun tikTokAndLiteAreSupported() {
        listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.zhiliaoapp.musically.go", "com.tiktok.lite.go").forEach {
            assertThat(SupportedApps.isSupported(it)).isTrue()
        }
    }

    @Test fun otherAppsAreNotSupported() {
        assertThat(SupportedApps.isSupported("com.spotify.music")).isFalse()
        assertThat(SupportedApps.isSupported("com.zhiliaoapp")).isFalse()
        assertThat(SupportedApps.isSupported(null)).isFalse()
    }

    @Test fun swipesAreVerticalInTheMiddleAndFast() {
        val next = GestureSpec.strokeFor(ControlAction.NEXT_VIDEO, 1000, 2000)
        assertThat(next.fromX).isEqualTo(500f)
        assertThat(next.toX).isEqualTo(500f)
        assertThat(next.fromY).isGreaterThan(next.toY)
        val prev = GestureSpec.strokeFor(ControlAction.PREVIOUS_VIDEO, 1000, 2000)
        assertThat(prev.fromY).isLessThan(prev.toY)
        assertThat(next.durationMs).isAtMost(100L)
        val tap = GestureSpec.strokeFor(ControlAction.TOGGLE_PLAY, 1000, 2000)
        assertThat(tap.fromX to tap.fromY).isEqualTo(500f to 1000f)
    }
}
