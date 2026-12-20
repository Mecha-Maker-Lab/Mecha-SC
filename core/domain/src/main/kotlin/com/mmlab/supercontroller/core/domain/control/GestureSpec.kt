package com.mmlab.supercontroller.core.domain.control

/**
 * إحداثيات الإيماءات ومدتها في مكان واحد. القيم نِسَب من عرض الشاشة وارتفاعها.
 * إن غيّر TikTok واجهته تُصلَح هنا بتحديث للتطبيق (ليست قابلة للتغيير عن بُعد عمدًا).
 */
object GestureSpec {
    /** منتصف الشاشة أفقيًا. */
    const val SWIPE_X = 0.5f

    /** السحب للأعلى (الفيديو التالي) من 75% إلى 25% من الارتفاع، والعكس للسابق. */
    const val SWIPE_LOW_Y = 0.75f
    const val SWIPE_HIGH_Y = 0.25f

    /** سحبة سريعة كنقرة إصبع حقيقية. */
    const val SWIPE_DURATION_MS = 60L

    /** النقر في منتصف الشاشة للتشغيل/الإيقاف. */
    const val TAP_X = 0.5f
    const val TAP_Y = 0.5f
    const val TAP_DURATION_MS = 1L

    /** هدف زمن الاستجابة: بدء الإيماءة خلال 150ms من وصول الزر. */
    const val LATENCY_TARGET_MS = 150L

    data class Stroke(val fromX: Float, val fromY: Float, val toX: Float, val toY: Float, val durationMs: Long)

    fun strokeFor(action: ControlAction, width: Int, height: Int): Stroke = when (action) {
        ControlAction.NEXT_VIDEO -> Stroke(width * SWIPE_X, height * SWIPE_LOW_Y, width * SWIPE_X, height * SWIPE_HIGH_Y, SWIPE_DURATION_MS)
        ControlAction.PREVIOUS_VIDEO -> Stroke(width * SWIPE_X, height * SWIPE_HIGH_Y, width * SWIPE_X, height * SWIPE_LOW_Y, SWIPE_DURATION_MS)
        ControlAction.TOGGLE_PLAY -> Stroke(width * TAP_X, height * TAP_Y, width * TAP_X, height * TAP_Y, TAP_DURATION_MS)
    }
}
