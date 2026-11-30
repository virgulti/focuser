package app.focuser.ui.dashboard

import app.focuser.data.cycle.CycleState
import app.focuser.data.cycle.Phase
import app.focuser.data.settings.AppSettings
import app.focuser.domain.CycleEngine
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** Period of the task ranking (doc-1 5.1). */
enum class StatsFilter { TODAY, WEEK, ALL }

/** Start of the period (epoch millis): midnight today, Monday 00:00 of the current week, or 0. */
fun filterFrom(filter: StatsFilter, now: Long, zone: ZoneId): Long {
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    return when (filter) {
        StatsFilter.TODAY -> today.atStartOfDay(zone).toInstant().toEpochMilli()
        StatsFilter.WEEK ->
            today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                .atStartOfDay(zone).toInstant().toEpochMilli()
        StatsFilter.ALL -> 0L
    }
}

/** Remaining time of the current phase; 0 when IDLE. */
fun remainingMillis(state: CycleState, now: Long): Long = when {
    state.phase == Phase.IDLE -> 0L
    state.pausedRemainingMillis != null -> state.pausedRemainingMillis.coerceAtLeast(0L)
    else -> (state.phaseEndsAt - now).coerceAtLeast(0L)
}

/** Instant the current phase will end (while paused: if resumed now); null when IDLE. */
fun phaseEndMillis(state: CycleState, now: Long): Long? =
    if (state.phase == Phase.IDLE) null else now + remainingMillis(state, now)

/** The countdown must tick only while a phase is running. */
fun shouldTick(state: CycleState): Boolean = state.phase != Phase.IDLE && !state.isPaused

/** Number shown in "Focus n. X today": during a focus it is the one in progress. */
fun focusNumberToday(state: CycleState): Int =
    if (state.phase == Phase.FOCUS) state.focusCountToday + 1 else state.focusCountToday

/** Next automatic start, only when IDLE and auto-start is on. */
fun nextStartMillis(state: CycleState, settings: AppSettings, now: Long, zone: ZoneId): Long? =
    if (state.phase == Phase.IDLE) CycleEngine.nextDayStart(now, zone, settings) else null

/** Which command buttons to show. */
data class Commands(val start: Boolean, val pause: Boolean, val resume: Boolean, val reset: Boolean, val stop: Boolean)

fun commandsFor(state: CycleState): Commands = when {
    state.phase == Phase.IDLE -> Commands(start = true, pause = false, resume = false, reset = false, stop = false)
    state.isPaused -> Commands(start = false, pause = false, resume = true, reset = true, stop = true)
    else -> Commands(start = false, pause = true, resume = false, reset = true, stop = true)
}
