package app.focuser.ui.dashboard

import app.focuser.data.cycle.CycleState
import app.focuser.data.cycle.Phase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class DashboardLogicTest {
    private val zone = ZoneId.of("Europe/Rome")
    private fun ms(y: Int, m: Int, d: Int, h: Int = 0, min: Int = 0) =
        ZonedDateTime.of(y, m, d, h, min, 0, 0, zone).toInstant().toEpochMilli()

    @Test fun todayStartsAtMidnight() {
        // Wednesday 2026-12-02 15:30
        assertEquals(ms(2026, 12, 2), filterFrom(StatsFilter.TODAY, ms(2026, 12, 2, 15, 30), zone))
    }

    @Test fun weekStartsOnMonday() {
        assertEquals(ms(2026, 11, 30), filterFrom(StatsFilter.WEEK, ms(2026, 12, 2, 15, 30), zone))
        // on Monday itself and on Sunday (end of week)
        assertEquals(ms(2026, 11, 30), filterFrom(StatsFilter.WEEK, ms(2026, 11, 30, 0, 1), zone))
        assertEquals(ms(2026, 11, 30), filterFrom(StatsFilter.WEEK, ms(2026, 12, 6, 23, 59), zone))
    }

    @Test fun allStartsAtZero() {
        assertEquals(0L, filterFrom(StatsFilter.ALL, ms(2026, 12, 2, 15), zone))
    }

    private val running = CycleState(
        phase = Phase.FOCUS, phaseStartedAt = 1_000, phaseEndsAt = 61_000, phaseDurationMillis = 60_000,
        focusCountToday = 2,
    )

    @Test fun remainingRunningPausedIdle() {
        assertEquals(40_000L, remainingMillis(running, 21_000))
        assertEquals(0L, remainingMillis(running, 99_000))
        assertEquals(15_000L, remainingMillis(running.copy(pausedRemainingMillis = 15_000), 50_000))
        assertEquals(0L, remainingMillis(CycleState(), 5))
    }

    @Test fun tickOnlyWhenRunning() {
        assertTrue(shouldTick(running))
        assertFalse(shouldTick(running.copy(pausedRemainingMillis = 1)))
        assertFalse(shouldTick(CycleState()))
    }

    @Test fun focusNumberAndEnd() {
        assertEquals(3, focusNumberToday(running))
        assertEquals(2, focusNumberToday(running.copy(phase = Phase.BREAK)))
        assertEquals(61_000L, phaseEndMillis(running, 21_000))
        assertNull(phaseEndMillis(CycleState(), 1))
    }

    @Test fun commandsPerState() {
        assertEquals(Commands(true, false, false, false, false), commandsFor(CycleState()))
        assertEquals(Commands(false, true, false, true, true), commandsFor(running))
        assertEquals(Commands(false, false, true, true, true), commandsFor(running.copy(pausedRemainingMillis = 5)))
    }
}
