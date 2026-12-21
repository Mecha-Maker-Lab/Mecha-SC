package com.mmlab.supercontroller.core.devices.ir

import com.google.common.truth.Truth.assertThat
import com.mmlab.supercontroller.core.domain.devices.TvKey
import java.io.File
import org.junit.Test

/** ترميز البروتوكولات: نفكّ النمط الناتج ونقارن البتات بالمتوقع من تعريف كل بروتوكول. */
class IrEncoderTest {
    @Test fun necFrame() {
        val t = IrEncoder.encode("NEC", 0x07, 0x02)!!
        assertThat(t.frequency).isEqualTo(38_000)
        assertThat(t.pattern.take(2)).containsExactly(9000, 4500).inOrder()
        assertThat(t.pattern.size).isEqualTo(2 + 32 * 2 + 1)
        // العنوان ثم عكسه ثم الأمر ثم عكسه، الأقل أهمية أولًا
        assertThat(distanceBits(t.pattern, 32, 1000)).isEqualTo(0xFD02F807L)
    }

    @Test fun necExtendedAnd42() {
        assertThat(distanceBits(IrEncoder.encode("NECext", 0xBF40, 0xF708)!!.pattern, 32, 1000)).isEqualTo(0xF708BF40L)
        val t = IrEncoder.encode("NEC42", 0x1C1, 0x12)!!
        assertThat(t.pattern.size).isEqualTo(2 + 42 * 2 + 1)
        val bits = distanceBits(t.pattern, 42, 1000)
        assertThat(bits and 0x1FFF).isEqualTo(0x1C1L)
        assertThat((bits shr 13) and 0x1FFF).isEqualTo(0x1C1L xor 0x1FFF)
        assertThat((bits shr 26) and 0xFF).isEqualTo(0x12L)
        assertThat((bits shr 34) and 0xFF).isEqualTo(0xEDL)
    }

    @Test fun samsungRepeatsAddress() {
        val t = IrEncoder.encode("Samsung32", 0x07, 0x02)!!
        assertThat(t.pattern.take(2)).containsExactly(4500, 4500).inOrder()
        assertThat(distanceBits(t.pattern, 32, 1000)).isEqualTo(0xFD020707L)
    }

    @Test fun kaseikyoParity() {
        // Panasonic: المورّد 0x2002
        val t = IrEncoder.encode("Kaseikyo", 0x00200200, 0x0D)!!
        assertThat(t.frequency).isEqualTo(37_000)
        val bits = distanceBits(t.pattern, 48, 800)
        val bytes = (0 until 6).map { ((bits shr (it * 8)) and 0xFF).toInt() }
        assertThat(bytes.take(2)).containsExactly(0x02, 0x20).inOrder()
        assertThat(bytes[5]).isEqualTo(bytes[2] xor bytes[3] xor bytes[4])
    }

    @Test fun sonyRepeatsThreeTimesEvery45ms() {
        val t = IrEncoder.encode("SIRC", 0x01, 0x15)!!
        assertThat(t.frequency).isEqualTo(40_000)
        val frame = 2 + 12 * 2 - 1
        assertThat(t.pattern.size).isEqualTo(frame * 3 + 2)
        assertThat(t.pattern.take(frame + 1).sum()).isEqualTo(45_000)
        // طول النبضة هو البت: 0x15 ثم العنوان 1
        val marks = (0 until 12).map { t.pattern[2 + it * 2] == 1200 }
        assertThat(marks).containsExactly(true, false, true, false, true, false, false, true, false, false, false, false).inOrder()
    }

    @Test fun rc5Manchester() {
        val t = IrEncoder.encode("RC5", 0x00, 0x0C)!!
        assertThat(t.frequency).isEqualTo(36_000)
        // 1 1 0 | 00000 | 001100: يبدأ بنبضة بعد حذف السكون الأول
        assertThat(manchester(t.pattern, 889, leadingSpace = true, oneIsSpaceFirst = true)).isEqualTo("11000000001100")
        assertThat(manchester(IrEncoder.encode("RC5X", 0x00, 0x0C)!!.pattern, 889, leadingSpace = true, oneIsSpaceFirst = true))
            .isEqualTo("10000000001100")
    }

    @Test fun rc6Header() {
        val t = IrEncoder.encode("RC6", 0x00, 0x0C)!!
        assertThat(t.pattern.take(2)).containsExactly(2666, 889).inOrder()
        assertThat(t.pattern.size % 2).isEqualTo(1)
        assertThat(t.pattern.all { it > 0 }).isTrue()
    }

    @Test fun rawValidationAndUnknownProtocol() {
        assertThat(IrEncoder.raw(38_000, intArrayOf(100, 200, 100))).isNotNull()
        assertThat(IrEncoder.raw(38_000, intArrayOf(100, 200))).isNull()
        assertThat(IrEncoder.raw(38_000, intArrayOf(100, 0, 100))).isNull()
        assertThat(IrEncoder.encode("Unknown", 1, 1)).isNull()
    }

    @Test fun everyButtonInTheBundledDatabaseEncodes() {
        val remotes = IrDatabase.parse(File("src/main/assets/ir/codes.json").readText())
        assertThat(remotes.size).isAtLeast(100)
        remotes.forEach { r ->
            assertThat(r.buttons).isNotEmpty()
            r.buttons.forEach { b ->
                val t = b.code.transmission()
                assertThat(t).isNotNull()
                assertThat(t!!.pattern.sum()).isAtMost(2_000_000)
            }
        }
        assertThat(remotes.map { it.id }.toSet()).hasSize(remotes.size)
    }

    @Test fun keyNamesMatchTheDatabase() {
        assertThat(IrConnector.names(TvKey.VOLUME_DOWN)).contains("Vol_dn")
        assertThat(IrConnector.names(TvKey.CHANNEL_UP)).contains("Ch_next")
    }

    /** يفك ترميز مسافة النبضة: الفراغ الأطول من [threshold] = 1. */
    private fun distanceBits(p: IntArray, bits: Int, threshold: Int): Long {
        var v = 0L
        for (i in 0 until bits) if (p[3 + i * 2] > threshold) v = v or (1L shl i)
        return v
    }

    /** يحوّل النمط إلى أنصاف بتات ثم إلى بتات Manchester. */
    private fun manchester(p: IntArray, half: Int, leadingSpace: Boolean, oneIsSpaceFirst: Boolean): String {
        val levels = mutableListOf<Boolean>()
        if (leadingSpace) levels += false
        p.forEachIndexed { i, us -> repeat(us / half) { levels += i % 2 == 0 } }
        if (levels.size % 2 == 1) levels += false
        return levels.chunked(2).joinToString("") { (a, b) -> if ((!a && b) == oneIsSpaceFirst) "1" else "0" }
    }
}
