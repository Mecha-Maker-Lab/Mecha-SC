package com.mmlab.supercontroller.core.domain.control

/**
 * إيماءة على الشاشة بنِسَب من العرض والارتفاع (0..1)، أو إجراء نظام.
 * الخرائط ثابتة في الكود وتتغير بتحديث التطبيق فقط (ليست قابلة للتغيير عن بُعد عمدًا).
 */
sealed interface Gesture {
    data class Swipe(val fromX: Float, val fromY: Float, val toX: Float, val toY: Float, val durationMs: Long) : Gesture
    data class Tap(val x: Float, val y: Float, val count: Int = 1) : Gesture
    data class Global(val action: GlobalAction) : Gesture
}

/** القيم المشتركة للإيماءات. */
object GestureSpec {
    /** سحبة سريعة كنقرة إصبع حقيقية. */
    const val SWIPE_DURATION_MS = 60L

    /** سحبة الصفحة في المتصفح: أبطأ قليلًا حتى لا تتحول إلى قذف طويل. */
    const val PAGE_SWIPE_DURATION_MS = 250L

    /** هدف زمن الاستجابة: بدء الإيماءة خلال 150ms من وصول الأمر. */
    const val LATENCY_TARGET_MS = 150L

    /** المدة بين نقرتي النقر المزدوج (أقل من مهلة النظام). */
    const val MULTI_TAP_GAP_MS = 80L

    val swipeUp = Gesture.Swipe(0.5f, 0.75f, 0.5f, 0.25f, SWIPE_DURATION_MS)
    val swipeDown = Gesture.Swipe(0.5f, 0.25f, 0.5f, 0.75f, SWIPE_DURATION_MS)
    val swipeLeft = Gesture.Swipe(0.85f, 0.5f, 0.15f, 0.5f, SWIPE_DURATION_MS)
    val swipeRight = Gesture.Swipe(0.15f, 0.5f, 0.85f, 0.5f, SWIPE_DURATION_MS)
    val centerTap = Gesture.Tap(0.5f, 0.5f)
    val doubleCenterTap = Gesture.Tap(0.5f, 0.5f, count = 2)

    /** سحبة بمقدار شاشة واحدة تقريبًا (المتصفح والمقالات). */
    val pageDown = Gesture.Swipe(0.5f, 0.85f, 0.5f, 0.15f, PAGE_SWIPE_DURATION_MS)
    val pageUp = Gesture.Swipe(0.5f, 0.15f, 0.5f, 0.85f, PAGE_SWIPE_DURATION_MS)

    /** نقرة طرفية: يمين الشاشة/يسارها (التالي والسابق في القارئ والعرض التقديمي). */
    val tapEnd = Gesture.Tap(0.92f, 0.5f)
    val tapStart = Gesture.Tap(0.08f, 0.5f)
}
