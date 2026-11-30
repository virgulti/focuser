package app.focuser.system.alert

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.VibratorManager
import android.util.Log
import app.focuser.FocuserApp
import app.focuser.LOG_TAG
import app.focuser.R
import app.focuser.data.cycle.Phase
import app.focuser.data.settings.AppSettings
import app.focuser.data.settings.RingMode
import app.focuser.domain.AlertLauncher
import app.focuser.domain.Feedback
import app.focuser.system.notifications.NotificationActionReceiver
import app.focuser.system.notifications.NotificationChannels
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

const val ALERT_NOTIFICATION_ID = 2003

/** Real [AlertLauncher]: starts/stops [AlertService]. The full-screen screen is AlertActivity, shown by the phase-end notification. */
class ServiceAlertLauncher(private val context: Context) : AlertLauncher {
    override fun launch(feedback: Feedback) {
        val intent = Intent(context, AlertService::class.java).putExtra(AlertService.EXTRA_NEW_PHASE, feedback.newPhase.name)
        try {
            context.startForegroundService(intent)
        } catch (e: Exception) {
            Log.e(LOG_TAG, "cannot start AlertService", e)
        }
    }

    override fun stop() {
        context.stopService(Intent(context, AlertService::class.java))
    }
}

/** Plays the end-of-phase sound and vibration, then stops itself (doc-2 section 8). */
class AlertService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var player: MediaPlayer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var generation = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(ALERT_NOTIFICATION_ID, buildNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        val newPhase = intent?.getStringExtra(EXTRA_NEW_PHASE)?.let { runCatching { Phase.valueOf(it) }.getOrNull() } ?: Phase.IDLE
        releaseAll()
        val gen = ++generation
        acquireWakeLock()
        scope.launch {
            val container = (applicationContext as FocuserApp).container
            val settings = container.settingsRepository.current()
            if (gen == generation) play(settings, newPhase, gen)
        }
        return START_NOT_STICKY
    }

    private fun play(settings: AppSettings, newPhase: Phase, gen: Int) {
        val am = getSystemService(AudioManager::class.java)
        val ringer = when (am.ringerMode) {
            AudioManager.RINGER_MODE_NORMAL -> RingerMode.NORMAL
            AudioManager.RINGER_MODE_VIBRATE -> RingerMode.VIBRATE
            else -> RingerMode.SILENT
        }
        var durationMillis = 0L
        val sound = shouldPlaySound(settings, ringer)
        val vibrate = shouldVibrate(settings)
        Log.d(LOG_TAG, "alert: newPhase=$newPhase sound=$sound vibrate=$vibrate ringer=$ringer ring=${settings.ringMode}")
        if (sound && startSound(settings)) durationMillis = soundDurationMillis(settings.ringMode)
        if (vibrate) {
            val pattern = vibrationPattern(settings.vibrationPattern, newPhase)
            startVibration(pattern)
            durationMillis = maxOf(durationMillis, pattern.sum())
        }
        handler.postDelayed({ if (gen == generation) finish() }, durationMillis + 100)
    }

    private fun startSound(settings: AppSettings): Boolean {
        val candidates = listOfNotNull(
            settings.soundUri?.let { Uri.parse(it) },
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
        )
        for (uri in candidates) {
            val mp = MediaPlayer()
            try {
                mp.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                mp.setDataSource(this, uri)
                mp.isLooping = settings.ringMode == RingMode.UNTIL_STOPPED
                mp.prepare()
                mp.start()
                player = mp
                Log.d(LOG_TAG, "alert: playing $uri")
                return true
            } catch (e: Exception) {
                Log.w(LOG_TAG, "alert: sound $uri unusable, trying fallback", e)
                mp.release()
            }
        }
        return false
    }

    private fun startVibration(pattern: LongArray) {
        val vibrator = getSystemService(VibratorManager::class.java).defaultVibrator
        vibrator.vibrate(
            VibrationEffect.createWaveform(pattern, -1),
            VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM),
        )
    }

    private fun acquireWakeLock() {
        val pm = getSystemService(PowerManager::class.java)
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "focuser:alert").apply {
            setReferenceCounted(false)
            acquire(ALERT_WAKE_LOCK_MILLIS)
        }
    }

    private fun finish() {
        Log.d(LOG_TAG, "alert: finished")
        stopSelf()
    }

    private fun releaseAll() {
        handler.removeCallbacksAndMessages(null)
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
        runCatching { getSystemService(VibratorManager::class.java).defaultVibrator.cancel() }
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    override fun onDestroy() {
        generation++
        releaseAll()
        scope.cancel()
        Log.d(LOG_TAG, "alert: stopped")
        super.onDestroy()
    }

    private fun buildNotification(): Notification {
        NotificationChannels.create(this)
        val stop = PendingIntent.getBroadcast(
            this, 4,
            Intent(this, NotificationActionReceiver::class.java).setAction(NotificationActionReceiver.ACTION_STOP_ALERT),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return Notification.Builder(this, NotificationChannels.ALERT_SERVICE)
            .setSmallIcon(R.drawable.ic_stat_focuser)
            .setContentTitle(getString(R.string.alert_notif_title))
            .setCategory(Notification.CATEGORY_ALARM)
            .setOnlyAlertOnce(true)
            .addAction(Notification.Action.Builder(null, getString(R.string.notif_action_stop), stop).build())
            .build()
    }

    companion object {
        const val EXTRA_NEW_PHASE = "newPhase"
    }
}
