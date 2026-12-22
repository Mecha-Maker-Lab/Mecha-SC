package com.mmlab.mechasm.core.domain.control

/**
 * إيماءة على الشاشة بنِسَب من العرض والارتفاع (0..1).
 * الخرائط ثابتة في الكود وتتغير بتحديث التطبيق فقط (ليست قابلة للتغيير عن بُعد عمدًا).
 */
sealed interface Gesture {
    data class Swipe(val fromX: Float, val fromY: Float, val toX: Float, val toY: Float, val durationMs: Long) : Gesture
    data class Tap(val x: Float, val y: Float, val count: Int = 1) : Gesture

    /** نقر زر في التطبيق الظاهر بمعرّفه البرمجي، والأقرب إلى منتصف الشاشة إن تكرر. لا يُقرأ أي نص. */
    data class Click(val viewId: String) : Gesture
}

/** القيم المشتركة للإيماءات. */
object GestureSpec {
    /** سحبة سريعة كنقرة إصبع حقيقية: فيديو واحد في كل مرة. */
    const val SWIPE_DURATION_MS = 60L

    /** سحبة المنشورات: أبطأ حتى لا تتحول إلى قذف طويل يتخطى منشورات. */
    const val POST_SWIPE_DURATION_MS = 350L

    /** هدف زمن الاستجابة: بدء الإيماءة خلال 150ms من وصول الأمر. */
    const val LATENCY_TARGET_MS = 150L

    /** المدة بين نقرتي النقر المزدوج (أقل من مهلة النظام). */
    const val MULTI_TAP_GAP_MS = 80L

    val swipeUp = Gesture.Swipe(0.5f, 0.75f, 0.5f, 0.25f, SWIPE_DURATION_MS)
    val swipeDown = Gesture.Swipe(0.5f, 0.25f, 0.5f, 0.75f, SWIPE_DURATION_MS)
    val postUp = Gesture.Swipe(0.5f, 0.75f, 0.5f, 0.28f, POST_SWIPE_DURATION_MS)
    val postDown = Gesture.Swipe(0.5f, 0.28f, 0.5f, 0.75f, POST_SWIPE_DURATION_MS)
    val centerTap = Gesture.Tap(0.5f, 0.5f)
    val doubleCenterTap = Gesture.Tap(0.5f, 0.5f, count = 2)
}
