package com.mmlab.mechasm.core.domain.voice

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * كلمة شخصية واحدة: يسجّل المستخدم الكلمة ثلاث مرات، ونقارن كل مقطع كلام جديد بتسجيلاته
 * بمحاذاة زمنية (DTW) تتحمّل اختلاف سرعة النطق. العتبة تُشتق من تشابه التسجيلات فيما بينها.
 */
class WordMatcher(private val templates: List<Array<FloatArray>>) {
    /** أعلى مسافة مقبولة: أبعد تسجيلين عن بعضهما مع هامش. */
    val threshold: Float = run {
        val pairs = templates.indices.flatMap { i -> (i + 1 until templates.size).map { j -> distance(templates[i], templates[j]) } }
        (pairs.maxOrNull() ?: 0f) * MARGIN
    }

    fun matches(features: Array<FloatArray>): Boolean = score(features) <= 1f

    /** بُعد ما قيل عن الكلمة نسبةً إلى عتبتها: 1 أو أقل ⇒ هي الكلمة، والأصغر أقرب. */
    fun score(features: Array<FloatArray>): Float =
        if (templates.size < MIN_TEMPLATES || features.isEmpty()) Float.MAX_VALUE else templates.minOf { distance(it, features) } / max(threshold, EPSILON)

    companion object {
        const val MIN_TEMPLATES = 3
        private const val MARGIN = 1.15f
        private const val BAND = 0.3f
        private const val MAX_RATIO = 2f
        private const val MIN_PAIRS = 2
        private const val EPSILON = 1e-3f

        /** هل التسجيلات متقاربة بما يكفي؟ (تسجيل شاذ يُفسد العتبة) */
        fun consistent(templates: List<Array<FloatArray>>): Boolean {
            val d = templates.indices.flatMap { i -> (i + 1 until templates.size).map { j -> distance(templates[i], templates[j]) } }
            if (d.size < MIN_PAIRS) return true
            return d.max() <= d.min() * MAX_RATIO + EPSILON
        }

        /** مسافة DTW مطبّعة بطول المسار، داخل نطاق Sakoe-Chiba؛ المقاطع المتباعدة الطول تُرفض مباشرة. */
        fun distance(a: Array<FloatArray>, b: Array<FloatArray>): Float {
            val n = a.size
            val m = b.size
            if (n == 0 || m == 0 || max(n, m) > MAX_RATIO * min(n, m)) return Float.MAX_VALUE
            val band = max(abs(n - m), (BAND * max(n, m)).toInt())
            var prev = FloatArray(m + 1) { Float.MAX_VALUE }
            prev[0] = 0f
            for (i in 1..n) {
                val cur = FloatArray(m + 1) { Float.MAX_VALUE }
                for (j in max(1, i - band)..min(m, i + band)) {
                    val best = min(prev[j - 1], min(prev[j], cur[j - 1]))
                    if (best != Float.MAX_VALUE) cur[j] = best + euclid(a[i - 1], b[j - 1])
                }
                prev = cur
            }
            return prev[m] / (n + m)
        }

        private fun euclid(x: FloatArray, y: FloatArray): Float {
            var s = 0f
            for (k in x.indices) {
                val d = x[k] - y[k]
                s += d * d
            }
            return sqrt(s)
        }
    }
}
