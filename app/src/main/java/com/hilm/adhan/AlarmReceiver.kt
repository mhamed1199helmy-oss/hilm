package com.hilm.adhan

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val key = intent.getStringExtra("prayer") ?: PrayerEngine.KEY_DHUHR
        val svc = Intent(context, AdhanService::class.java)
            .setAction(AdhanService.ACTION_START)
            .putExtra("prayer", key)
        try {
            ContextCompat.startForegroundService(context, svc)
        } catch (e: Exception) {
            // Android 12+ can refuse a background foreground-service start. The alarm
            // notification from the next scheduling round still shows the time.
        }
        PrayerAlarmScheduler.scheduleAll(context)
    }
}
