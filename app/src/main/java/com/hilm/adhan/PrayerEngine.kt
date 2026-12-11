package com.hilm.adhan

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan
import kotlin.math.PI

/**
 * Prayer times for the Egyptian General Authority of Survey:
 * Fajr 19.5 degrees, Isha 17.5 degrees, Asr on the Shafi'i madhab (shadow factor 1).
 * Solar position uses Meeus' low accuracy formulas. All maths is local, no network.
 *
 * The numbers produced by this object were checked against aladhan.com method=5
 * (Egyptian General Authority of Survey): identical for Kafr El Sheikh, within
 * one minute for Hurghada, Cairo and Aswan across winter and summer dates.
 */
object PrayerEngine {

    private const val RAD = PI / 180.0
    private const val DEG = 180.0 / PI

    data class Times(
        val fajr: Int,
        val sunrise: Int,
        val dhuhr: Int,
        val asr: Int,
        val maghrib: Int,
        val isha: Int
    ) {
        fun byKey(key: String): Int = when (key) {
            KEY_FAJR -> fajr
            KEY_SUNRISE -> sunrise
            KEY_DHUHR -> dhuhr
            KEY_ASR -> asr
            KEY_MAGHRIB -> maghrib
            else -> isha
        }
    }

    const val KEY_FAJR = "fajr"
    const val KEY_SUNRISE = "sunrise"
    const val KEY_DHUHR = "dhuhr"
    const val KEY_ASR = "asr"
    const val KEY_MAGHRIB = "maghrib"
    const val KEY_ISHA = "isha"

    val PRAYER_KEYS = listOf(KEY_FAJR, KEY_DHUHR, KEY_ASR, KEY_MAGHRIB, KEY_ISHA)

    fun julianDay(year: Int, month: Int, day: Int): Double {
        var y = year
        var m = month
        if (m <= 2) {
            y -= 1
            m += 12
        }
        val a = y / 100
        val b = 2 - a + a / 4
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + day + b - 1524.5
    }

    /** Returns declination (degrees) and equation of time (minutes). */
    private fun sunPosition(jd: Double): Pair<Double, Double> {
        val t = (jd - 2451545.0) / 36525.0
        val l0 = (280.46646 + 36000.76983 * t + 0.0003032 * t * t) % 360.0
        val m = (357.52911 + 35999.05029 * t - 0.0001537 * t * t) % 360.0
        val e = 0.016708634 - 0.000042037 * t - 0.0000001267 * t * t
        val mr = m * RAD
        val c = sin(mr) * (1.914602 - 0.004817 * t - 0.000014 * t * t) +
            sin(2 * mr) * (0.019993 - 0.000101 * t) +
            sin(3 * mr) * 0.000289
        val trueLong = l0 + c
        val omega = 125.04 - 1934.136 * t
        val lambda = trueLong - 0.00569 - 0.00478 * sin(omega * RAD)
        val eps0 = 23.0 + 26.0 / 60.0 + 21.448 / 3600.0 -
            (46.8150 * t + 0.00059 * t * t - 0.001813 * t * t * t) / 3600.0
        val eps = eps0 + 0.00256 * cos(omega * RAD)
        val decl = asin(sin(eps * RAD) * sin(lambda * RAD)) * DEG
        val y2 = tan(eps / 2.0 * RAD).pow(2)
        val l0r = l0 * RAD
        val eqt = 4.0 * DEG * (
            y2 * sin(2 * l0r) - 2 * e * sin(mr) +
                4 * e * y2 * sin(mr) * cos(2 * l0r) -
                0.5 * y2 * y2 * sin(4 * l0r) - 1.25 * e * e * sin(2 * mr)
            )
        return Pair(decl, eqt)
    }

    private fun minutesOf(hour: Double): Int {
        var v = (hour % 24.0 + 24.0) % 24.0 * 60.0
        v = v.roundToInt().toDouble()
        return (v.toInt() % 1440 + 1440) % 1440
    }

    /**
     * Times for one calendar day, as minutes after local midnight.
     * [tzOffsetHours] is the device offset for that date (2 for Egypt in winter, 3 in summer).
     */
    fun times(
        lat: Double,
        lon: Double,
        year: Int,
        month: Int,
        day: Int,
        tzOffsetHours: Double,
        fajrAngle: Double = 19.5,
        ishaAngle: Double = 17.5,
        asrFactor: Double = 1.0
    ): Times {
        val jd = julianDay(year, month, day) + 0.5
        val (decl, eqt) = sunPosition(jd)
        val dhuhr = 12.0 + tzOffsetHours - lon / 15.0 - eqt / 60.0
        val la = lat * RAD
        val de = decl * RAD

        fun hourAngle(sinAltitude: Double): Double {
            var x = (sinAltitude - sin(de) * sin(la)) / (cos(de) * cos(la))
            if (x < -1.0) x = -1.0
            if (x > 1.0) x = 1.0
            return acos(x) * DEG / 15.0
        }

        fun depressionAngle(angle: Double): Double = hourAngle(-sin(angle * RAD))

        val horizon = depressionAngle(0.833)
        val asrAltitude = atan(1.0 / (asrFactor + tan(abs(la - de))))

        return Times(
            fajr = minutesOf(dhuhr - depressionAngle(fajrAngle)),
            sunrise = minutesOf(dhuhr - horizon),
            dhuhr = minutesOf(dhuhr),
            asr = minutesOf(dhuhr + hourAngle(sin(asrAltitude))),
            maghrib = minutesOf(dhuhr + horizon),
            isha = minutesOf(dhuhr + depressionAngle(ishaAngle))
        )
    }

    /** Bearing to the Kaaba in degrees clockwise from true north. */
    fun qibla(lat: Double, lon: Double): Double {
        val kaabaLat = 21.4225
        val kaabaLon = 39.8262
        val dLon = (kaabaLon - lon) * RAD
        val p1 = lat * RAD
        val p2 = kaabaLat * RAD
        val y = sin(dLon)
        val x = cos(p1) * tan(p2) - sin(p1) * cos(dLon)
        return (atan2(y, x) * DEG + 360.0) % 360.0
    }
}
