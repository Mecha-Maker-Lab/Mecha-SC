package com.mmlab.supercontroller.core.domain.ads

/**
 * حالة الاستراحات الإعلانية المحفوظة على الجهاز.
 *
 * @property scrollsSinceBreak التمريرات منذ آخر استراحة.
 * @property intervalIndex موضعنا في دورة الفترات (0 ⇒ 50، 1 ⇒ 30).
 */
data class AdBreakState(val scrollsSinceBreak: Int = 0, val intervalIndex: Int = 0)

/** نتيجة تمريرة واحدة. */
sealed interface ScrollResult {
    /** التمريرة مسموحة. [untilBreak] = التمريرات المتبقية قبل الاستراحة القادمة. */
    data class Allowed(val untilBreak: Int) : ScrollResult

    /** حان وقت الإعلان: لا تمرير حتى تكتمل الاستراحة الإعلانية. */
    data object BreakDue : ScrollResult
}

/**
 * جدول الإعلانات الإجبارية (بلا Android): إعلان بعد 50 تمريرة، ثم بعد 30، ثم 50، وهكذا بالتناوب.
 * التمريرة رقم 50 تمر، والضغطة التالية تفتح الاستراحة الإعلانية بدل التمرير.
 */
object AdBreakSchedule {
    /** الفترات بالتناوب. */
    val INTERVALS: List<Int> = listOf(50, 30)

    /** لا إعلانات في الجلسة الأولى الكاملة: تبدأ من الجلسة الثانية. */
    const val FIRST_AD_SESSION = 2

    /** عدد تمريرات الفترة الحالية. floorMod يحمي من أي قيمة محفوظة تالفة (سالبة أو أكبر من الدورة). */
    fun threshold(state: AdBreakState): Int = INTERVALS[Math.floorMod(state.intervalIndex, INTERVALS.size)]

    /** التمريرات المتبقية قبل الاستراحة (لا تنزل تحت الصفر). */
    fun untilBreak(state: AdBreakState): Int = (threshold(state) - state.scrollsSinceBreak).coerceAtLeast(0)

    /** هل حان وقت الإعلان؟ */
    fun isDue(state: AdBreakState): Boolean = untilBreak(state) == 0

    /** تسجيل تمريرة: تُحتسب فقط إن لم يحن الإعلان بعد. */
    fun onScroll(state: AdBreakState): Pair<AdBreakState, ScrollResult> {
        if (isDue(state)) return state to ScrollResult.BreakDue
        val next = state.copy(scrollsSinceBreak = state.scrollsSinceBreak + 1)
        return next to ScrollResult.Allowed(untilBreak(next))
    }

    /**
     * انتهت الاستراحة: نبدأ العد من الصفر وننتقل للفترة التالية في الدورة.
     * لا أثر لها إن لم يحن الإعلان (مثلًا شاشة استراحة فُتحت مرتين) حتى لا نتخطى فترة.
     */
    fun complete(state: AdBreakState): AdBreakState {
        if (!isDue(state)) return state
        return AdBreakState(scrollsSinceBreak = 0, intervalIndex = Math.floorMod(state.intervalIndex + 1, INTERVALS.size))
    }

    /** هل الإعلانات مسموحة في هذه الجلسة؟ */
    fun adsAllowed(sessionCount: Int): Boolean = sessionCount >= FIRST_AD_SESSION
}
