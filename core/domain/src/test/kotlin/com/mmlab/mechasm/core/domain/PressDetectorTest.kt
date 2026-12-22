package com.mmlab.mechasm.core.domain

import com.google.common.truth.Truth.assertThat
import com.mmlab.mechasm.core.domain.control.ControlMethod
import com.mmlab.mechasm.core.domain.control.DefaultBindings
import com.mmlab.mechasm.core.domain.control.KeyCodes
import com.mmlab.mechasm.core.domain.control.PressDetector
import com.mmlab.mechasm.core.domain.control.PressType
import org.junit.Test

class PressDetectorTest {
    @Test fun singleIsImmediateWithoutMultiBindings() {
        val d = PressDetector(waitsForMulti = false)
        assertThat(d.onDown(0)).isNull()
        assertThat(d.onUp(50)).isEqualTo(PressType.SINGLE)
    }

    @Test fun singleWaitsForGapWhenMultiBound() {
        val d = PressDetector(waitsForMulti = true)
        d.onDown(0)
        assertThat(d.onUp(50)).isNull()
        assertThat(d.tick(200)).isNull()
        assertThat(d.tick(400)).isEqualTo(PressType.SINGLE)
        assertThat(d.tick(800)).isNull()
    }

    @Test fun doubleAndTriple() {
        val d = PressDetector(waitsForMulti = true)
        d.onDown(0)
        d.onUp(40)
        d.onDown(150)
        d.onUp(190)
        assertThat(d.tick(600)).isEqualTo(PressType.DOUBLE)
        d.onDown(1000)
        d.onUp(1040)
        d.onDown(1100)
        d.onUp(1140)
        d.onDown(1200)
        assertThat(d.onUp(1240)).isEqualTo(PressType.TRIPLE)
    }

    @Test fun longPressFiresWhileHeldAndOnlyOnce() {
        val d = PressDetector(waitsForMulti = true)
        d.onDown(0)
        assertThat(d.tick(300)).isNull()
        assertThat(d.tick(520)).isEqualTo(PressType.LONG)
        assertThat(d.tick(900)).isNull()
        assertThat(d.onUp(1000)).isNull()
    }

    @Test fun longPressDetectedOnUpWithoutTicks() {
        val d = PressDetector(waitsForMulti = false)
        d.onDown(0)
        assertThat(d.onUp(700)).isEqualTo(PressType.LONG)
    }

    @Test fun repeatedDownWhileHeldIsIgnored() {
        val d = PressDetector(waitsForMulti = false)
        d.onDown(0)
        assertThat(d.onDown(30)).isNull()
        assertThat(d.onUp(60)).isEqualTo(PressType.SINGLE)
        assertThat(d.onUp(70)).isNull()
    }

    @Test fun pendingChainFlushedByNewPressAfterGap() {
        val d = PressDetector(waitsForMulti = true)
        d.onDown(0)
        d.onUp(40)
        assertThat(d.onDown(1000)).isEqualTo(PressType.SINGLE)
    }

    @Test fun multiBindingDetection() {
        val bt = ControlMethod.BLUETOOTH
        assertThat(DefaultBindings.hasMultiPress(DefaultBindings.all, bt, KeyCodes.MEDIA_PLAY_PAUSE.toString())).isTrue()
        assertThat(DefaultBindings.hasMultiPress(DefaultBindings.all, bt, KeyCodes.MEDIA_PREVIOUS.toString())).isFalse()
    }
}
