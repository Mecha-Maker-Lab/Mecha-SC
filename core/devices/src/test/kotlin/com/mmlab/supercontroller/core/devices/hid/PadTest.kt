package com.mmlab.supercontroller.core.devices.hid

import com.google.common.truth.Truth.assertThat
import com.mmlab.supercontroller.core.devices.pad.PadButton
import com.mmlab.supercontroller.core.devices.pad.PadData
import com.mmlab.supercontroller.core.devices.pad.PadDefaults
import com.mmlab.supercontroller.core.devices.pad.PadMapper
import com.mmlab.supercontroller.core.devices.pad.PadPart
import com.mmlab.supercontroller.core.devices.pad.PadProfile
import com.mmlab.supercontroller.core.devices.pad.PadSpot
import com.mmlab.supercontroller.core.devices.pad.PadState
import com.mmlab.supercontroller.core.devices.pad.PadStyle
import com.mmlab.supercontroller.core.devices.pad.PadTarget
import kotlinx.serialization.json.Json
import org.junit.Test

/** تقرير يد الألعاب، والخرائط، والملفات المحفوظة. */
class PadTest {
    private fun HidReport.bytes() = data.map { it.toInt() and 0xFF }

    @Test fun reportHasButtonsHatSticksAndTriggers() {
        val idle = Hid.gamepad(PadState())
        assertThat(idle.id).isEqualTo(Hid.GAMEPAD)
        assertThat(idle.bytes()).containsExactly(0, 0, 8, 128, 128, 128, 128, 0, 0).inOrder()
        val r = Hid.gamepad(PadState(setOf(PadButton.SOUTH, PadButton.R2, PadButton.UP, PadButton.RIGHT), lx = 1f, ly = -1f))
        assertThat(r.bytes()).containsExactly(1, 2, 1, 255, 1, 128, 128, 0, 255).inOrder()
    }

    // طول التقرير في الواصف يطابق ما نرسله، وإلا يرفضه الكمبيوتر
    @Test fun descriptorMatchesTheReportLength() {
        val d = Hid.DESCRIPTOR.map { it.toInt() and 0xFF }
        var bits = 0
        var id = 0
        var size = 0
        var count = 0
        var i = 0
        while (i < d.size) {
            val len = if (d[i] and 3 == 3) 4 else d[i] and 3
            val v = (1..len).fold(0) { a, n -> a or (d[i + n] shl (8 * (n - 1))) }
            when (d[i] and 0xFC) {
                0x84 -> id = v
                0x74 -> size = v
                0x94 -> count = v
                0x80 -> if (id == Hid.GAMEPAD) bits += size * count
            }
            i += 1 + len
        }
        assertThat(bits).isEqualTo(Hid.gamepad(PadState()).data.size * 8)
        assertThat(d.count { it == 0xA1 }).isAtLeast(4)
    }

    @Test fun mapperSendsOnlyChangesAndReleasesEverything() {
        val m = PadMapper()
        val p = PadProfile("a")
        val held = PadState(setOf(PadButton.SOUTH))
        assertThat(m.next(p, held).map { it.id }).containsExactly(Hid.GAMEPAD)
        assertThat(m.next(p, held)).isEmpty()
        assertThat(m.release(p).single().bytes()[0]).isEqualTo(0)
    }

    @Test fun keyboardModeWalksWithWasdAndAimsWithTheMouse() {
        val m = PadMapper()
        val p = PadProfile("a", keyboard = true)
        val out = m.next(p, PadState(setOf(PadButton.SOUTH, PadButton.R2, PadButton.L3), ly = -1f, rx = 1f))
        assertThat(out.map { it.id }).containsExactly(Hid.KEYBOARD, Hid.MOUSE).inOrder()
        assertThat(out[0].bytes()).containsExactly(Hid.SHIFT, 0, 0x2C, 0x1A, 0, 0, 0, 0).inOrder()
        assertThat(out[1].bytes()[0]).isEqualTo(1)
        assertThat(out[1].bytes()[1]).isGreaterThan(10)
        // العصا ما زالت مائلة: الفأرة تستمر والمفاتيح لا تتكرر
        assertThat(m.next(p, PadState(setOf(PadButton.SOUTH, PadButton.R2, PadButton.L3), ly = -1f, rx = 1f)).map { it.id }).containsExactly(Hid.MOUSE)
        val end = m.release(p)
        assertThat(end.flatMap { it.bytes() }.toSet()).containsExactly(0)
    }

    @Test fun remapsAButtonAndSurvivesStorage() {
        val p = PadProfile("a", "Racing", PadStyle.XBOX, map = mapOf(PadButton.SOUTH to PadTarget.Pad(PadButton.EAST).code, PadButton.L1 to "key:Q"))
        val data = PadData(listOf(p.withSpot(true, PadPart.FACE, PadSpot(0.5f, 0.5f, 1.2f))), current = "a")
        val back = Json.decodeFromString(PadData.serializer(), Json.encodeToString(PadData.serializer(), data)).profile
        assertThat(back.target(PadButton.SOUTH)).isEqualTo(PadTarget.Pad(PadButton.EAST))
        assertThat(back.target(PadButton.L1).code).isEqualTo("key:Q")
        assertThat(back.spots(true).getValue(PadPart.FACE).scale).isEqualTo(1.2f)
        assertThat(back.spots(false)).isEqualTo(PadDefaults.spots(PadStyle.XBOX, false))
        // رمز غير معروف يعود للأصل بدل أن يتعطل الزر
        assertThat(PadProfile("b", map = mapOf(PadButton.L1 to "key:??")).target(PadButton.L1)).isEqualTo(PadTarget.Pad(PadButton.L1))
    }

    @Test fun everyLayoutPlacesEveryPart() = PadStyle.entries.forEach { s ->
        listOf(true, false).forEach { wide -> assertThat(PadDefaults.spots(s, wide).keys).containsExactlyElementsIn(PadPart.entries) }
    }

    @Test fun everyTargetRoundTrips() = PadTarget.keys.forEach { assertThat(PadTarget.parse(it.code)).isEqualTo(it) }
}
