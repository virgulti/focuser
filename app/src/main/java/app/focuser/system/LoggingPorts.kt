package app.focuser.system

import android.util.Log
import app.focuser.LOG_TAG
import app.focuser.data.cycle.CycleState
import app.focuser.domain.AlarmKind
import app.focuser.domain.AlarmSchedulerPort
import app.focuser.domain.AlertLauncher
import app.focuser.domain.CycleNotifier
import app.focuser.domain.Feedback
import app.focuser.domain.WidgetUpdater

/** Placeholder port implementations that only log; replaced by the real ones in TASK-9..12. */
class LoggingAlarmScheduler : AlarmSchedulerPort {
    override fun schedule(atMillis: Long, kind: AlarmKind) { Log.d(LOG_TAG, "schedule $kind at $atMillis") }
    override fun cancel() { Log.d(LOG_TAG, "cancel alarm") }
}

class LoggingCycleNotifier : CycleNotifier {
    override fun showOngoing(state: CycleState) { Log.d(LOG_TAG, "showOngoing ${state.phase}") }
    override fun clearOngoing() { Log.d(LOG_TAG, "clearOngoing") }
    override fun showPhaseEnd(feedback: Feedback, blockId: Long?) { Log.d(LOG_TAG, "showPhaseEnd $feedback block=$blockId") }
    override fun clearPhaseEnd() { Log.d(LOG_TAG, "clearPhaseEnd") }
}

class LoggingAlertLauncher : AlertLauncher {
    override fun launch(feedback: Feedback) { Log.d(LOG_TAG, "alert launch $feedback") }
    override fun stop() { Log.d(LOG_TAG, "alert stop") }
}

class LoggingWidgetUpdater : WidgetUpdater {
    override fun update(state: CycleState) { Log.d(LOG_TAG, "widget update ${state.phase}") }
}
