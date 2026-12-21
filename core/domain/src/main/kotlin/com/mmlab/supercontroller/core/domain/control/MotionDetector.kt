package com.mmlab.supercontroller.core.domain.control

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * يحوّل قراءات مقياس التسارع (م/ث²) إلى حركات: إمالة يمين/يسار، قلب الهاتف على وجهه، وهز.
 * منطق خالص بالأوقات بالمللي ثانية حتى يُختبر بلا جهاز. كل حركة تحتاج العودة للوضع المحايد قبل تكرارها،
 * فلا تتكرر الأوامر والهاتف مائل.
 */
class MotionDetector {
    private var tiltArmed = true
    private var flipArmed = true
    private var tiltSince: Long? = null
    private var lastFire = Long.MIN_VALUE / 2
    private val peaks = ArrayDeque<Long>()

    /** قراءة واحدة؛ تعيد مفتاح الحركة من [MotionKeys] أو null. */
    fun onSample(timeMs: Long, x: Float, y: Float, z: Float): String? {
        val magnitude = sqrt(x * x + y * y + z * z)
        val shake = shake(timeMs, magnitude)
        return when {
            shake -> fire(timeMs, MotionKeys.SHAKE)

            // الهز يحرّك المحاور بعنف: لا إمالة ولا قلب خلاله
            timeMs - lastFire < COOLDOWN_MS -> null

            else -> flip(timeMs, z) ?: tilt(timeMs, x, z, steady = abs(magnitude - GRAVITY) < STEADY)
        }
    }

    // ثلاث قمم تسارع قوية خلال أقل من ثانية = هز
    private fun shake(t: Long, magnitude: Float): Boolean {
        if (abs(magnitude - GRAVITY) < SHAKE_FORCE) return false
        if (peaks.lastOrNull()?.let { t - it < PEAK_GAP_MS } == true) return false
        peaks.addLast(t)
        while (peaks.isNotEmpty() && t - peaks.first() > SHAKE_WINDOW_MS) peaks.removeFirst()
        if (peaks.size < SHAKE_PEAKS) return false
        peaks.clear()
        return true
    }

    // الوجه للأسفل بعد أن كان للأعلى = قلب؛ يعود جاهزًا حين يُرفع الهاتف
    private fun flip(t: Long, z: Float): String? {
        if (z > FACE_UP) flipArmed = true
        if (z < FACE_DOWN && flipArmed) {
            flipArmed = false
            return fire(t, MotionKeys.FLIP)
        }
        return null
    }

    // الحافة اليمنى للأسفل ⇒ x سالب (التالي)، واليسرى ⇒ x موجب (السابق). الإمالة المقصودة هادئة وتثبت 100 ملّي ثانية
    private fun tilt(t: Long, x: Float, z: Float, steady: Boolean): String? {
        if (abs(x) < NEUTRAL) tiltArmed = true
        val deliberate = steady && abs(x) >= TILT && z >= FACE_DOWN
        if (!tiltArmed || !deliberate) {
            tiltSince = null
            return null
        }
        val since = tiltSince ?: t.also { tiltSince = it }
        if (t - since < HOLD_MS) return null
        tiltArmed = false
        tiltSince = null
        return fire(t, if (x < 0) MotionKeys.TILT_FORWARD else MotionKeys.TILT_BACK)
    }

    private fun fire(t: Long, key: String): String {
        lastFire = t
        return key
    }

    private companion object {
        const val GRAVITY = 9.81f
        const val TILT = 5.5f
        const val NEUTRAL = 2.5f
        const val STEADY = 3f
        const val HOLD_MS = 100L
        const val FACE_UP = 5f
        const val FACE_DOWN = -7f
        const val SHAKE_FORCE = 12f
        const val SHAKE_PEAKS = 3
        const val SHAKE_WINDOW_MS = 900L
        const val PEAK_GAP_MS = 80L
        const val COOLDOWN_MS = 700L
    }
}
