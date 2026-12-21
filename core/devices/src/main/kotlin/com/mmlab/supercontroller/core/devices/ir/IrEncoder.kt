@file:Suppress("MagicNumber")

package com.mmlab.supercontroller.core.devices.ir

/** إشارة جاهزة للإرسال: تردد الحامل ونمط تشغيل/إطفاء بالميكروثانية يبدأ بنبضة. */
class IrTransmission(val frequency: Int, val pattern: IntArray)

/**
 * يحوّل أكواد البروتوكولات الشائعة إلى نمط نبضات (التوقيتات من تعريفات البروتوكولات المنشورة).
 * دالة خالصة تُختبر وحدها؛ null = بروتوكول غير مدعوم.
 */
object IrEncoder {
    private const val MAX_TOTAL_US = 2_000_000

    fun encode(protocol: String, address: Long, command: Long): IrTransmission? = when (protocol) {
        "NEC" -> nec(nec32(address, command), 32)

        "NECext" -> nec((address and 0xFFFF) or ((command and 0xFFFF) shl 16), 32)

        "NEC42" -> nec(
            (address and 0x1FFF) or ((address.inv() and 0x1FFF) shl 13) or ((command and 0xFF) shl 26) or ((command.inv() and 0xFF) shl 34),
            42,
        )

        "NEC42ext" -> nec((address and 0x3FFFFFF) or ((command and 0xFFFF) shl 26), 42)

        "Samsung32" -> distance(38_000, 4500, 4500, 550, 1650, 550, samsung(address, command), 32, 550)

        "Pioneer" -> repeat(distance(40_000, 8500, 4225, 500, 1500, 500, nec32(address, command), 32, 500), 2, 26_000)

        "Kaseikyo" -> distance(37_000, 3456, 1728, 432, 1296, 432, kaseikyo(address, command), 48, 432)

        "SIRC" -> sirc((command and 0x7F) or ((address and 0x1F) shl 7), 12)

        "SIRC15" -> sirc((command and 0x7F) or ((address and 0xFF) shl 7), 15)

        "SIRC20" -> sirc((command and 0x7F) or ((address and 0x1FFF) shl 7), 20)

        "RC5" -> rc5(address, command, field = true)

        "RC5X" -> rc5(address, command, field = false)

        "RC6" -> rc6(address, command)

        else -> null
    }

    /** نمط خام من الملف: يُقبل فقط إن كان صالحًا لـ Android (موجب، ينتهي بنبضة، ≤ ثانيتين). */
    fun raw(frequency: Int, pattern: IntArray): IrTransmission? =
        IrTransmission(frequency, pattern).takeIf { pattern.isNotEmpty() && pattern.size % 2 == 1 && pattern.all { it > 0 } && pattern.sum() <= MAX_TOTAL_US }

    private fun nec32(address: Long, command: Long): Long {
        val a = address and 0xFF
        val c = command and 0xFF
        return a or ((a xor 0xFF) shl 8) or (c shl 16) or ((c xor 0xFF) shl 24)
    }

    private fun samsung(address: Long, command: Long): Long {
        val a = address and 0xFF
        val c = command and 0xFF
        return a or (a shl 8) or (c shl 16) or ((c xor 0xFF) shl 24)
    }

    private fun kaseikyo(address: Long, command: Long): Long {
        val id = (address shr 24) and 3
        val vendor = (address shr 8) and 0xFFFF
        val genre1 = (address shr 4) and 0xF
        val genre2 = address and 0xF
        val b0 = vendor and 0xFF
        val b1 = vendor shr 8
        val vp = (b0 xor b1).let { (it and 0xF) xor (it shr 4) }
        val b2 = vp or (genre1 shl 4)
        val b3 = genre2 or ((command and 0xF) shl 4)
        val b4 = (id shl 6) or ((command shr 4) and 0x3F)
        val b5 = b2 xor b3 xor b4
        return b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24) or (b4 shl 32) or (b5 shl 40)
    }

    private fun nec(data: Long, bits: Int) = distance(38_000, 9000, 4500, 560, 1690, 560, data, bits, 560)

    /** ترميز بمسافة النبضة: مقدمة، ثم البتات (الأقل أهمية أولًا)، ثم نبضة إيقاف. */
    @Suppress("LongParameterList")
    private fun distance(freq: Int, headMark: Int, headSpace: Int, mark: Int, one: Int, zero: Int, data: Long, bits: Int, stop: Int): IrTransmission {
        val p = ArrayList<Int>(bits * 2 + 3)
        p += headMark
        p += headSpace
        for (i in 0 until bits) {
            p += mark
            p += if ((data shr i) and 1L == 1L) one else zero
        }
        p += stop
        return IrTransmission(freq, p.toIntArray())
    }

    /** Sony: طول النبضة هو البت، والإطار يُكرَّر 3 مرات بدورة 45 ms. */
    private fun sirc(data: Long, bits: Int): IrTransmission {
        val p = mutableListOf(2400, 600)
        for (i in 0 until bits) {
            p += if ((data shr i) and 1L == 1L) 1200 else 600
            p += 600
        }
        p.removeAt(p.lastIndex)
        return repeat(IrTransmission(40_000, p.toIntArray()), 3, 45_000, period = true)
    }

    /** يكرر الإطار؛ الفاصل ثابت، أو يكمل الدورة إلى [gap] إن كان [period]. */
    private fun repeat(t: IrTransmission, times: Int, gap: Int, period: Boolean = false): IrTransmission {
        val frame = t.pattern.toList()
        val pause = if (period) (gap - frame.sum()).coerceAtLeast(frame.last()) else gap
        val p = ArrayList<Int>()
        repeat(times) { n ->
            p += frame
            if (n < times - 1) p += pause
        }
        return IrTransmission(t.frequency, p.toIntArray())
    }

    /** RC5 (Manchester، نصف البت 889 µs): 1 = سكون ثم نبضة. */
    private fun rc5(address: Long, command: Long, field: Boolean): IrTransmission {
        val bits = mutableListOf(true, field, false)
        for (i in 4 downTo 0) bits += (address shr i) and 1L == 1L
        for (i in 5 downTo 0) bits += (command shr i) and 1L == 1L
        val levels = bits.flatMap { if (it) listOf(false, true) else listOf(true, false) }.map { it to 889 }
        return IrTransmission(36_000, merge(levels))
    }

    /** RC6 الوضع 0: مقدمة، بت البداية، 3 بتات الوضع، بت التبديل بعرض مضاعف، ثم 8+8 بتات. 1 = نبضة ثم سكون. */
    private fun rc6(address: Long, command: Long): IrTransmission {
        val levels = mutableListOf(true to 2666, false to 889)
        fun bit(v: Boolean, unit: Int) {
            levels += v to unit
            levels += !v to unit
        }
        bit(true, 444)
        repeat(3) { bit(false, 444) }
        bit(false, 889)
        for (i in 7 downTo 0) bit((address shr i) and 1L == 1L, 444)
        for (i in 7 downTo 0) bit((command shr i) and 1L == 1L, 444)
        return IrTransmission(36_000, merge(levels))
    }

    /** يدمج المستويات المتتالية المتماثلة، ويحذف السكون في البداية والنهاية. */
    private fun merge(levels: List<Pair<Boolean, Int>>): IntArray {
        val out = ArrayList<Int>()
        var on: Boolean? = null
        levels.dropWhile { !it.first }.forEach { (level, us) ->
            if (level == on) out[out.lastIndex] = out.last() + us else out += us
            on = level
        }
        if (on == false) out.removeAt(out.lastIndex)
        return out.toIntArray()
    }
}
