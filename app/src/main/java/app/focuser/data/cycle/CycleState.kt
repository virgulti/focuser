package app.focuser.data.cycle

/** Phase of the cycle; IDLE means outside the cycle. */
enum class Phase { IDLE, FOCUS, BREAK, LONG_BREAK }

/**
 * Persistent cycle state, defined only by timestamps (no ticking timer).
 * Remaining time is `phaseEndsAt - now`, or [pausedRemainingMillis] while paused.
 */
data class CycleState(
    val phase: Phase = Phase.IDLE,
    val phaseStartedAt: Long = 0L,
    val phaseEndsAt: Long = 0L,
    /** Nominal duration of the phase when it started (unchanged by pauses). */
    val phaseDurationMillis: Long = 0L,
    /** Non-null means the phase is paused. */
    val pausedRemainingMillis: Long? = null,
    val focusesSinceLongBreak: Int = 0,
    val focusCountToday: Int = 0,
    /** "yyyy-MM-dd" of the day the counters refer to. */
    val dayKey: String = "",
) {
    /** True while the current phase is paused. */
    val isPaused: Boolean get() = pausedRemainingMillis != null
}
