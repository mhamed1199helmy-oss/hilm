package com.hilm.adhan

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

/**
 * Plays the adhan as a foreground service so it keeps going while the phone is locked,
 * and posts a high-importance notification with a full-screen intent.
 */
class AdhanService : Service() {

    companion object {
        const val ACTION_START = "com.hilm.adhan.action.START"
        const val ACTION_STOP = "com.hilm.adhan.action.STOP"
        const val ACTION_PREVIEW = "com.hilm.adhan.action.PREVIEW"
        const val ACTION_MUTE = "com.hilm.adhan.action.MUTE"

        private const val CHANNEL_ID = "adhan_channel"
        private const val NOTIF_ID = 42
        private const val MAX_PLAY_MS = 10 * 60 * 1000L
        private const val PREVIEW_MS = 20 * 1000L

        fun start(ctx: Context, prayerKey: String) {
            val i = Intent(ctx, AdhanService::class.java)
                .setAction(ACTION_START)
                .putExtra("prayer", prayerKey)
            try {
                ContextCompat.startForegroundService(ctx, i)
            } catch (e: Exception) {
            }
        }

        fun preview(ctx: Context) {
            val i = Intent(ctx, AdhanService::class.java).setAction(ACTION_PREVIEW)
            try {
                ContextCompat.startForegroundService(ctx, i)
            } catch (e: Exception) {
            }
        }

        /** Toggles the sound of the adhan that is playing right now. */
        fun mute(ctx: Context) {
            try {
                val i = Intent(ctx, AdhanService::class.java).setAction(ACTION_MUTE)
                ctx.startService(i)
            } catch (e: Exception) {
            }
        }

        fun stop(ctx: Context) {
            val i = Intent(ctx, AdhanService::class.java).setAction(ACTION_STOP)
            try {
                ctx.startService(i)
            } catch (e: Exception) {
            }
        }
    }

    private var player: MediaPlayer? = null
    private var muted = false
    private var ringtone: Ringtone? = null
    private var vibrator: Vibrator? = null
    private val handler = Handler(Looper.getMainLooper())
    private val stopRunnable = Runnable { stopEverything() }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopEverything()
                return START_NOT_STICKY
            }
            ACTION_MUTE -> {
                muted = !muted
                val v = if (muted) 0f else 1f
                try {
                    player?.setVolume(v, v)
                } catch (e: Exception) {
                }
                return START_NOT_STICKY
            }
            ACTION_PREVIEW -> {
                startForeground(NOTIF_ID, buildNotification(getString(R.string.preview_title), true))
                play(null)
                handler.postDelayed(stopRunnable, PREVIEW_MS)
                return START_NOT_STICKY
            }
            else -> {
                val key = intent?.getStringExtra("prayer") ?: PrayerEngine.KEY_DHUHR
                startForeground(NOTIF_ID, buildNotification(Today.prayerName(key), false))
                play(key)
                if (Prefs.vibrate(this)) vibratePattern()
                handler.postDelayed(stopRunnable, MAX_PLAY_MS)
                return START_NOT_STICKY
            }
        }
    }

    override fun onDestroy() {
        release()
        super.onDestroy()
    }

    private fun play(prayerKey: String?) {
        release()
        muted = false
        when (val voice = resolveVoice(prayerKey)) {
            "tone" -> playBundled(Prefs.VOICE_ANDREWLER)
            "custom" -> if (!playUri(parseUri(Prefs.customUri(this)))) playBundled(Prefs.VOICE_ANDREWLER)
            else -> playBundled(voice)
        }
    }

    /** This prayer's own voice if it has one, otherwise the app-wide choice. */
    private fun resolveVoice(prayerKey: String?): String =
        if (prayerKey == null) Prefs.muezzin(this) else Prefs.voiceFor(this, prayerKey)

    private fun parseUri(s: String): Uri? {
        if (s.isEmpty()) return null
        return try {
            Uri.parse(s)
        } catch (e: Exception) {
            null
        }
    }

    private fun playBundled(voice: String) {
        val res = if (voice == Prefs.VOICE_MEDINA) R.raw.voice_medina else R.raw.voice_andrewler
        try {
            val mp = MediaPlayer.create(this, res)
            if (mp == null) {
                playTone()
                return
            }
            mp.setAudioAttributes(alarmAttributes())
            mp.setOnCompletionListener { stopEverything() }
            mp.start()
            player = mp
        } catch (e: Exception) {
            playTone()
        }
    }

    private fun playUri(uri: Uri?): Boolean {
        if (uri == null) return false
        var mp: MediaPlayer? = null
        return try {
            mp = MediaPlayer()
            mp.setAudioAttributes(alarmAttributes())
            mp.setDataSource(this, uri)
            mp.setOnCompletionListener { stopEverything() }
            mp.prepare()
            mp.start()
            player = mp
            true
        } catch (e: Exception) {
            try {
                mp?.release()
            } catch (e2: Exception) {
            }
            false
        }
    }

    private fun playTone() {
        try {
            var uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            if (uri == null) uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            if (uri == null) uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val r = RingtoneManager.getRingtone(applicationContext, uri)
            if (r != null) {
                r.audioAttributes = alarmAttributes()
                r.play()
                ringtone = r
            }
        } catch (e: Exception) {
        }
    }

    private fun alarmAttributes(): AudioAttributes =
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

    private fun vibratePattern() {
        try {
            val v = ContextCompat.getSystemService(this, Vibrator::class.java)
            if (v == null) return
            vibrator = v
            val pattern = longArrayOf(0L, 900L, 800L, 900L, 800L, 900L)
            v.vibrate(VibrationEffect.createWaveform(pattern, 0))
        } catch (e: Exception) {
        }
    }

    private fun createChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        val ch = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.channel_name),
            NotificationManager.IMPORTANCE_HIGH
        )
        ch.description = getString(R.string.channel_desc)
        ch.lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        ch.setSound(null, null)
        ch.enableVibration(false)
        nm.createNotificationChannel(ch)
    }

    private fun buildNotification(title: String, preview: Boolean): Notification {
        val open = Intent(this, AdhanActivity::class.java)
            .putExtra("prayer", title)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val openPi = PendingIntent.getActivity(
            this, 1, open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = Intent(this, AdhanService::class.java).setAction(ACTION_STOP)
        val stopPi = PendingIntent.getService(
            this, 2, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_adhan)
            .setContentTitle(title)
            .setContentText(getString(R.string.notif_text))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .setAutoCancel(false)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openPi)
            .addAction(0, getString(R.string.stop), stopPi)
        if (!preview) builder.setFullScreenIntent(openPi, true)
        return builder.build()
    }

    private fun stopEverything() {
        release()
        try {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } catch (e: Exception) {
        }
        stopSelf()
    }

    private fun release() {
        handler.removeCallbacksAndMessages(null)
        try {
            player?.stop()
        } catch (e: Exception) {
        }
        try {
            player?.release()
        } catch (e: Exception) {
        }
        player = null
        try {
            ringtone?.stop()
        } catch (e: Exception) {
        }
        ringtone = null
        try {
            vibrator?.cancel()
        } catch (e: Exception) {
        }
        vibrator = null
    }
}
