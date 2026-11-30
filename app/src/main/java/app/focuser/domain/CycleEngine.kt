package app.focuser.domain

import app.focuser.data.cycle.CycleState
import app.focuser.data.cycle.Phase
import app.focuser.data.settings.AppSettings
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** A focus block that reached its natural end, to be saved in the DB. */
data class CompletedFocus(val startedAt: Long, val endedAt: Long, val xp: Int)

/** Kind of the next alarm to schedule. */
enum class AlarmKind { PHASE_END, DAY_START }

/** What the user should be told about a transition. */
data class Feedback(val endedPhase: Phase, val newPhase: Phase, val focusBlockToAssign: CompletedFocus?)

/** Outcome of an engine operation. */
data class EngineResult(
    val state: CycleState,
    val completedFocusBlocks: List<CompletedFocus> = emptyList(),
    val nextAlarmAt: Long?,
    val alarmKind: AlarmKind?,
    val feedback: Feedback? = null,
)

/** Pure cycle logic: no Android APIs, time always comes from parameters. */
object CycleEngine {
    private const val TOLERANCE_MILLIS = 1_000L
    private const val LATE_ALARM_MILLIS = 60_000L
    private const val MAX_CATCH_UP_ITERATIONS = 500

    /** Duration of a phase: minutes x 60_000, or minutes x 1_000 in test mode. */
    fun durationMillis(phase: Phase, settings: AppSettings): Long {
        val minutes = when (phase) {
            Phase.FOCUS -> settings.focusMinutes
            Phase.BREAK -> settings.breakMinutes
            Phase.LONG_BREAK -> settings.longBreakMinutes
            Phase.IDLE -> 0
        }
        return minutes.toLong() * unitMillis(settings)
    }

    /** First dayStart strictly after now on an active day; null if no active day or autoStart is off. */
    fun nextDayStart(now: Long, zone: ZoneId, settings: AppSettings): Long? {
        if (!settings.autoStart || settings.activeDays.isEmpty()) return null
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        for (i in 0..7L) {
            val date = today.plusDays(i)
            if (date.dayOfWeek !in settings.activeDays) continue
            val start = date.atTime(settings.dayStart).atZone(zone).toInstant().toEpochMilli()
            if (start > now) return start
        }
        return null
    }

    /** Starts a FOCUS from now, resetting the long-break counter; no feedback. */
    fun start(state: CycleState, now: Long, zone: ZoneId, settings: AppSettings): EngineResult {
        val s = beginPhase(state.copy(focusesSinceLongBreak = 0, pausedRemainingMillis = null), Phase.FOCUS, now, zone, settings)
        return result(s, now, zone, settings)
    }

    /** Handles a fired alarm: day start, phase end, or a spurious alarm (only reschedules). */
    fun onAlarm(state: CycleState, now: Long, zone: ZoneId, settings: AppSettings): EngineResult {
        if (state.isPaused) return result(state, now, zone, settings)
        if (state.phase == Phase.IDLE) return dayStartAlarm(state, now, zone, settings)
        if (now < state.phaseEndsAt - TOLERANCE_MILLIS) return result(state, now, zone, settings)
        if (now - state.phaseEndsAt > LATE_ALARM_MILLIS) return catchUp(state, now, zone, settings)
        val (next, completed) = transition(state, zone, settings)
        val blocks = listOfNotNull(completed)
        return result(next, now, zone, settings, blocks, Feedback(state.phase, next.phase, completed))
    }

    /** Applies all transitions missed while the app was not running, without feedback. */
    fun catchUp(state: CycleState, now: Long, zone: ZoneId, settings: AppSettings): EngineResult {
        var current = state
        val blocks = mutableListOf<CompletedFocus>()
        var i = 0
        while (current.phase != Phase.IDLE && !current.isPaused && now >= current.phaseEndsAt && i < MAX_CATCH_UP_ITERATIONS) {
            val (next, completed) = transition(current, zone, settings)
            completed?.let(blocks::add)
            current = next
            i++
        }
        return result(current, now, zone, settings, blocks)
    }

    /** Freezes the remaining time; no-op if IDLE or already paused. */
    fun pause(state: CycleState, now: Long, zone: ZoneId, settings: AppSettings): EngineResult {
        if (state.phase == Phase.IDLE || state.isPaused) return result(state, now, zone, settings)
        val paused = state.copy(pausedRemainingMillis = (state.phaseEndsAt - now).coerceAtLeast(0L))
        return result(paused, now, zone, settings)
    }

    /** Resumes from the frozen remaining time; no-op if not paused. */
    fun resume(state: CycleState, now: Long, zone: ZoneId, settings: AppSettings): EngineResult {
        val remaining = state.pausedRemainingMillis ?: return result(state, now, zone, settings)
        val resumed = state.copy(phaseEndsAt = now + remaining, pausedRemainingMillis = null)
        return result(resumed, now, zone, settings)
    }

