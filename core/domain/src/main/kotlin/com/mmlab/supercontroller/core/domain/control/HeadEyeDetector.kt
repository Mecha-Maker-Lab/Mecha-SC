@file:Suppress("MagicNumber")

package com.mmlab.supercontroller.core.domain.control

import kotlin.math.abs

/**
 * قراءة واحدة لوجه المستخدم من الكاميرا الأمامية (بالدرجات، ومن منظور المستخدم نفسه):
 * [yaw] موجب = التفات لليمين، [pitch] موجب = رفع الرأس، و[blinkLeft]/[blinkRight] من 0 (مفتوحة) إلى 1 (مغمضة).
 */
data class FaceSample(val timeMs: Long, val yaw: Float, val pitch: Float, val blinkLeft: Float, val blinkRight: Float)

/**
 * يحوّل قراءات الوجه إلى أوامر: إيماءة للأسفل/للأعلى، التفات لليمين/لليسار، وإغماضة طويلة.
 * منطق خالص قابل للاختبار. الوضع المحايد يُتعلَّم من القراءات الهادئة (فلا يلزم أن يواجه المستخدم الكاميرا تمامًا)،
 * وكل حركة تحتاج العودة إليه قبل تكرارها. الرمش العادي أقصر من أن يُحسب.
 */
class HeadEyeDetector {
    private var baseYaw: Float? = null
    private var basePitch = 0f
    private var headArmed = true
    private var headKey: String? = null
    private var headSince = 0L
    private var blinkArmed = true
    private var closedSince: Long? = null
    private var lastFire = Long.MIN_VALUE / 2

    /** قراءة واحدة؛ تعيد مفتاحًا من [MotionKeys] أو null. */
    fun onSample(s: FaceSample): String? {
        val by = baseYaw ?: s.yaw.also {
            baseYaw = it
            basePitch = s.pitch
        }
        return blink(s) ?: head(s, s.yaw - by, s.pitch - basePitch)
    }

    /** غاب الوجه عن الكاميرا: نُلغي أي حركة جارية دون إطلاق شيء. */
    fun onFaceLost() {
        headKey = null
        closedSince = null
    }

    // العينان مغمضتان معًا مدة طويلة = أمر واحد؛ يعود جاهزًا حين تُفتحان
    private fun blink(s: FaceSample): String? {
        val closed = s.blinkLeft >= CLOSED && s.blinkRight >= CLOSED
        if (s.blinkLeft < OPEN && s.blinkRight < OPEN) blinkArmed = true
        if (!closed) {
            closedSince = null
            return null
        }
        val since = closedSince ?: s.timeMs.also { closedSince = it }
        if (!blinkArmed || s.timeMs - since < LONG_BLINK_MS) return null
        blinkArmed = false
        return fire(s.timeMs, MotionKeys.LONG_BLINK)
    }

    private fun head(s: FaceSample, dy: Float, dp: Float): String? {
        if (abs(dy) < NEUTRAL && abs(dp) < NEUTRAL) {
            headArmed = true
            headKey = null
            // ننقل الوضع المحايد ببطء مع جلسة المستخدم
            baseYaw = (baseYaw ?: s.yaw) + (dy * DRIFT)
            basePitch += dp * DRIFT
            return null
        }
        val key = when {
            abs(dy) >= TURN && abs(dy) > abs(dp) -> if (dy > 0) MotionKeys.TURN_RIGHT else MotionKeys.TURN_LEFT
            abs(dp) >= NOD && abs(dp) > abs(dy) -> if (dp < 0) MotionKeys.NOD_DOWN else MotionKeys.NOD_UP
            else -> null
        }
        return hold(s.timeMs, key.takeIf { headArmed && s.timeMs - lastFire >= COOLDOWN_MS })
    }

    // الحركة نفسها يجب أن تثبت مدة قصيرة حتى لا تُحسب النظرة العابرة
    private fun hold(t: Long, key: String?): String? {
        if (key == null || key != headKey) {
            headKey = key
            headSince = t
            return null
        }
        if (t - headSince < HOLD_MS) return null
        headArmed = false
        headKey = null
        return fire(t, key)
    }

    private fun fire(t: Long, key: String): String {
        lastFire = t
        return key
    }

    private companion object {
        const val TURN = 20f
        const val NOD = 14f
        const val NEUTRAL = 7f
        const val DRIFT = 0.05f
        const val HOLD_MS = 120L
        const val COOLDOWN_MS = 600L
        const val CLOSED = 0.6f
        const val OPEN = 0.3f
        const val LONG_BLINK_MS = 700L
    }
}
