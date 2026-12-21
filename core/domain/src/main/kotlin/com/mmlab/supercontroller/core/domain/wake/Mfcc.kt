@file:Suppress("MagicNumber")

package com.mmlab.supercontroller.core.domain.wake

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

/**
 * معاملات MFCC لصوت أحادي 16 كيلوهرتز: إطار 25 ملّي ثانية كل 10، و12 معاملًا (بلا c0 حتى لا يؤثر علوّ الصوت)،
 * مع طرح متوسط كل معامل على المقطع كله (CMN) ليقلّ أثر الميكروفون والغرفة. Kotlin خالص بلا مكتبات.
 */
object Mfcc {
    const val SAMPLE_RATE = 16_000
    const val HOP = 160
    private const val FRAME = 400
    private const val FFT = 512
    private const val FILTERS = 26
    private const val COEFFS = 12

    private val window = FloatArray(FRAME) { (0.54 - 0.46 * cos(2 * PI * it / (FRAME - 1))).toFloat() }
    private val filters: Array<FloatArray> = melFilters()

    /** مقطع صوتي (قيم بين -1 و1) ← مصفوفة إطارات × 12 معاملًا. */
    fun of(samples: FloatArray): Array<FloatArray> {
        if (samples.size < FRAME) return emptyArray()
        val pre = FloatArray(samples.size) { i -> if (i == 0) samples[0] else samples[i] - 0.97f * samples[i - 1] }
        val count = 1 + (pre.size - FRAME) / HOP
        val out = Array(count) { f -> frame(pre, f * HOP) }
        // CMN
        for (c in 0 until COEFFS) {
            val mean = out.sumOf { it[c].toDouble() } / count
            for (row in out) row[c] -= mean.toFloat()
        }
        return out
    }

    private fun frame(x: FloatArray, start: Int): FloatArray {
        val re = DoubleArray(FFT)
        val im = DoubleArray(FFT)
        for (i in 0 until FRAME) re[i] = (x[start + i] * window[i]).toDouble()
        fft(re, im)
        val power = DoubleArray(FFT / 2 + 1) { k -> (re[k] * re[k] + im[k] * im[k]) / FFT }
        val logMel = DoubleArray(FILTERS) { m ->
            var e = 0.0
            for (k in power.indices) e += filters[m][k] * power[k]
            ln(max(e, 1e-10))
        }
        // DCT-II، نتخطى c0
        return FloatArray(COEFFS) { j ->
            val n = j + 1
            var s = 0.0
            for (m in 0 until FILTERS) s += logMel[m] * cos(PI * n * (m + 0.5) / FILTERS)
            s.toFloat()
        }
    }

    // FFT تكراري بالأساس 2 في المكان
    private fun fft(re: DoubleArray, im: DoubleArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j or bit
            if (i < j) {
                re[i] = re[j].also { re[j] = re[i] }
                im[i] = im[j].also { im[j] = im[i] }
            }
        }
        var len = 2
        while (len <= n) {
            val ang = -2 * PI / len
            for (i in 0 until n step len) {
                for (k in 0 until len / 2) {
                    val wr = cos(ang * k)
                    val wi = sin(ang * k)
                    val a = i + k
                    val b = a + len / 2
                    val tr = re[b] * wr - im[b] * wi
                    val ti = re[b] * wi + im[b] * wr
                    re[b] = re[a] - tr
                    im[b] = im[a] - ti
                    re[a] += tr
                    im[a] += ti
                }
            }
            len = len shl 1
        }
    }

    private fun melFilters(): Array<FloatArray> {
        fun mel(hz: Double) = 2595 * log10(1 + hz / 700)
        fun hz(mel: Double) = 700 * (10.0.pow(mel / 2595) - 1)
        val lo = mel(20.0)
        val hi = mel(7_600.0)
        val bins = IntArray(FILTERS + 2) { i -> ((FFT + 1) * hz(lo + (hi - lo) * i / (FILTERS + 1)) / SAMPLE_RATE).toInt() }
        return Array(FILTERS) { m ->
            FloatArray(FFT / 2 + 1) { k ->
                val (l, c, r) = Triple(bins[m], bins[m + 1], bins[m + 2])
                when {
                    k in l until c && c > l -> (k - l).toFloat() / (c - l)
                    k in c..r && r > c -> (r - k).toFloat() / (r - c)
                    else -> 0f
                }
            }
        }
    }
}
