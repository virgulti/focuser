package app.focuser.system.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.focuser.FocuserApp
import app.focuser.system.runAsync

/** Notification buttons: delegates every action to the controller (or the alert launcher). */
class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val container = (context.applicationContext as FocuserApp).container
        runAsync(context, "notification action $action") { controller ->
            when (action) {
                ACTION_PAUSE -> controller.pause()
                ACTION_RESUME -> controller.resume()
                ACTION_RESET -> controller.reset()
                ACTION_ASSIGN_TASK -> {
                    val blockId = intent.getLongExtra(PhaseEndNotification.EXTRA_BLOCK_ID, -1L)
                    val taskId = intent.getLongExtra(EXTRA_TASK_ID, -1L)
                    if (blockId >= 0 && taskId >= 0) controller.assignBlock(blockId, taskId)
                    container.alertLauncher.stop()
                    container.cycleNotifier.clearPhaseEnd()
                }
                ACTION_STOP_ALERT -> {
                    container.alertLauncher.stop()
                    container.cycleNotifier.clearPhaseEnd()
                }
            }
        }
    }

    companion object {
        const val ACTION_PAUSE = "app.focuser.action.PAUSE"
        const val ACTION_RESUME = "app.focuser.action.RESUME"
        const val ACTION_RESET = "app.focuser.action.RESET"
        const val ACTION_STOP_ALERT = "app.focuser.action.STOP_ALERT"
        const val ACTION_ASSIGN_TASK = "app.focuser.action.ASSIGN_TASK"
        const val EXTRA_TASK_ID = "taskId"
    }
}
