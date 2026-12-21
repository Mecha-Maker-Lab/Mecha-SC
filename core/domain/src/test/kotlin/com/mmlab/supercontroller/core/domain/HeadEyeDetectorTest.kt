package com.mmlab.supercontroller.core.domain

import com.google.common.truth.Truth.assertThat
import com.mmlab.supercontroller.core.domain.control.FaceSample
import com.mmlab.supercontroller.core.domain.control.HeadEyeDetector
import com.mmlab.supercontroller.core.domain.control.MotionKeys
import org.junit.Test

class HeadEyeDetectorTest {
    private var t = 0L

    // يمرر قراءات متتالية كل 33 ملّي ثانية (30 إطارًا في الثانية) ويجمع ما أُطلق
    private fun HeadEyeDetector.feed(n: Int, yaw: Float = 0f, pitch: Float = 0f, blink: Float = 0f): List<String> = (1..n).mapNotNull {
        t += 33
        onSample(FaceSample(t, yaw, pitch, blink, blink))
    }

    @Test
    fun `steady face fires nothing`() {
        assertThat(HeadEyeDetector().feed(60, yaw = 3f, pitch = -2f)).isEmpty()
    }

    @Test
    fun `held turn fires once until back to neutral`() {
        val d = HeadEyeDetector()
        d.feed(5)
        assertThat(d.feed(20, yaw = 28f)).containsExactly(MotionKeys.TURN_RIGHT)
        d.feed(5)
        assertThat(d.feed(10, yaw = -28f)).containsExactly(MotionKeys.TURN_LEFT)
    }

    @Test
    fun `nods map to pitch direction`() {
        val d = HeadEyeDetector()
        d.feed(5)
        assertThat(d.feed(10, pitch = -20f)).containsExactly(MotionKeys.NOD_DOWN)
        d.feed(25)
        assertThat(d.feed(10, pitch = 20f)).containsExactly(MotionKeys.NOD_UP)
    }

    @Test
    fun `quick glance shorter than hold is ignored`() {
        val d = HeadEyeDetector()
        d.feed(5)
        assertThat(d.feed(3, yaw = 30f)).isEmpty()
    }

    @Test
    fun `normal blink is ignored but long blink fires once`() {
        val d = HeadEyeDetector()
        d.feed(5)
        assertThat(d.feed(6, blink = 0.9f)).isEmpty()
        d.feed(5)
        assertThat(d.feed(40, blink = 0.9f)).containsExactly(MotionKeys.LONG_BLINK)
    }

    @Test
    fun `neutral follows a face that is not centered`() {
        val d = HeadEyeDetector()
        // المستخدم ينظر إلى الهاتف من زاوية ثابتة: لا أوامر
        assertThat(d.feed(60, yaw = 15f, pitch = -10f)).isEmpty()
        assertThat(d.feed(10, yaw = 40f, pitch = -10f)).containsExactly(MotionKeys.TURN_RIGHT)
    }

    @Test
    fun `face lost cancels a pending move`() {
        val d = HeadEyeDetector()
        d.feed(5)
        d.feed(2, yaw = 30f)
        d.onFaceLost()
        assertThat(d.feed(2, yaw = 30f)).isEmpty()
    }
}
