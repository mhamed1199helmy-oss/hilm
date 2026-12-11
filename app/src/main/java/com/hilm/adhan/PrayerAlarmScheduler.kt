package com.hilm.adhan

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.util.Calendar
import java.util.TimeZone

/**
 * One exact alarm per prayer. Each alarm is re-armed for the following day when it fires
 * (see AlarmReceiver) and all of them are re-armed on boot, time change and city change.
 */
object PrayerAlarmScheduler {
    private const val REQ_BASE = 4100
    const val ACTION_ALARM = "com.hilm.adhan.PRAYER_ALARM"

    fun requestCode(key: String): Int {
        val i = PrayerEngine.PRAYER_KEYS.indexOf(key)
        return REQ_BASE + if (i < 0) 0 else i
    }

    fun canScheduleExact(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        return am.canScheduleExactAlarms()
    }

    private fun pending(ctx: Context, key: String): PendingIntent {
        val i = Intent(ctx, AlarmReceiver::class.java)
            .setAction(ACTION_ALARM)
            .putExtra("prayer", key)
        return PendingIntent.getBroadcast(
            ctx,
            requestCode(key),
            i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** Wall-clock time of the next occurrence of this prayer, today or tomorrow. */
    fun nextTriggerMillis(ctx: Context, key: String, from: Long): Long? {
        val lat = Prefs.lat(ctx)
        val lon = Prefs.lon(ctx)
        for (addDay in 0..2) {
            val base = Calendar.getInstance()
            base.timeInMillis = from
            base.add(Calendar.DAY_OF_YEAR, addDay)
            val y = base.get(Calendar.YEAR)
            val m = base.get(Calendar.MONTH) + 1
            val d = base.get(Calendar.DAY_OF_MONTH)
            val offset = TimeZone.getDefault().getOffset(base.timeInMillis).toDouble() / 3600000.0
            val minutes = PrayerEngine.times(lat, lon, y, m, d, offset).byKey(key)
            val target = Calendar.getInstance()
            target.set(y, m - 1, d, minutes / 60, minutes % 60, 0)
            target.set(Calendar.MILLISECOND, 0)
            val at = target.timeInMillis
            if (at > from + 5000L) return at
        }
        return null
    }

    fun schedule(ctx: Context, key: String) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = pending(ctx, key)
        am.cancel(pi)
        if (!Prefs.enabled(ctx, key)) return
        val at = nextTriggerMillis(ctx, key, System.currentTimeMillis()) ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            }
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    fun scheduleAll(ctx: Context) {
        for (key in PrayerEngine.PRAYER_KEYS) schedule(ctx, key)
    }

    fun cancelAll(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        for (key in PrayerEngine.PRAYER_KEYS) am.cancel(pending(ctx, key))
    }
}
