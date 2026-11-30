package app.focuser.system.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import androidx.compose.ui.graphics.toArgb
import app.focuser.LOG_TAG
import app.focuser.MainActivity
import app.focuser.R
import app.focuser.data.cycle.CycleState
import app.focuser.data.cycle.Phase
import app.focuser.domain.CycleNotifier
import app.focuser.domain.Feedback
import app.focuser.ui.theme.PhaseColors
import java.util.Locale

const val ONGOING_NOTIFICATION_ID = 2001

/** Real [CycleNotifier]: permanent countdown notification; the phase-end part is delegated to [PhaseEndNotification]. */
class OngoingNotification(private val context: Context, private val phaseEnd: PhaseEndNotification) : CycleNotifier {
    private val nm = context.getSystemService(NotificationManager::class.java)

    override fun showOngoing(state: CycleState) {
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            Log.d(LOG_TAG, "POST_NOTIFICATIONS missing, ongoing notification skipped")
            return
        }
        NotificationChannels.create(context)
        val paused = state.pausedRemainingMillis
        val builder = Notification.Builder(context, NotificationChannels.CYCLE_ONGOING)
            .setSmallIcon(R.drawable.ic_stat_focuser)
            .setContentTitle(context.getString(titleRes(state.phase)))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setColor(phaseColor(state.phase).toArgb())
            .setCategory(Notification.CATEGORY_PROGRESS)
            .setContentIntent(
                PendingIntent.getActivity(
                    context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
        if (paused != null) {
            builder.setShowWhen(false)
                .setContentText(context.getString(R.string.notif_paused_text, formatRemaining(paused)))
                .addAction(action(R.string.notif_action_resume, NotificationActionReceiver.ACTION_RESUME, 1))
        } else {
            builder.setWhen(state.phaseEndsAt)
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .addAction(action(R.string.notif_action_pause, NotificationActionReceiver.ACTION_PAUSE, 2))
        }
        builder.addAction(action(R.string.notif_action_reset, NotificationActionReceiver.ACTION_RESET, 3))
        nm.notify(ONGOING_NOTIFICATION_ID, builder.build())
    }

    override fun clearOngoing() = nm.cancel(ONGOING_NOTIFICATION_ID)

    override fun showPhaseEnd(feedback: Feedback, blockId: Long?) = phaseEnd.show(feedback, blockId)
    override fun clearPhaseEnd() = phaseEnd.clear()

    private fun action(label: Int, action: String, requestCode: Int): Notification.Action {
        val intent = Intent(context, NotificationActionReceiver::class.java).setAction(action)
        val pi = PendingIntent.getBroadcast(context, requestCode, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return Notification.Action.Builder(null, context.getString(label), pi).build()
    }

    private fun titleRes(phase: Phase) = when (phase) {
        Phase.BREAK -> R.string.notif_title_break
        Phase.LONG_BREAK -> R.string.notif_title_long_break
        else -> R.string.notif_title_focus
    }

    private fun formatRemaining(millis: Long): String {
        val total = (millis.coerceAtLeast(0) + 999) / 1000
        return String.format(Locale.getDefault(), "%02d:%02d", total / 60, total % 60)
    }
}
