package app.focuser.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import app.focuser.FocuserApp
import app.focuser.LOG_TAG
import app.focuser.data.settings.RingMode
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalTime

/**
 * Debug-only adb trigger (not part of release builds):
 * `adb shell am broadcast -a app.focuser.debug.START -n app.focuser/.debug.DebugReceiver`
 * Actions: START (test mode, all days, 20 s focus / 10 s break; optional `--es ring UNTIL_STOPPED`), RECONCILE, RESET, STOP.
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
