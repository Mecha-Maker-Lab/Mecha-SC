package com.mmlab.supercontroller.core.domain.ads

/**
 * حالة الاستراحات الإعلانية المحفوظة على الجهاز.
 *
 * @property commandsSinceBreak الأوامر المنفَّذة منذ آخر استراحة (من كل طرق التحكم معًا، ومنها خطوات التمرير التلقائي).
 */
data class AdBreakState(val commandsSinceBreak: Int = 0)

/** نتيجة أمر واحد. */
sealed interface CommandResult {
    /** الأمر مسموح. [untilBreak] = الأوامر المتبقية قبل الاستراحة القادمة. */
    data class Allowed(val untilBreak: Int) : CommandResult

    /** حان وقت الإعلان: الأمر التالي يفتح شاشة الاستراحة بدل التنفيذ. */
    data object BreakDue : CommandResult
}

/**
 * جدول الاستراحات (بلا Android): استراحة إعلانية كل 25 أمرًا، محسوبة عبر كل طرق التحكم.
 * الأمر رقم 25 يُنفَّذ، والأمر التالي يفتح شاشة الاستراحة داخل Super Controller ثم يعود للتطبيق المتحكَّم به.
 */
object AdBreakSchedule {
    /** عدد الأوامر بين كل استراحتين. */
    const val INTERVAL = 25

    /** لا إعلانات في الجلسة الأولى: يبدأ العد من الجلسة الثانية. */
    const val FIRST_AD_SESSION = 2

    /** الأوامر المتبقية قبل الاستراحة (لا تنزل تحت الصفر ولا تتجاوز الفترة حتى مع قيمة محفوظة تالفة). */
    fun untilBreak(state: AdBreakState): Int = (INTERVAL - state.commandsSinceBreak).coerceIn(0, INTERVAL)

    /** هل حان وقت الإعلان؟ */
    fun isDue(state: AdBreakState): Boolean = untilBreak(state) == 0

    /** تسجيل أمر: يُحتسب فقط إن لم يحن الإعلان بعد. */
    fun onCommand(state: AdBreakState): Pair<AdBreakState, CommandResult> {
        if (isDue(state)) return state to CommandResult.BreakDue
        val next = AdBreakState(commandsSinceBreak = state.commandsSinceBreak.coerceAtLeast(0) + 1)
        return next to CommandResult.Allowed(untilBreak(next))
    }

    /** انتهت الاستراحة: يبدأ العد من الصفر. لا أثر لها إن لم يحن الإعلان (شاشة فُتحت مرتين مثلًا). */
    fun complete(state: AdBreakState): AdBreakState = if (isDue(state)) AdBreakState() else state

    /** هل الإعلانات مسموحة في هذه الجلسة؟ */
    fun adsAllowed(sessionCount: Int): Boolean = sessionCount >= FIRST_AD_SESSION
}
