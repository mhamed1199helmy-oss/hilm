package com.hilm.adhan

import android.content.Context
import java.util.Calendar
import java.util.TimeZone

/** Helpers for "today's" times, labels and countdowns. */
object Today {

    fun tzOffsetHours(): Double {
        val cal = Calendar.getInstance()
        return TimeZone.getDefault().getOffset(cal.timeInMillis).toDouble() / 3600000.0
    }

    fun times(ctx: Context): PrayerEngine.Times {
        val cal = Calendar.getInstance()
        return PrayerEngine.times(
            Prefs.lat(ctx),
            Prefs.lon(ctx),
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH),
            tzOffsetHours()
        )
    }

    fun hhmm(minutes: Int, hour24: Boolean): String {
        val h = (minutes / 60) % 24
        val m = minutes % 60
        val mm = if (m < 10) "0" + m else "" + m
        if (hour24) {
            val hh = if (h < 10) "0" + h else "" + h
            return hh + ":" + mm
        }
        val suffix = if (h < 12) "ص" else "م"
        var h12 = h % 12
        if (h12 == 0) h12 = 12
        return h12.toString() + ":" + mm + " " + suffix
    }

    fun prayerName(key: String): String = when (key) {
        PrayerEngine.KEY_FAJR -> "الفجر"
        PrayerEngine.KEY_SUNRISE -> "الشروق"
        PrayerEngine.KEY_DHUHR -> "الظهر"
        PrayerEngine.KEY_ASR -> "العصر"
        PrayerEngine.KEY_MAGHRIB -> "المغرب"
        PrayerEngine.KEY_ISHA -> "العشاء"
        else -> key
    }

    /** Milliseconds from now until the given minute of today. Negative when it has passed. */
    fun millisUntil(minutes: Int): Long {
        val cal = Calendar.getInstance()
        val target = Calendar.getInstance()
        target.set(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH),
            minutes / 60,
            minutes % 60,
            0
        )
        target.set(Calendar.MILLISECOND, 0)
        return target.timeInMillis - System.currentTimeMillis()
    }

    /** Next prayer still ahead today, or null after Isha. */
    fun nextPrayer(times: PrayerEngine.Times): String? {
        for (k in PrayerEngine.PRAYER_KEYS) {
            if (millisUntil(times.byKey(k)) > 0) return k
        }
        return null
    }

    fun countdown(ms: Long): String {
        if (ms <= 0) return "الآن"
        val total = ms / 1000
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) "$h ساعة و $m دقيقة" else "$m دقيقة و $s ثانية"
    }
}
