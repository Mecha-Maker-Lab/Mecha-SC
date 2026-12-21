// قيم وحدود واضحة في سياقها
@file:Suppress("ComplexCondition", "CyclomaticComplexMethod", "MagicNumber")

package com.mmlab.supercontroller.core.domain.automation

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/** حالة الهاتف لحظة التقييم (لفحص الشروط). */
data class PhoneContext(val now: ZonedDateTime, val batteryPercent: Int, val connectedDevices: Set<String> = emptySet(), val currentModeId: String? = null)

/** الإيقاف المؤقت العام: لساعة (حتى وقت محدد) أو حتى الاستئناف. */
data class PauseState(val untilUtcMs: Long? = null, val indefinite: Boolean = false) {
    fun isPaused(nowUtcMs: Long): Boolean = indefinite || (untilUtcMs != null && nowUtcMs < untilUtcMs)

    companion object {
        const val ONE_HOUR_MS = 60 * 60 * 1000L
        fun forOneHour(nowUtcMs: Long) = PauseState(untilUtcMs = nowUtcMs + ONE_HOUR_MS)
        val Indefinite = PauseState(indefinite = true)
        val None = PauseState()
    }
}

/** قرار التقييم: تشغيل، أو تخطٍّ بسبب محدد (لا يُسجَّل التخطي إن لم يطابق المُشغِّل أصلًا). */
sealed interface Verdict {
    data object Run : Verdict
    data class Skip(val reason: RunReason) : Verdict
    data object NoMatch : Verdict
}

/** تقييم الأتمتة مقابل حدث (منطق خالص، بلا Android). */
object AutomationRules {
    fun evaluate(automation: Automation, event: TriggerEvent, context: PhoneContext, pause: PauseState, lastSuccessAtUtcMs: Long?): Verdict {
        if (!TriggerMatcher.matches(automation.id, automation.trigger, event)) return Verdict.NoMatch
        val nowMs = context.now.toInstant().toEpochMilli()
        // ترتيب الفحوص مقصود: الأرخص أولًا، والسبب الأوضح للمستخدم
        return when {
            !automation.enabled -> Verdict.Skip(RunReason.DISABLED)
            pause.isPaused(nowMs) -> Verdict.Skip(RunReason.PAUSED)
            inCooldown(automation, lastSuccessAtUtcMs, nowMs) -> Verdict.Skip(RunReason.COOLDOWN)
            ranToday(automation, lastSuccessAtUtcMs, context.now) -> Verdict.Skip(RunReason.ALREADY_RAN_TODAY)
            !automation.conditions.all { conditionHolds(it, context) } -> Verdict.Skip(RunReason.CONDITIONS_NOT_MET)
            else -> Verdict.Run
        }
    }

    private fun inCooldown(a: Automation, last: Long?, nowMs: Long): Boolean =
        a.cooldownMinutes > 0 && last != null && nowMs - last < a.cooldownMinutes * 60_000L

    /** «مرة في اليوم» بحسب اليوم في المنطقة الزمنية الحالية للجهاز. */
    private fun ranToday(a: Automation, last: Long?, now: ZonedDateTime): Boolean =
        a.oncePerDay && last != null && Instant.ofEpochMilli(last).atZone(now.zone).toLocalDate() == now.toLocalDate()

    fun conditionHolds(c: Condition, ctx: PhoneContext): Boolean = when (c) {
        is Condition.TimeWindow -> inWindow(ctx.now.hour * 60 + ctx.now.minute, c.startMinute, c.endMinute)
        is Condition.Weekdays -> ctx.now.dayOfWeek in c.days
        is Condition.BatteryRange -> ctx.batteryPercent in c.min..c.max
        is Condition.ConnectedDevice -> ctx.connectedDevices.any { it.equals(c.address, ignoreCase = true) }
        is Condition.CurrentMode -> ctx.currentModeId == c.modeId
    }

    /** النافذة [start, end) بالدقائق، وتعبر منتصف الليل إن كانت البداية بعد النهاية. */
    fun inWindow(minute: Int, start: Int, end: Int): Boolean = if (start <= end) minute in start until end else minute >= start || minute < end
}

/** حدود السجل والتحقق من المدخلات. */
object AutomationLimits {
    const val HISTORY_DAYS = 30L
    const val MAX_NAME = 40
    const val MAX_ACTIONS = 20
    const val MAX_DELAY_SECONDS = 60 * 60
    const val MAX_COOLDOWN_MINUTES = 24 * 60
    const val MAX_TEXT = 500
    const val FREE_SLOTS = 5

    /** آخر لحظة يُحتفظ بسجلها (أقدم منها يُحذف). */
    fun historyCutoff(nowUtcMs: Long): Long = nowUtcMs - HISTORY_DAYS * 24 * 60 * 60 * 1000L

    /** تحقق قبل الحفظ (طبقة المجال). يُرجع قائمة المشاكل؛ فارغة = صالح. */
    fun validate(a: Automation): List<String> = buildList {
        if (a.name.isBlank()) add("name_blank")
        if (a.name.length > MAX_NAME) add("name_too_long")
        if (a.actions.isEmpty()) add("no_actions")
        if (a.actions.size > MAX_ACTIONS) add("too_many_actions")
        if (a.actions.any { it.delaySeconds !in 0..MAX_DELAY_SECONDS }) add("bad_delay")
        if (a.cooldownMinutes !in 0..MAX_COOLDOWN_MINUTES) add("bad_cooldown")
        val t = a.trigger
        if (t is Trigger.TimeOfDay && (t.hour !in 0..23 || t.minute !in 0..59 || t.days.isEmpty())) add("bad_time")
        if (t is Trigger.Battery && t.percent !in 1..99) add("bad_battery")
        if (t is Trigger.Countdown && t.minutes !in 1..(24 * 60)) add("bad_countdown")
        if (t is Trigger.Sun && t.offsetMinutes !in -180..180) add("bad_offset")
        a.actions.forEach { step ->
            when (val act = step.action) {
                is Action.Webhook -> if (UrlPolicy.check(act.url) !is UrlPolicy.Result.Allowed) add("bad_url")
                is Action.SetVolume -> if (act.percent !in 0..100) add("bad_volume")
                is Action.Vibrate -> if (act.millis !in 1..5000) add("bad_vibrate")
                is Action.Speak -> if (act.text.length > MAX_TEXT) add("text_too_long")
                is Action.ShowNotification -> if (act.title.length > MAX_TEXT || act.text.length > MAX_TEXT) add("text_too_long")
                is Action.CopyText -> if (act.text.length > MAX_TEXT) add("text_too_long")
                else -> Unit
            }
        }
        a.conditions.forEach { c ->
            if (c is Condition.BatteryRange && (c.min !in 0..100 || c.max !in 0..100 || c.min > c.max)) add("bad_battery_range")
            if (c is Condition.TimeWindow && (c.startMinute !in 0 until 1440 || c.endMinute !in 0 until 1440)) add("bad_window")
            if (c is Condition.Weekdays && c.days.isEmpty()) add("bad_weekdays")
        }
    }
}

/** المنطقة الزمنية الحالية: مصدر قابل للحقن حتى نختبر تغيّرها. */
fun interface ZoneSource {
    fun zone(): ZoneId
}
