package com.hilm.adhan

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Re-arms every alarm after a reboot, an app update, or a clock/timezone change. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        PrayerAlarmScheduler.scheduleAll(context)
    }
}
