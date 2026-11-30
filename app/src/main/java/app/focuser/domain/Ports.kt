package app.focuser.domain

import app.focuser.data.cycle.CycleState

/** Schedules the single next alarm of the cycle (real implementation: AlarmManager). */
interface AlarmSchedulerPort {
    fun schedule(atMillis: Long, kind: AlarmKind)
    fun cancel()
}

/** Ongoing and phase-end notifications. */
interface CycleNotifier {
    fun showOngoing(state: CycleState)
    fun clearOngoing()
    fun showPhaseEnd(feedback: Feedback, blockId: Long?)
    fun clearPhaseEnd()
}

/** Sound, vibration and full-screen alert at the end of a phase. */
interface AlertLauncher {
    fun launch(feedback: Feedback)
    fun stop()
}

/** Home screen widget refresh. */
interface WidgetUpdater {
    fun update(state: CycleState)
}

/** Narrow view of the focus block repository used by the controller. */
interface FocusBlockWriter {
    suspend fun insert(startedAt: Long, endedAt: Long, xp: Int): Long
    suspend fun assign(blockId: Long, taskId: Long?)
}
