package app.focuser.system.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import app.focuser.LOG_TAG
import app.focuser.R
import app.focuser.core.formatHhMm
import app.focuser.data.cycle.CycleState
import app.focuser.data.cycle.Phase
import app.focuser.data.db.TaskEntity
import app.focuser.data.settings.SettingsRepository
import app.focuser.domain.Feedback
import app.focuser.system.alert.AlertActivity
import app.focuser.ui.theme.PhaseColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

const val PHASE_END_NOTIFICATION_ID = 2002

/** Localized title of the phase that is starting (shared by the notification and AlertActivity). */
fun phaseEndTitleRes(newPhase: Phase): Int = when (newPhase) {
    Phase.FOCUS -> R.string.phase_end_focus
    Phase.BREAK -> R.string.phase_end_break
    Phase.LONG_BREAK -> R.string.phase_end_long_break
    Phase.IDLE -> R.string.phase_end_day_over
}

fun phaseColor(phase: Phase): Color = when (phase) {
    Phase.FOCUS -> PhaseColors.Focus
    Phase.BREAK -> PhaseColors.Break
    Phase.LONG_BREAK -> PhaseColors.LongBreak
    Phase.IDLE -> PhaseColors.Idle
}

/**
 * Phase-end notification (id 2002, channel phase_end). With settings.wakeScreen it carries a
 * full-screen intent to [AlertActivity]; without the full-screen permission it degrades to a heads-up.
 * It is the single user-visible phase-end notification: the AlertService foreground notification
 * lives on a separate low-importance channel so the two never double up as heads-ups.
 */
class PhaseEndNotification(
    private val context: Context,
    private val scope: CoroutineScope,
    private val settings: SettingsRepository,
    private val topTasks: suspend (Int) -> List<TaskEntity>,
    private val stateProvider: () -> CycleState,
    /** First suggestion for the break that starts at the given phaseStartedAt (null if none). */
    private val firstSuggestion: suspend (Long) -> String? = { null },
) {
    private val nm = context.getSystemService(NotificationManager::class.java)

    fun show(feedback: Feedback, blockId: Long?) {
        val phaseEndsAt = if (feedback.newPhase == Phase.IDLE) 0L else stateProvider().phaseEndsAt
        val phaseStartedAt = stateProvider().phaseStartedAt
        scope.launch {
            try {
                val current = settings.current()
                val askBlock = blockId.takeIf { current.askTaskOnFocusEnd }
                val quick = if (askBlock != null) quickAssignTasks(topTasks(QUICK_ASSIGN_MAX)) else emptyList()
                val isBreak = feedback.newPhase == Phase.BREAK || feedback.newPhase == Phase.LONG_BREAK
                val idea = if (isBreak) firstSuggestion(phaseStartedAt) else null
                post(feedback, askBlock, phaseEndsAt, current.wakeScreen, quick, idea)
            } catch (e: Exception) {
                Log.e(LOG_TAG, "phase-end notification failed", e)
            }
        }
    }

    fun clear() = nm.cancel(PHASE_END_NOTIFICATION_ID)

    private fun post(feedback: Feedback, blockId: Long?, phaseEndsAt: Long, wakeScreen: Boolean, quick: List<TaskEntity>, idea: String?) {
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            Log.d(LOG_TAG, "POST_NOTIFICATIONS missing, phase-end notification skipped")
            return
        }
        NotificationChannels.create(context)
        val pi = PendingIntent.getActivity(
            context, 5, alertIntent(context, feedback, blockId, phaseEndsAt, idea),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getBroadcast(
            context, 6,
            Intent(context, NotificationActionReceiver::class.java).setAction(NotificationActionReceiver.ACTION_STOP_ALERT),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val builder = Notification.Builder(context, NotificationChannels.PHASE_END)
            .setSmallIcon(R.drawable.ic_stat_focuser)
            .setContentTitle(context.getString(phaseEndTitleRes(feedback.newPhase)))
            .setColor(phaseColor(feedback.newPhase).toArgb())
            .setCategory(Notification.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .addAction(Notification.Action.Builder(null, context.getString(R.string.notif_action_stop), stop).build())
        if (phaseEndsAt > 0) {
            val until = context.getString(R.string.phase_end_until, formatHhMm(phaseEndsAt))
            if (idea != null) {
                val ideaText = context.getString(R.string.notif_break_idea, idea)
                builder.setContentText("$until \u00b7 $ideaText")
                    .setStyle(Notification.BigTextStyle().bigText("$until\n$ideaText"))
            } else {
                builder.setContentText(until)
            }
        }
        if (blockId != null) {
            quick.forEach { task ->
                val assign = PendingIntent.getBroadcast(
                    context, assignRequestCode(blockId, task.id),
                    Intent(context, NotificationActionReceiver::class.java)
                        .setAction(NotificationActionReceiver.ACTION_ASSIGN_TASK)
                        .putExtra(EXTRA_BLOCK_ID, blockId)
                        .putExtra(NotificationActionReceiver.EXTRA_TASK_ID, task.id),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                builder.addAction(Notification.Action.Builder(null, quickActionLabel(task.name), assign).build())
            }
            builder.addAction(Notification.Action.Builder(null, context.getString(R.string.notif_action_more), pi).build())
        }
        if (wakeScreen) builder.setFullScreenIntent(pi, true)
        nm.notify(PHASE_END_NOTIFICATION_ID, builder.build())
        val fsi = android.os.Build.VERSION.SDK_INT < 34 || nm.canUseFullScreenIntent()
        Log.d(LOG_TAG, "phase-end notification: new=${feedback.newPhase} wake=$wakeScreen fullScreenAllowed=$fsi")
    }

    companion object {
        const val QUICK_ASSIGN_MAX = 3
        const val EXTRA_NEW_PHASE = "newPhase"
        const val EXTRA_ENDED_PHASE = "endedPhase"
        const val EXTRA_PHASE_ENDS_AT = "phaseEndsAt"
        const val EXTRA_BLOCK_ID = "blockId"
        const val EXTRA_SUGGESTION = "suggestion"

        fun alertIntent(context: Context, feedback: Feedback, blockId: Long?, phaseEndsAt: Long, suggestion: String? = null): Intent =
            Intent(context, AlertActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(EXTRA_NEW_PHASE, feedback.newPhase.name)
                .putExtra(EXTRA_ENDED_PHASE, feedback.endedPhase.name)
                .putExtra(EXTRA_PHASE_ENDS_AT, phaseEndsAt)
                .putExtra(EXTRA_BLOCK_ID, blockId ?: -1L)
                .putExtra(EXTRA_SUGGESTION, suggestion)
    }
}

/** Tasks offered as one-tap notification actions: active ones, at most [PhaseEndNotification.QUICK_ASSIGN_MAX]. */
fun quickAssignTasks(top: List<TaskEntity>): List<TaskEntity> =
    top.filter { !it.archived }.distinctBy { it.id }.take(PhaseEndNotification.QUICK_ASSIGN_MAX)

/** Notification action labels must stay short. */
fun quickActionLabel(name: String, max: Int = 20): String =
    if (name.length <= max) name else name.take(max - 1).trimEnd() + "\u2026"

/** Unique per (block, task) so PendingIntents never collide; kept clear of the fixed codes 1..9. */
fun assignRequestCode(blockId: Long, taskId: Long): Int =
    (100 + (blockId * 31 + taskId) % 1_000_000).toInt()
