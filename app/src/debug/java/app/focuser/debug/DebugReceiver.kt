package app.focuser.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import app.focuser.FocuserApp
import app.focuser.LOG_TAG
import app.focuser.data.settings.RingMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalTime

/**
 * Debug-only adb trigger (not part of release builds):
 * `adb shell am broadcast -a app.focuser.debug.START -n app.focuser/.debug.DebugReceiver`
 * Actions: START (test mode, all days, 20 s focus / 10 s break; optional `--es ring UNTIL_STOPPED`), RECONCILE, RESET, STOP, SEED (assign unassigned blocks to test tasks).
 */
class DebugReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val c = (context.applicationContext as FocuserApp).container
        val pending = goAsync()
        c.appScope.launch {
            try {
                c.cycleController.loadState()
                when (intent.action) {
                    "app.focuser.debug.START" -> {
                        c.settingsRepository.update {
                            it.copy(
                                ringMode = intent.getStringExtra("ring")?.let { m -> RingMode.valueOf(m) } ?: it.ringMode,
                                testMode = true, focusMinutes = 20, breakMinutes = 10, longBreakEnabled = false,
                                activeDays = DayOfWeek.entries.toSet(),
                                dayStart = LocalTime.of(0, 0), dayEnd = LocalTime.of(23, 59),
                            )
                        }
                        c.cycleController.start()
                    }
                    "app.focuser.debug.SEED" -> {
                        // Assigns the unassigned blocks alternately to two test tasks (ranking check).
                        val names = listOf("Study", "Write report")
                        val ids = names.map { n -> c.taskRepository.create(n).getOrNull() ?: 0L }
                        val blocks = c.focusBlockRepository.observeBlocksBetween(0, Long.MAX_VALUE).first()
                        blocks.filter { it.taskId == null }.forEachIndexed { i, b ->
                            c.cycleController.assignBlock(b.id, ids[i % 2].takeIf { it != 0L })
                        }
                    }
                    "app.focuser.debug.NOTIFY", "app.focuser.debug.ALERT" -> {
                        // Re-posts the phase-end notification (or opens AlertActivity) for the newest unassigned block.
                        val b = c.focusBlockRepository.observeBlocksBetween(0, Long.MAX_VALUE).first()
                            .filter { it.taskId == null }.maxByOrNull { it.id }
                        val fb = app.focuser.domain.Feedback(
                            app.focuser.data.cycle.Phase.FOCUS, app.focuser.data.cycle.Phase.BREAK, null,
                        )
                        if (intent.action?.endsWith("NOTIFY") == true) c.cycleNotifier.showPhaseEnd(fb, b?.id)
                        else context.startActivity(
                            app.focuser.system.notifications.PhaseEndNotification
                                .alertIntent(context, fb, b?.id, System.currentTimeMillis() + 600_000),
                        )
                    }
                    "app.focuser.debug.RECONCILE" -> c.cycleController.reconcile()
                    "app.focuser.debug.STOP" -> c.cycleController.stop()
                    "app.focuser.debug.RESET" -> c.cycleController.reset()
                }
                Log.d(LOG_TAG, "debug ${intent.action}: ${c.cycleController.state.value.phase}")
            } finally {
                pending.finish()
            }
        }
    }
}
