// رؤوس WAV ومعاملات الصوت أرقام ثابتة معروفة
@file:Suppress("MagicNumber")

package com.mmlab.supercontroller.core.domain.voice

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** معالجة صوت ميكا (PCM 16-بت): لمسة آلية خفيفة جدًا، وغلاف شدة لكل [FRAME_MS] يحرّك فتحات الفم. */
object WavVoice {
    const val FRAME_MS = 40

    class Result(val wav: ByteArray, val envelope: FloatArray)

    /** null إن لم يكن الملف WAV بصيغة PCM 16-بت. */
    fun process(wav: ByteArray): Result? {
        val b = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
        val header = wav.size >= 44 && b.getInt(0) == RIFF && b.getInt(8) == WAVE
        val fmt = (if (header) chunk(b, FMT) else null) ?: return null
        val data = chunk(b, DATA) ?: return null
        val channels = b.getShort(fmt.first + 2).toInt()
        val rate = b.getInt(fmt.first + 4)
        val pcm16 = b.getShort(fmt.first).toInt() == 1 && b.getShort(fmt.first + 14).toInt() == 16
        if (!pcm16 || channels < 1 || rate <= 0) return null
        val n = data.second / 2
        val x = FloatArray(n) { b.getShort(data.first + it * 2) / 32768f }
        val y = robot(x, rate * channels)
        val out = wav.copyOf()
        val o = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
        y.forEachIndexed { i, v -> o.putShort(data.first + i * 2, (v.coerceIn(-1f, 1f) * 32767).toInt().toShort()) }
        return Result(out, envelope(y, rate * channels))
    }

    /** صدى معدني قصير جدًا مع قليل من التعديل الحلقي: يوحي بالآلة ويبقى الصوت بشريًا. */
    private fun robot(x: FloatArray, rate: Int): FloatArray {
        val d1 = (rate * 0.0071f).toInt().coerceAtLeast(1)
        val d2 = (rate * 0.0113f).toInt().coerceAtLeast(1)
        val step = 2 * PI * 58 / rate
        return FloatArray(x.size) { i ->
            val a = if (i >= d1) x[i - d1] else 0f
            val c = if (i >= d2) x[i - d2] else 0f
            val ring = x[i] * sin(step * i).toFloat()
            x[i] * 0.84f + a * 0.13f + c * 0.08f + ring * 0.07f
        }
    }

    private fun envelope(x: FloatArray, rate: Int): FloatArray {
        val size = (rate * FRAME_MS / 1000).coerceAtLeast(1)
        val raw = FloatArray((x.size + size - 1) / size) { f ->
            var sum = 0f
            val end = minOf(x.size, (f + 1) * size)
            for (i in f * size until end) sum += abs(x[i])
            sum / size
        }
        val peak = raw.maxOrNull()?.takeIf { it > 0.0001f } ?: return raw
        return FloatArray(raw.size) { (raw[it] / peak).coerceIn(0f, 1f) }
    }

    /** نبض مقاطع تقريبي للجمل المسجّلة (لا نفك ترميزها). */
    fun syllable(frame: Int): Float = (0.35f + 0.65f * abs(sin(frame * 0.9 + sin(frame * 0.37))).toFloat()).coerceIn(0f, 1f)

    private fun chunk(b: ByteBuffer, id: Int): Pair<Int, Int>? {
        var at = 12
        while (at + 8 <= b.limit()) {
            val size = b.getInt(at + 4)
            // بعض المحركات تكتب حجمًا غير نهائي؛ نأخذ ما تبقى من الملف
            val real = if (size < 0 || at + 8 + size > b.limit()) b.limit() - at - 8 else size
            if (b.getInt(at) == id) return at + 8 to real
            at += 8 + real + (real and 1)
        }
        return null
    }

    private const val RIFF = 0x46464952
    private const val WAVE = 0x45564157
    private const val FMT = 0x20746D66
    private const val DATA = 0x61746164
}
