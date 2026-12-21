package com.mmlab.supercontroller.core.domain

import com.google.common.truth.Truth.assertThat
import com.mmlab.supercontroller.core.domain.automation.Cities
import com.mmlab.supercontroller.core.domain.automation.Scheduler
import com.mmlab.supercontroller.core.domain.automation.SunCalculator
import com.mmlab.supercontroller.core.domain.automation.SunEventType
import com.mmlab.supercontroller.core.domain.automation.Trigger
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Test

class SchedulerTest {
    private val riyadh = ZoneId.of("Asia/Riyadh")
    private fun at(ms: Long, zone: ZoneId) = Instant.ofEpochMilli(ms).atZone(zone)

    @Test fun nextTimeTodayOrTomorrow() {
        val now = ZonedDateTime.of(2026, 12, 20, 6, 0, 0, 0, riyadh)
        assertThat(at(Scheduler.nextFire(Trigger.TimeOfDay(7, 0), now)!!, riyadh).toLocalDateTime().toString()).isEqualTo("2026-12-20T07:00")
        assertThat(at(Scheduler.nextFire(Trigger.TimeOfDay(5, 0), now)!!, riyadh).toLocalDateTime().toString()).isEqualTo("2026-12-21T05:00")
        // الوقت نفسه الآن ⇒ اليوم التالي (لا تشغيل مزدوج)
        assertThat(at(Scheduler.nextFire(Trigger.TimeOfDay(6, 0), now)!!, riyadh).toLocalDate().toString()).isEqualTo("2026-12-21")
    }

    @Test fun respectsWeekdays() {
        val now = ZonedDateTime.of(2026, 12, 20, 6, 0, 0, 0, riyadh) // الأحد
        val fire = at(Scheduler.nextFire(Trigger.TimeOfDay(7, 0, setOf(DayOfWeek.WEDNESDAY)), now)!!, riyadh)
        assertThat(fire.dayOfWeek).isEqualTo(DayOfWeek.WEDNESDAY)
    }

    /** §3.20: إعادة التسجيل بعد تغيّر المنطقة الزمنية تتبع الوقت المحلي الجديد. */
    @Test fun timeZoneChangeRecomputesInNewLocalTime() {
        val instant = ZonedDateTime.of(2026, 12, 20, 6, 0, 0, 0, riyadh).toInstant()
        val inRiyadh = Scheduler.nextFire(Trigger.TimeOfDay(7, 0), instant.atZone(riyadh))!!
        val london = ZoneId.of("Europe/London")
        val inLondon = Scheduler.nextFire(Trigger.TimeOfDay(7, 0), instant.atZone(london))!!
        assertThat(at(inLondon, london).toLocalTime().toString()).isEqualTo("07:00")
        assertThat(inLondon - inRiyadh).isEqualTo(3 * 3600_000L)
    }

    @Test fun dstGapMovesForward() {
        val ny = ZoneId.of("America/New_York")
        val now = ZonedDateTime.of(2026, 3, 8, 1, 0, 0, 0, ny)
        val fire = at(Scheduler.nextFire(Trigger.TimeOfDay(2, 30), now)!!, ny)
        assertThat(fire.toLocalDate().toString()).isEqualTo("2026-03-08")
        assertThat(fire.hour).isEqualTo(3)
    }

    @Test fun countdownAndNonTimeTriggers() {
        val now = ZonedDateTime.now(riyadh)
        assertThat(Scheduler.nextFire(Trigger.Countdown(10), now, countdownStartUtcMs = 1000)).isEqualTo(1000 + 600_000)
        assertThat(Scheduler.nextFire(Trigger.Countdown(10), now)).isNull()
        assertThat(Scheduler.nextFire(Trigger.Charging(true), now)).isNull()
        assertThat(Scheduler.nextFire(Trigger.Sun(SunEventType.SUNSET, "nowhere"), now)).isNull()
    }

    @Test fun sunriseAndSunsetAreRealistic() {
        val city = Cities.byId("riyadh")!!
        val day = LocalDate.of(2026, 6, 21)
        val rise = SunCalculator.time(SunEventType.SUNRISE, city, day, riyadh)!!
        val set = SunCalculator.time(SunEventType.SUNSET, city, day, riyadh)!!
        // الرياض في الانقلاب الصيفي: الشروق نحو 05:04 والغروب نحو 18:44
        assertThat(rise.hour * 60 + rise.minute).isIn(295..315)
        assertThat(set.hour * 60 + set.minute).isIn(1115..1135)
        assertThat(rise.toLocalDate()).isEqualTo(day)
        // طوكيو ونيويورك: التاريخ المحلي صحيح رغم فرق UTC
        val tokyo = Cities.byId("tokyo")!!
        assertThat(SunCalculator.time(SunEventType.SUNRISE, tokyo, day, ZoneId.of(tokyo.zone))!!.toLocalDate()).isEqualTo(day)
        val nyc = Cities.byId("new_york")!!
        assertThat(SunCalculator.time(SunEventType.SUNSET, nyc, day, ZoneId.of(nyc.zone))!!.toLocalDate()).isEqualTo(day)
    }

    @Test fun nextSunFireWithOffset() {
        val now = ZonedDateTime.of(2026, 6, 21, 12, 0, 0, 0, riyadh)
        val fire = at(Scheduler.nextFire(Trigger.Sun(SunEventType.SUNSET, "riyadh", offsetMinutes = -30), now)!!, riyadh)
        assertThat(fire.toLocalDate()).isEqualTo(now.toLocalDate())
        assertThat(fire.hour).isEqualTo(18)
        val after = ZonedDateTime.of(2026, 6, 21, 23, 0, 0, 0, riyadh)
        assertThat(at(Scheduler.nextFire(Trigger.Sun(SunEventType.SUNRISE, "riyadh"), after)!!, riyadh).toLocalDate().toString()).isEqualTo("2026-06-22")
    }

    @Test fun polarDayHasNoSunset() {
        val polar = com.mmlab.supercontroller.core.domain.automation.City("x", 78.0, 15.0, "UTC")
        assertThat(SunCalculator.time(SunEventType.SUNSET, polar, LocalDate.of(2026, 6, 21), ZoneId.of("UTC"))).isNull()
    }
}
