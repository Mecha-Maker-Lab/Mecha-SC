// قيم وحدود واضحة في سياقها
@file:Suppress("LoopWithTooManyJumpStatements", "MagicNumber")

package com.mmlab.supercontroller.core.domain.automation

import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * حساب موعد التشغيل القادم لمُشغِّلات الوقت (تُسجَّل كمنبّهات). يُعاد الحساب بعد إعادة التشغيل،
 * وتحديث التطبيق، وتغيّر المنطقة الزمنية، فالموعد يتبع الوقت المحلي الجديد دائمًا.
 */
object Scheduler {
    /** أقصى عدد أيام نبحث فيها (أسبوع + هامش للأيام القطبية). */
    private const val SEARCH_DAYS = 14L

    /** الموعد القادم بعد [now] بالمللي ثانية UTC، أو null إن لم يكن مُشغِّل وقت أو لا موعد. */
    fun nextFire(trigger: Trigger, now: ZonedDateTime, countdownStartUtcMs: Long? = null): Long? = when (trigger) {
        is Trigger.TimeOfDay -> nextTime(trigger, now)
        is Trigger.Sun -> nextSun(trigger, now)
        is Trigger.Countdown -> countdownStartUtcMs?.let { it + trigger.minutes * 60_000L }
        else -> null
    }

    private fun nextTime(t: Trigger.TimeOfDay, now: ZonedDateTime): Long? {
        for (d in 0..SEARCH_DAYS) {
            val day = now.toLocalDate().plusDays(d)
            if (day.dayOfWeek !in t.days) continue
            // atZone يعالج فجوات التوقيت الصيفي بتقديم الوقت إلى أول لحظة صالحة
            val candidate = day.atTime(t.hour, t.minute).atZone(now.zone)
            if (candidate.isAfter(now)) return candidate.toInstant().toEpochMilli()
        }
        return null
    }

    private fun nextSun(t: Trigger.Sun, now: ZonedDateTime): Long? {
        val city = Cities.byId(t.cityId) ?: return null
        val zone = ZoneId.of(city.zone)
        for (d in -1..SEARCH_DAYS) {
            val day = now.withZoneSameInstant(zone).toLocalDate().plusDays(d)
            if (day.dayOfWeek !in t.days) continue
            val at = SunCalculator.time(t.type, city, day, zone)?.plusMinutes(t.offsetMinutes.toLong()) ?: continue
            if (at.isAfter(now)) return at.toInstant().toEpochMilli()
        }
        return null
    }
}
