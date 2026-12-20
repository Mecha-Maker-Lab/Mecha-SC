package com.mmlab.supercontroller.designsystem.format

import android.icu.util.IslamicCalendar
import android.icu.util.ULocale
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DecimalStyle
import java.util.Locale

/**
 * التواريخ: ميلادي وهجري (أم القرى) معًا، بأرقام لاتينية دائمًا، وبتوقيت الجهاز.
 * أسماء الأشهر الميلادية بالعربية: يناير، فبراير، مارس...
 */
object Dates {
    fun gregorian(millis: Long, locale: Locale, zone: ZoneId = ZoneId.systemDefault()): String {
        val formatter = DateTimeFormatter.ofPattern("d MMMM yyyy", locale).withDecimalStyle(DecimalStyle.STANDARD)
        return Instant.ofEpochMilli(millis).atZone(zone).format(formatter)
    }

    fun hijri(millis: Long, locale: Locale, zone: ZoneId = ZoneId.systemDefault()): String {
        val uLocale = ULocale("${locale.language}@calendar=islamic-umalqura;numbers=latn")
        val cal = IslamicCalendar(android.icu.util.TimeZone.getTimeZone(zone.id), uLocale).apply {
            calculationType = IslamicCalendar.CalculationType.ISLAMIC_UMALQURA
            timeInMillis = millis
        }
        val fmt = android.icu.text.SimpleDateFormat("d MMMM y", uLocale)
        fmt.calendar = cal
        val text = fmt.format(cal.time)
        return if (locale.language == "ar") "$text هـ" else "$text AH"
    }

    /** "12 يناير 2027 · 3 رجب 1448 هـ" */
    fun both(millis: Long, locale: Locale, zone: ZoneId = ZoneId.systemDefault()): String =
        "${gregorian(millis, locale, zone)} · ${hijri(millis, locale, zone)}"
}
