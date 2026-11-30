package app.focuser.system.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import app.focuser.R

object NotificationChannels {
    const val CYCLE_ONGOING = "cycle_ongoing"
    const val PHASE_END = "phase_end"

    /** Low-profile channel for the AlertService foreground notification (deviation noted in TASK-12). */
    const val ALERT_SERVICE = "alert_service"

    /** Idempotent: calling it again refreshes the localized channel names. */
    fun create(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CYCLE_ONGOING, context.getString(R.string.channel_ongoing_name), NotificationManager.IMPORTANCE_LOW).apply {
                setSound(null, null)
                enableVibration(false)
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(ALERT_SERVICE, context.getString(R.string.channel_alert_service_name), NotificationManager.IMPORTANCE_LOW).apply {
                setSound(null, null)
                enableVibration(false)
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(PHASE_END, context.getString(R.string.channel_phase_end_name), NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null)
                enableVibration(false)
            },
        )
    }
}
