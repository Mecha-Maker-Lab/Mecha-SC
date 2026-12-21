// ثوابت معادلات موقع الشمس الفلكية
@file:Suppress("MagicNumber")

package com.mmlab.supercontroller.core.domain.automation

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

/** مدينة مختارة يدويًا (بلا إذن موقع): الإحداثيات والمنطقة الزمنية. */
data class City(val id: String, val latitude: Double, val longitude: Double, val zone: String)

/** قائمة مدن ثابتة للشروق والغروب. الاسم الظاهر مترجم في الواجهة بالمعرّف. */
object Cities {
    val all: List<City> = listOf(
        City("riyadh", 24.7136, 46.6753, "Asia/Riyadh"),
        City("jeddah", 21.4858, 39.1925, "Asia/Riyadh"),
        City("makkah", 21.3891, 39.8579, "Asia/Riyadh"),
        City("madinah", 24.5247, 39.5692, "Asia/Riyadh"),
        City("dammam", 26.4207, 50.0888, "Asia/Riyadh"),
        City("abha", 18.2465, 42.5117, "Asia/Riyadh"),
        City("tabuk", 28.3838, 36.5550, "Asia/Riyadh"),
        City("dubai", 25.2048, 55.2708, "Asia/Dubai"),
        City("abu_dhabi", 24.4539, 54.3773, "Asia/Dubai"),
        City("doha", 25.2854, 51.5310, "Asia/Qatar"),
        City("kuwait", 29.3759, 47.9774, "Asia/Kuwait"),
        City("manama", 26.2285, 50.5860, "Asia/Bahrain"),
        City("muscat", 23.5880, 58.3829, "Asia/Muscat"),
        City("cairo", 30.0444, 31.2357, "Africa/Cairo"),
        City("amman", 31.9454, 35.9284, "Asia/Amman"),
        City("baghdad", 33.3152, 44.3661, "Asia/Baghdad"),
        City("casablanca", 33.5731, -7.5898, "Africa/Casablanca"),
        City("istanbul", 41.0082, 28.9784, "Europe/Istanbul"),
        City("karachi", 24.8607, 67.0011, "Asia/Karachi"),
        City("jakarta", -6.2088, 106.8456, "Asia/Jakarta"),
        City("london", 51.5074, -0.1278, "Europe/London"),
        City("paris", 48.8566, 2.3522, "Europe/Paris"),
        City("madrid", 40.4168, -3.7038, "Europe/Madrid"),
        City("sao_paulo", -23.5505, -46.6333, "America/Sao_Paulo"),
        City("new_york", 40.7128, -74.0060, "America/New_York"),
        City("beijing", 39.9042, 116.4074, "Asia/Shanghai"),
        City("tokyo", 35.6762, 139.6503, "Asia/Tokyo"),
    )

    fun byId(id: String): City? = all.firstOrNull { it.id == id }
}

/**
 * حساب الشروق والغروب (خوارزمية NOAA المبسّطة، دقة دقيقة تقريبًا).
 * يُرجع null في الأيام القطبية بلا شروق أو غروب.
 */
object SunCalculator {
    private const val ZENITH = 90.833

    fun time(type: SunEventType, city: City, date: LocalDate, zone: ZoneId): ZonedDateTime? {
        val n = date.dayOfYear
        val lngHour = city.longitude / 15.0
        val t = n + ((if (type == SunEventType.SUNRISE) 6.0 else 18.0) - lngHour) / 24.0
        val m = 0.9856 * t - 3.289
        var l = m + 1.916 * sin(rad(m)) + 0.020 * sin(rad(2 * m)) + 282.634
        l = norm(l, 360.0)
        var ra = deg(kotlin.math.atan(0.91764 * tan(rad(l))))
        ra = norm(ra, 360.0)
        ra += floor(l / 90.0) * 90.0 - floor(ra / 90.0) * 90.0
        ra /= 15.0
        val sinDec = 0.39782 * sin(rad(l))
        val cosDec = cos(asin(sinDec))
        val cosH = (cos(rad(ZENITH)) - sinDec * sin(rad(city.latitude))) / (cosDec * cos(rad(city.latitude)))
        if (cosH > 1 || cosH < -1) return null
        val h = (if (type == SunEventType.SUNRISE) 360 - deg(acos(cosH)) else deg(acos(cosH))) / 15.0
        val localMean = h + ra - 0.06571 * t - 6.622
        val utcHours = norm(localMean - lngHour, 24.0)
        val seconds = (utcHours * 3600).toLong()
        return date.atStartOfDay(ZoneId.of("UTC")).plusSeconds(seconds).withZoneSameInstant(zone)
            // التاريخ المحلي قد يختلف عن تاريخ UTC: نثبّته على اليوم المطلوب محليًا
            .let { if (it.toLocalDate() != date) it.plusDays((date.toEpochDay() - it.toLocalDate().toEpochDay())) else it }
    }

    private fun rad(d: Double) = Math.toRadians(d)
    private fun deg(r: Double) = Math.toDegrees(r)
    private fun norm(v: Double, m: Double) = ((v % m) + m) % m
}
