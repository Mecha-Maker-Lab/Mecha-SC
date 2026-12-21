package com.mmlab.supercontroller.core.domain

import com.google.common.truth.Truth.assertThat
import com.mmlab.supercontroller.core.domain.control.ControlMethod
import com.mmlab.supercontroller.core.domain.control.DefaultBindings
import com.mmlab.supercontroller.core.domain.control.KeyCodes
import com.mmlab.supercontroller.core.domain.control.PressDetector
import com.mmlab.supercontroller.core.domain.control.PressType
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
        assertThat(DefaultBindings.hasMultiPress(DefaultBindings.all, ControlMethod.BLUETOOTH_MEDIA, KeyCodes.MEDIA_PLAY_PAUSE.toString())).isTrue()
        assertThat(DefaultBindings.hasMultiPress(DefaultBindings.all, ControlMethod.BLUETOOTH_MEDIA, KeyCodes.MEDIA_NEXT.toString())).isFalse()
    }
}

class BindingsTest {
    @org.junit.Test fun mergeAndEncodeRoundTrip() {
        val k = com.mmlab.supercontroller.core.domain.control.BindingKey(ControlMethod.VOLUME_BUTTONS, "25", PressType.SINGLE)
        val merged = com.mmlab.supercontroller.core.domain.control.Bindings.merge(DefaultBindings.all, mapOf(k to null))
        assertThat(merged).doesNotContainKey(k)
        val custom = com.mmlab.supercontroller.core.domain.control.Assignment.OpenApp("com.google.android.youtube")
        assertThat(com.mmlab.supercontroller.core.domain.control.Bindings.merge(DefaultBindings.all, mapOf(k to custom))[k]).isEqualTo(custom)
        val all = listOf(
            null,
            com.mmlab.supercontroller.core.domain.control.Assignment.Control(com.mmlab.supercontroller.core.domain.control.Command.LIKE),
            custom,
            com.mmlab.supercontroller.core.domain.control.Assignment.StartMika,
            com.mmlab.supercontroller.core.domain.control.Assignment.System(com.mmlab.supercontroller.core.domain.control.GlobalAction.HOME),
            com.mmlab.supercontroller.core.domain.control.Assignment.RunAutomation("a1"),
            com.mmlab.supercontroller.core.domain.control.Assignment.QuickMessage("com.whatsapp", "وصلت، نتكلم بعدين"),
        )
        all.forEach { a ->
            val e = com.mmlab.supercontroller.core.domain.control.Bindings.encode(a)
            assertThat(com.mmlab.supercontroller.core.domain.control.Bindings.decode(e)).isEqualTo(true to a)
        }
        val key = com.mmlab.supercontroller.core.domain.control.Bindings.encodeKey(k)
        assertThat(com.mmlab.supercontroller.core.domain.control.Bindings.decodeKey(key)).isEqualTo(k)
    }

    @org.junit.Test fun corruptValuesAreRejected() {
        val b = com.mmlab.supercontroller.core.domain.control.Bindings
        listOf("control:NOPE", "app:not a package", "system:X", "automation:", "message:bad", "weird", "message:com.a.b:!!!").forEach {
            assertThat(b.decode(it).first).isFalse()
        }
        listOf("X|1|SINGLE", "MOTION||SINGLE", "MOTION|1|NOPE", "a|b").forEach { assertThat(b.decodeKey(it)).isNull() }
    }
}
