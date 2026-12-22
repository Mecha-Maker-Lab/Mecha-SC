package com.mmlab.supercontroller.feature.devices.pad

import androidx.compose.ui.geometry.Offset
import com.google.common.truth.Truth.assertThat
import com.mmlab.supercontroller.core.devices.pad.PadButton
import com.mmlab.supercontroller.core.devices.pad.PadPart
import org.junit.Test

class PadTouchTest {
    @Test fun arrowsAcceptDiagonalsAndIgnoreTheCenter() {
        assertThat(touchOf(PadPart.DPAD, listOf(Offset(0.9f, 0.5f))).pressed).containsExactly(PadButton.RIGHT)
        assertThat(touchOf(PadPart.DPAD, listOf(Offset(0.85f, 0.15f))).pressed).containsExactly(PadButton.RIGHT, PadButton.UP)
        assertThat(touchOf(PadPart.DPAD, listOf(Offset(0.52f, 0.5f))).pressed).isEmpty()
    }

    @Test fun oneFingerBetweenTwoFaceButtonsPressesBoth() {
        assertThat(touchOf(PadPart.FACE, listOf(Offset(0.5f, 0.8f))).pressed).containsExactly(PadButton.SOUTH)
        assertThat(touchOf(PadPart.FACE, listOf(Offset(0.65f, 0.65f))).pressed).containsExactly(PadButton.SOUTH, PadButton.EAST)
        assertThat(touchOf(PadPart.FACE, listOf(Offset(0.5f, 0.5f))).pressed).isEmpty()
    }

    @Test fun stickStaysInsideTheUnitCircle() {
        val t = touchOf(PadPart.STICK_L, listOf(Offset(1f, 1f)))
        assertThat(t.x).isWithin(0.01f).of(0.707f)
        assertThat(t.y).isWithin(0.01f).of(0.707f)
        assertThat(touchOf(PadPart.STICK_L, emptyList())).isEqualTo(PartTouch())
    }

    @Test fun tiltSteersOnlyWhenTheStickIsFree() {
        assertThat(merge(emptyMap(), 0.4f).lx).isEqualTo(0.4f)
        assertThat(merge(mapOf(PadPart.STICK_L to PartTouch(x = -1f)), 0.4f).lx).isEqualTo(-1f)
        // بالطول: الميل لليمين يجعل محور x سالبًا؛ وبالعرض تتبدل المحاور
        assertThat(steer(-5.5f, 0f, 0)).isEqualTo(1f)
        assertThat(steer(9f, 2.75f, 1)).isWithin(0.01f).of(0.5f)
        assertThat(steer(9f, 2.75f, 3)).isWithin(0.01f).of(-0.5f)
        assertThat(steer(0.1f, 9f, 0)).isEqualTo(0f)
    }
}
