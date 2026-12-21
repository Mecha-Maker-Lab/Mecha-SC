package com.mmlab.supercontroller.core.domain

import com.google.common.truth.Truth.assertThat
import com.mmlab.supercontroller.core.domain.control.MotionDetector
import com.mmlab.supercontroller.core.domain.control.MotionKeys
import org.junit.Test

/** حركات الهاتف: إمالة، قلب، هز، بلا تكرار والهاتف ثابت في وضع مائل. */
class MotionDetectorTest {
    private val d = MotionDetector()
    private var t = 0L

    private data class S(val x: Float, val y: Float, val z: Float)

    // يمرّر قراءات متتالية كل 20 ملّي ثانية ويجمع الحركات
    private fun feed(samples: List<S>): List<String> = samples.mapNotNull {
        t += 20
        d.onSample(t, it.x, it.y, it.z)
    }

    private fun hold(n: Int, s: S) = List(n) { s }
    private fun rest(n: Int = 40) = hold(n, S(0f, 0f, 9.8f))
    private val right = S(-7f, 0f, 6f)
    private val left = S(7f, 0f, 6f)
    private val faceDown = S(0f, 0f, -9.8f)

    @Test fun tiltRightIsNextAndFiresOnceWhileHeld() {
        assertThat(feed(rest() + hold(30, right))).containsExactly(MotionKeys.TILT_FORWARD)
    }

    @Test fun tiltLeftIsPreviousAfterReturningToNeutral() {
        val keys = feed(rest() + hold(10, right) + rest() + hold(10, left))
        assertThat(keys).containsExactly(MotionKeys.TILT_FORWARD, MotionKeys.TILT_BACK).inOrder()
    }

    @Test fun smallTiltsAreIgnored() {
        assertThat(feed(rest() + hold(30, S(-4f, 0f, 8.9f)))).isEmpty()
    }

    @Test fun flippingFaceDownFiresOnceUntilLifted() {
        val keys = feed(rest() + hold(30, faceDown) + rest() + hold(5, faceDown))
        assertThat(keys).containsExactly(MotionKeys.FLIP, MotionKeys.FLIP)
    }

    @Test fun threeStrongPeaksAreAShakeWithoutTilts() {
        val strong = listOf(S(25f, 0f, 9.8f))
        val keys = feed(rest() + strong + rest(5) + strong + rest(5) + strong + rest(5))
        assertThat(keys).containsExactly(MotionKeys.SHAKE)
    }

    @Test fun oneBumpIsNotAShake() {
        assertThat(feed(rest() + listOf(S(0f, 25f, 9.8f)) + rest())).isEmpty()
    }
}
