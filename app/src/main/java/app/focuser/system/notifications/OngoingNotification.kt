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

/** Real [CycleNotifier]: permanent countdown notification. The phase-end part is TASK-12. */
class OngoingNotification(private val context: Context) : CycleNotifier {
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
            .setColor(phaseColor(state.phase))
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

    // TODO(TASK-12): real phase-end notification.
    override fun showPhaseEnd(feedback: Feedback, blockId: Long?) { Log.d(LOG_TAG, "showPhaseEnd $feedback block=$blockId (TASK-12)") }
    override fun clearPhaseEnd() { Log.d(LOG_TAG, "clearPhaseEnd (TASK-12)") }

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

    private fun phaseColor(phase: Phase) = when (phase) {
        Phase.FOCUS -> PhaseColors.Focus
        Phase.BREAK -> PhaseColors.Break
        Phase.LONG_BREAK -> PhaseColors.LongBreak
        Phase.IDLE -> PhaseColors.Idle
    }.toArgb()

    private fun formatRemaining(millis: Long): String {
        val total = (millis.coerceAtLeast(0) + 999) / 1000
        return String.format(Locale.getDefault(), "%02d:%02d", total / 60, total % 60)
    }
}