    /** Discards the current phase (no block recorded) and starts a new FOCUS from now. */
    fun reset(state: CycleState, now: Long, zone: ZoneId, settings: AppSettings): EngineResult =
        start(state, now, zone, settings)

    /** Goes to IDLE without recording blocks; next alarm is the next daily start. */
    fun stop(state: CycleState, now: Long, zone: ZoneId, settings: AppSettings): EngineResult {
        val idle = state.copy(
            phase = Phase.IDLE, phaseStartedAt = 0L, phaseEndsAt = 0L,
            phaseDurationMillis = 0L, pausedRemainingMillis = null,
        )
        return result(idle, now, zone, settings)
    }

    // --- internals ---

    private fun unitMillis(settings: AppSettings): Long = if (settings.testMode) 1_000L else 60_000L

    private fun dayKeyOf(epochMillis: Long, zone: ZoneId): String =
        Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate().toString()

    private fun dayStartAlarm(state: CycleState, now: Long, zone: ZoneId, settings: AppSettings): EngineResult {
        val today: LocalDate = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        if (settings.autoStart && today.dayOfWeek in settings.activeDays) {
            val startAt = today.atTime(settings.dayStart).atZone(zone).toInstant().toEpochMilli()
            val endAt = today.atTime(settings.dayEnd).atZone(zone).toInstant().toEpochMilli()
            if (now >= startAt - TOLERANCE_MILLIS && now - startAt <= LATE_ALARM_MILLIS && now < endAt) {
                val started = beginPhase(state, Phase.FOCUS, now, zone, settings)
                return result(started, now, zone, settings, emptyList(), Feedback(Phase.IDLE, Phase.FOCUS, null))
            }
        }
        return result(state, now, zone, settings)
    }

    /** Starts [phase] at [at]; on a new day a FOCUS start resets the daily counters. */
    private fun beginPhase(state: CycleState, phase: Phase, at: Long, zone: ZoneId, settings: AppSettings): CycleState {
        val duration = durationMillis(phase, settings)
        var s = state.copy(
            phase = phase, phaseStartedAt = at, phaseEndsAt = at + duration,
            phaseDurationMillis = duration, pausedRemainingMillis = null,
        )
        if (phase == Phase.FOCUS) {
            val key = dayKeyOf(at, zone)
            if (s.dayKey != key) s = s.copy(dayKey = key, focusCountToday = 0, focusesSinceLongBreak = 0)
        }
        return s
    }

    /** Ends the current phase at its phaseEndsAt (drift-free) and returns the next state. */
    private fun transition(state: CycleState, zone: ZoneId, settings: AppSettings): Pair<CycleState, CompletedFocus?> {
        val t = state.phaseEndsAt
        var s = state.copy(pausedRemainingMillis = null)
        var completed: CompletedFocus? = null
        if (state.phase == Phase.FOCUS) {
            val xp = (state.phaseDurationMillis / unitMillis(settings)).toInt()
            completed = CompletedFocus(state.phaseStartedAt, t, xp)
            s = s.copy(
                focusCountToday = s.focusCountToday + 1,
                focusesSinceLongBreak = s.focusesSinceLongBreak + 1,
            )
        }
        val date = Instant.ofEpochMilli(t).atZone(zone).toLocalDate()
        val dayEnd = date.atTime(settings.dayEnd).atZone(zone).toInstant().toEpochMilli()
        if (t >= dayEnd) {
            return s.copy(phase = Phase.IDLE, phaseStartedAt = 0L, phaseEndsAt = 0L, phaseDurationMillis = 0L) to completed
        }
        val next = when {
            state.phase != Phase.FOCUS -> Phase.FOCUS
            settings.longBreakEnabled && s.focusesSinceLongBreak >= settings.longBreakEvery -> {
                s = s.copy(focusesSinceLongBreak = 0)
                Phase.LONG_BREAK
            }
            else -> Phase.BREAK
        }
        return beginPhase(s, next, t, zone, settings) to completed
    }

    private fun result(
        state: CycleState,
        now: Long,
        zone: ZoneId,
        settings: AppSettings,
        blocks: List<CompletedFocus> = emptyList(),
        feedback: Feedback? = null,
    ): EngineResult {
        val at: Long?
        val kind: AlarmKind?
        when {
            state.isPaused -> { at = null; kind = null }
            state.phase != Phase.IDLE -> { at = state.phaseEndsAt; kind = AlarmKind.PHASE_END }
            else -> {
                at = nextDayStart(now, zone, settings)
                kind = if (at != null) AlarmKind.DAY_START else null
            }
        }
        return EngineResult(state, blocks, at, kind, feedback)
    }
}
