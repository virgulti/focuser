package app.focuser.system

import android.util.Log
import app.focuser.LOG_TAG
import app.focuser.data.cycle.CycleState
import app.focuser.domain.WidgetUpdater

/** Placeholder port implementation that only logs; replaced by the real one in a later task. */
class LoggingWidgetUpdater : WidgetUpdater {
    override fun update(state: CycleState) { Log.d(LOG_TAG, "widget update ${state.phase}") }
}
