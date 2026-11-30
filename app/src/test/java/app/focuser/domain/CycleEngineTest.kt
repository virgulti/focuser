package app.focuser.domain

import app.focuser.data.cycle.CycleState
import app.focuser.data.cycle.Phase
import app.focuser.data.settings.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class CycleEngineTest {
    private val zone: ZoneId = ZoneId.of("Europe/Rome")
    private val settings = AppSettings()
    private val min = 60_000L

    // 2026-11-30 is a Monday; 2026-11-27 a Friday.
    private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int = 0, s: Int = 0): Long =
        ZonedDateTime.of(y, mo, d, h, mi, s, 0, zone).toInstant().toEpochMilli()

    private fun mon(h: Int, mi: Int = 0, s: Int = 0) = at(2026, 11, 30, h, mi, s)

    private fun started(now: Long, s: AppSettings = settings, state: CycleState = CycleState()): CycleState =
        CycleEngine.start(state, now, zone, s).state

    /** Runs onAlarm at exactly phaseEndsAt. */
    private fun fire(state: CycleState, s: AppSettings = settings): EngineResult =
        CycleEngine.onAlarm(state, state.phaseEndsAt, zone, s)

    // 1
    @Test fun start_beginsFocusWithCorrectDurationAndAlarm() {
        val now = mon(9, 0)
        val r = CycleEngine.start(CycleState(), now, zone, settings)
        assertEquals(Phase.FOCUS, r.state.phase)
        assertEquals(now, r.state.phaseStartedAt)
        assertEquals(now + 20 * min, r.state.phaseEndsAt)
        assertEquals(20 * min, r.state.phaseDurationMillis)
        assertEquals(r.state.phaseEndsAt, r.nextAlarmAt)
        assertEquals(AlarmKind.PHASE_END, r.alarmKind)
        assertNull(r.feedback)
        assertEquals(0, r.state.focusesSinceLongBreak)
    }

    @Test fun start_resetsLongBreakCounter() {
        val r = CycleEngine.start(CycleState(focusesSinceLongBreak = 3), mon(9), zone, settings)
        assertEquals(0, r.state.focusesSinceLongBreak)
    }

    @Test fun start_manualOutsideWindowOrInactiveDay() {
        val sunday = at(2026, 11, 29, 22, 0)
        val r = CycleEngine.start(CycleState(), sunday, zone, settings)
        assertEquals(Phase.FOCUS, r.state.phase)
        assertEquals(sunday + 20 * min, r.state.phaseEndsAt)
    }

    // 2
    @Test fun focusEnd_startsBreakFromPreviousPhaseEnd() {
        val s0 = started(mon(9, 0))
        // alarm arrives 3 seconds late: break must still start at 09:20:00
        val r = CycleEngine.onAlarm(s0, mon(9, 20, 3), zone, settings)
        assertEquals(Phase.BREAK, r.state.phase)
        assertEquals(mon(9, 20), r.state.phaseStartedAt)
        assertEquals(mon(9, 25), r.state.phaseEndsAt)
        assertEquals(5 * min, r.state.phaseDurationMillis)
        assertEquals(listOf(CompletedFocus(mon(9, 0), mon(9, 20), 20)), r.completedFocusBlocks)
        val fb = r.feedback!!
        assertEquals(Phase.FOCUS, fb.endedPhase)
        assertEquals(Phase.BREAK, fb.newPhase)
        assertEquals(r.completedFocusBlocks[0], fb.focusBlockToAssign)
        assertEquals(mon(9, 25), r.nextAlarmAt)
        assertEquals(AlarmKind.PHASE_END, r.alarmKind)
        assertEquals(1, r.state.focusCountToday)
        assertEquals(1, r.state.focusesSinceLongBreak)
    }

    @Test fun breakEnd_startsFocusWithoutBlockAndWithFeedback() {
        val b = fire(started(mon(9, 0))).state
        val r = fire(b)
        assertEquals(Phase.FOCUS, r.state.phase)
        assertEquals(mon(9, 25), r.state.phaseStartedAt)
        assertEquals(mon(9, 45), r.state.phaseEndsAt)
        assertTrue(r.completedFocusBlocks.isEmpty())
        assertEquals(Phase.BREAK, r.feedback!!.endedPhase)
        assertEquals(Phase.FOCUS, r.feedback!!.newPhase)
        assertNull(r.feedback!!.focusBlockToAssign)
    }

    // 3
    @Test fun longBreakAfterNFocuses_andCounterResets() {
        var s = started(mon(9, 0))
        repeat(3) { s = fire(fire(s).state).state } // 3 focus + 3 break -> in FOCUS #4
        assertEquals(Phase.FOCUS, s.phase)
        assertEquals(3, s.focusesSinceLongBreak)
        val r = fire(s)
        assertEquals(Phase.LONG_BREAK, r.state.phase)
        assertEquals(15 * min, r.state.phaseDurationMillis)
        assertEquals(0, r.state.focusesSinceLongBreak)
        assertEquals(4, r.state.focusCountToday)
        assertEquals(Phase.LONG_BREAK, r.feedback!!.newPhase)
        // after long break: focus, then a normal break again
        val f = fire(r.state).state
        assertEquals(Phase.FOCUS, f.phase)
        assertEquals(Phase.BREAK, fire(f).state.phase)
    }

    @Test fun longBreakDisabled_alwaysBreak() {
        val s = settings.copy(longBreakEnabled = false)
        var st = started(mon(9, 0), s)
        repeat(6) {
            val r = fire(st, s)
            assertEquals(Phase.BREAK, r.state.phase)
            st = fire(r.state, s).state
        }
    }

    // 4
    @Test fun phaseEndAfterDayEnd_goesIdleAndRecordsFocus() {
        val s = started(mon(17, 40))
        val r = fire(s) // focus ends 18:00 == dayEnd
        assertEquals(Phase.IDLE, r.state.phase)
        assertEquals(listOf(CompletedFocus(mon(17, 40), mon(18, 0), 20)), r.completedFocusBlocks)
        assertEquals(Phase.IDLE, r.feedback!!.newPhase)
        assertEquals(Phase.FOCUS, r.feedback!!.endedPhase)
        assertEquals(at(2026, 12, 1, 9), r.nextAlarmAt)
        assertEquals(AlarmKind.DAY_START, r.alarmKind)
    }

    @Test fun focusEndingJustBeforeDayEnd_continuesWithBreakPastDayEnd() {
        val s = started(mon(17, 39)) // ends 17:59, break runs to 18:04 (not truncated)
        val r = fire(s)
        assertEquals(Phase.BREAK, r.state.phase)
        assertEquals(mon(18, 4), r.state.phaseEndsAt)
        val end = fire(r.state)
        assertEquals(Phase.IDLE, end.state.phase)
        assertTrue(end.completedFocusBlocks.isEmpty())
        assertNull(end.feedback!!.focusBlockToAssign)
    }

    @Test fun fridayEvening_nextAlarmIsMonday() {
        val fri = at(2026, 11, 27, 17, 40)
        val r = fire(started(fri))
        assertEquals(Phase.IDLE, r.state.phase)
        assertEquals(at(2026, 11, 30, 9), r.nextAlarmAt)
    }

    // 5
    @Test fun dayStartAlarm_autoStartOnActiveDay_startsFocus() {
        val idle = CycleState()
        val r = CycleEngine.onAlarm(idle, mon(9, 0), zone, settings)
        assertEquals(Phase.FOCUS, r.state.phase)
        assertEquals(mon(9, 20), r.state.phaseEndsAt)
        assertEquals(Phase.IDLE, r.feedback!!.endedPhase)
        assertEquals(Phase.FOCUS, r.feedback!!.newPhase)
        assertNull(r.feedback!!.focusBlockToAssign)
        assertEquals(AlarmKind.PHASE_END, r.alarmKind)
    }

    @Test fun dayStartAlarm_autoStartOff_doesNotStart() {
        val s = settings.copy(autoStart = false)
        val r = CycleEngine.onAlarm(CycleState(), mon(9, 0), zone, s)
        assertEquals(Phase.IDLE, r.state.phase)
        assertNull(r.feedback)
        assertNull(r.nextAlarmAt)
        assertNull(r.alarmKind)
    }

    @Test fun dayStartAlarm_inactiveDay_doesNotStart() {
        val saturday = at(2026, 11, 28, 9, 0)
        val r = CycleEngine.onAlarm(CycleState(), saturday, zone, settings)
        assertEquals(Phase.IDLE, r.state.phase)
        assertNull(r.feedback)
        assertEquals(mon(9), r.nextAlarmAt)
    }

    @Test fun dayStartAlarm_veryLate_doesNotStart() {
        val r = CycleEngine.onAlarm(CycleState(), mon(11, 0), zone, settings)
        assertEquals(Phase.IDLE, r.state.phase)
        assertNull(r.feedback)
    }

    // 6
    @Test fun nextDayStart_skipsInactiveDays() {
        val fri = at(2026, 11, 27, 18, 0)
        assertEquals(mon(9), CycleEngine.nextDayStart(fri, zone, settings))
    }

    @Test fun nextDayStart_isStrictlyAfterNow() {
        assertEquals(at(2026, 12, 1, 9), CycleEngine.nextDayStart(mon(9, 0), zone, settings))
        assertEquals(mon(9), CycleEngine.nextDayStart(mon(8, 59, 59), zone, settings))
    }

    @Test fun nextDayStart_nullWithoutActiveDaysOrAutoStart() {
        assertNull(CycleEngine.nextDayStart(mon(8), zone, settings.copy(activeDays = emptySet())))
        assertNull(CycleEngine.nextDayStart(mon(8), zone, settings.copy(autoStart = false)))
    }

    @Test fun nextDayStart_singleActiveDayIsNextWeek() {
        val s = settings.copy(activeDays = setOf(DayOfWeek.MONDAY))
        assertEquals(at(2026, 12, 7, 9), CycleEngine.nextDayStart(mon(10), zone, s))
    }

    // 7
    @Test fun pauseAndResume_keepRemainingTime() {
        val s0 = started(mon(9, 0))
        val p = CycleEngine.pause(s0, mon(9, 8), zone, settings)
        assertEquals(12 * min, p.state.pausedRemainingMillis)
        assertNull(p.nextAlarmAt)
        assertNull(p.alarmKind)
        val r = CycleEngine.resume(p.state, mon(9, 30), zone, settings)
        assertNull(r.state.pausedRemainingMillis)
        assertEquals(mon(9, 42), r.state.phaseEndsAt)
        assertEquals(mon(9, 42), r.nextAlarmAt)
        assertEquals(AlarmKind.PHASE_END, r.alarmKind)
        assertEquals(mon(9, 0), r.state.phaseStartedAt)
        assertEquals(20 * min, r.state.phaseDurationMillis)
    }

    @Test fun pausedState_ignoresAlarmsAndCatchUp() {
        val p = CycleEngine.pause(started(mon(9, 0)), mon(9, 5), zone, settings).state
        val a = CycleEngine.onAlarm(p, mon(12, 0), zone, settings)
        assertEquals(p, a.state)
        assertNull(a.nextAlarmAt)
        val c = CycleEngine.catchUp(p, mon(12, 0), zone, settings)
        assertEquals(p, c.state)
        assertTrue(c.completedFocusBlocks.isEmpty())
    }

    @Test fun pauseInIdle_isNoOp() {
        val r = CycleEngine.pause(CycleState(), mon(9), zone, settings)
        assertEquals(Phase.IDLE, r.state.phase)
        assertNull(r.state.pausedRemainingMillis)
    }

    // 8
    @Test fun reset_discardsFocusAndStartsNewFromNow() {
        val s0 = fire(fire(started(mon(9, 0))).state).state // second focus 09:25
        val r = CycleEngine.reset(s0, mon(9, 30), zone, settings)
        assertEquals(Phase.FOCUS, r.state.phase)
        assertEquals(mon(9, 30), r.state.phaseStartedAt)
        assertEquals(mon(9, 50), r.state.phaseEndsAt)
        assertTrue(r.completedFocusBlocks.isEmpty())
        assertNull(r.feedback)
        assertEquals(0, r.state.focusesSinceLongBreak)
        assertEquals(1, r.state.focusCountToday)
        assertEquals(mon(9, 50), r.nextAlarmAt)
    }

    @Test fun reset_whilePaused_startsRunningFocus() {
        val p = CycleEngine.pause(started(mon(9, 0)), mon(9, 5), zone, settings).state
        val r = CycleEngine.reset(p, mon(9, 10), zone, settings)
        assertNull(r.state.pausedRemainingMillis)
        assertEquals(mon(9, 30), r.state.phaseEndsAt)
    }

    // 9
    @Test fun stop_goesIdleWithoutBlocks() {
        val r = CycleEngine.stop(started(mon(9, 0)), mon(9, 10), zone, settings)
        assertEquals(Phase.IDLE, r.state.phase)
        assertTrue(r.completedFocusBlocks.isEmpty())
        assertNull(r.feedback)
        assertNull(r.state.pausedRemainingMillis)
        assertEquals(at(2026, 12, 1, 9), r.nextAlarmAt)
        assertEquals(AlarmKind.DAY_START, r.alarmKind)
    }

    @Test fun stop_withAutoStartOff_hasNoAlarm() {
        val s = settings.copy(autoStart = false)
        val r = CycleEngine.stop(started(mon(9, 0), s), mon(9, 10), zone, s)
        assertNull(r.nextAlarmAt)
        assertNull(r.alarmKind)
    }

    // 10
    @Test fun catchUp_after2HoursOff_returnsAllFocusesWithRealTimes() {
        val s0 = started(mon(9, 0))
        // Timeline: F 9:00-9:20, B -9:25, F -9:45, B -9:50, F -10:10, B -10:15, F -10:35,
        // LB -10:50, F -11:10 ... now = 11:00 -> in LONG_BREAK? 10:35 focus#4 ends -> LB 10:35-10:50
        val r = CycleEngine.catchUp(s0, mon(11, 0), zone, settings)
        assertEquals(
            listOf(
                CompletedFocus(mon(9, 0), mon(9, 20), 20),
                CompletedFocus(mon(9, 25), mon(9, 45), 20),
                CompletedFocus(mon(9, 50), mon(10, 10), 20),
                CompletedFocus(mon(10, 15), mon(10, 35), 20),
            ),
            r.completedFocusBlocks,
        )
        assertNull(r.feedback)
        assertEquals(Phase.FOCUS, r.state.phase) // F 10:50-11:10
        assertEquals(mon(10, 50), r.state.phaseStartedAt)
        assertEquals(mon(11, 10), r.state.phaseEndsAt)
        assertEquals(mon(11, 10), r.nextAlarmAt)
        assertEquals(4, r.state.focusCountToday)
        assertEquals(0, r.state.focusesSinceLongBreak)
    }

    @Test fun catchUp_nowBeforePhaseEnd_changesNothing() {
        val s0 = started(mon(9, 0))
        val r = CycleEngine.catchUp(s0, mon(9, 10), zone, settings)
        assertEquals(s0, r.state)
        assertTrue(r.completedFocusBlocks.isEmpty())
        assertEquals(s0.phaseEndsAt, r.nextAlarmAt)
    }

    @Test fun catchUp_acrossDayEnd_endsIdleWithNextDayStart() {
        val s0 = started(mon(16, 0))
        val r = CycleEngine.catchUp(s0, mon(21, 0), zone, settings)
        assertEquals(Phase.IDLE, r.state.phase)
        assertNull(r.feedback)
        assertTrue(r.completedFocusBlocks.isNotEmpty())
        assertTrue(r.completedFocusBlocks.all { it.endedAt <= mon(18, 20) })
        assertEquals(at(2026, 12, 1, 9), r.nextAlarmAt)
        assertEquals(AlarmKind.DAY_START, r.alarmKind)
    }

    @Test fun catchUp_overnight_schedulesNextDayStartWithoutAutoStart() {
        val s0 = started(mon(16, 0))
        val r = CycleEngine.catchUp(s0, at(2026, 12, 1, 12, 0), zone, settings)
        assertEquals(Phase.IDLE, r.state.phase)
        // no auto start on the new day via catch-up
        assertEquals(at(2026, 12, 2, 9), r.nextAlarmAt)
    }

    @Test fun catchUp_isCappedAt500Iterations() {
        val s = settings.copy(testMode = true, focusMinutes = 1, breakMinutes = 1, dayEnd = LocalTime.of(23, 59))
        val s0 = started(mon(9, 0), s)
        val r = CycleEngine.catchUp(s0, mon(23, 0), zone, s)
        assertTrue(r.completedFocusBlocks.isNotEmpty())
        assertTrue(r.completedFocusBlocks.size <= 250) // at most 500 transitions, half of them focuses
    }

    // 11
    @Test fun catchUp_idleAfterTodayStart_doesNotAutoStart() {
        val r = CycleEngine.catchUp(CycleState(), mon(10, 30), zone, settings)
        assertEquals(Phase.IDLE, r.state.phase)
        assertNull(r.feedback)
        assertTrue(r.completedFocusBlocks.isEmpty())
        assertEquals(at(2026, 12, 1, 9), r.nextAlarmAt)
        assertEquals(AlarmKind.DAY_START, r.alarmKind)
    }

    @Test fun catchUp_idleBeforeTodayStart_schedulesTodayStart() {
        val r = CycleEngine.catchUp(CycleState(), mon(7, 0), zone, settings)
        assertEquals(mon(9), r.nextAlarmAt)
    }

    // 12
    @Test fun spuriousAlarm_doesNothing() {
        val s0 = started(mon(9, 0))
        val r = CycleEngine.onAlarm(s0, s0.phaseEndsAt - 1_001, zone, settings)
        assertEquals(s0, r.state)
        assertTrue(r.completedFocusBlocks.isEmpty())
        assertNull(r.feedback)
        assertEquals(s0.phaseEndsAt, r.nextAlarmAt)
        assertEquals(AlarmKind.PHASE_END, r.alarmKind)
    }

    @Test fun alarmWithinOneSecondTolerance_transitions() {
        val s0 = started(mon(9, 0))
        val r = CycleEngine.onAlarm(s0, s0.phaseEndsAt - 1_000, zone, settings)
        assertEquals(Phase.BREAK, r.state.phase)
        assertNotNull(r.feedback)
    }

    @Test fun veryLateAlarm_usesCatchUpWithoutFeedback() {
        val s0 = started(mon(9, 0))
        val r = CycleEngine.onAlarm(s0, mon(9, 50), zone, settings) // > 60 s late
        assertNull(r.feedback)
        assertEquals(2, r.completedFocusBlocks.size)
        assertEquals(Phase.FOCUS, r.state.phase) // second break ended exactly at 9:50 -> new focus
        assertEquals(mon(9, 50), r.state.phaseStartedAt)
    }

    // 13
    @Test fun testMode_durationsAreSeconds() {
        val s = settings.copy(testMode = true)
        assertEquals(20_000L, CycleEngine.durationMillis(Phase.FOCUS, s))
        assertEquals(5_000L, CycleEngine.durationMillis(Phase.BREAK, s))
        assertEquals(15_000L, CycleEngine.durationMillis(Phase.LONG_BREAK, s))
        assertEquals(20 * min, CycleEngine.durationMillis(Phase.FOCUS, settings))
        val r = CycleEngine.start(CycleState(), mon(9), zone, s)
        assertEquals(mon(9, 0, 20), r.state.phaseEndsAt)
    }

    // 14
    @Test fun nextDayStart_dstSpringForward_isLocalTime() {
        val s = settings.copy(activeDays = DayOfWeek.values().toSet())
        val sat = at(2026, 3, 28, 20, 0) // CET
        val next = CycleEngine.nextDayStart(sat, zone, s)!!
        assertEquals(at(2026, 3, 29, 9, 0), next)
        assertEquals(9, java.time.Instant.ofEpochMilli(next).atZone(zone).hour)
        assertEquals(12 * 60 * min, next - sat) // one hour shorter than 13 wall-clock hours
    }

    @Test fun nextDayStart_dstFallBack_isLocalTime() {
        val s = settings.copy(activeDays = DayOfWeek.values().toSet())
        val sat = at(2026, 10, 24, 20, 0) // CEST
        val next = CycleEngine.nextDayStart(sat, zone, s)!!
        assertEquals(at(2026, 10, 25, 9, 0), next)
        assertEquals(14 * 60 * min, next - sat) // one hour longer
    }

    @Test fun nextDayStart_fridayToMondayAcrossDst() {
        val fri = at(2026, 3, 27, 18, 0)
        val next = CycleEngine.nextDayStart(fri, zone, settings)!!
        assertEquals(at(2026, 3, 30, 9, 0), next)
        assertEquals(java.time.ZoneOffset.ofHours(2), zone.rules.getOffset(java.time.Instant.ofEpochMilli(next)))
    }

    @Test fun nextDayStart_dayStartInDstGap_shiftsForward() {
        val s = settings.copy(activeDays = DayOfWeek.values().toSet(), dayStart = LocalTime.of(2, 30))
        val next = CycleEngine.nextDayStart(at(2026, 3, 28, 12, 0), zone, s)!!
        assertEquals(at(2026, 3, 29, 3, 30), next)
    }

    @Test fun dayStartAlarm_onDstDay_startsAtLocalNine() {
        val s = settings.copy(activeDays = DayOfWeek.values().toSet())
        val r = CycleEngine.onAlarm(CycleState(), at(2026, 3, 29, 9, 0), zone, s)
        assertEquals(Phase.FOCUS, r.state.phase)
    }

    @Test fun dayEndCheck_usesLocalTimeOnDstDay() {
        val s = settings.copy(activeDays = DayOfWeek.values().toSet())
        val st = started(at(2026, 10, 25, 17, 40), s) // fall-back day
        val r = fire(st, s)
        assertEquals(Phase.IDLE, r.state.phase)
    }

    // 15
    @Test fun focusCountToday_resetsWhenDayChanges() {
        var st = started(mon(9, 0))
        st = fire(fire(st).state).state
        assertEquals(1, st.focusCountToday)
        assertEquals("2026-11-30", st.dayKey)
        val tomorrow = CycleEngine.start(st.copy(focusesSinceLongBreak = 2), at(2026, 12, 1, 9), zone, settings)
        assertEquals(0, tomorrow.state.focusCountToday)
        assertEquals("2026-12-01", tomorrow.state.dayKey)
        assertEquals(0, tomorrow.state.focusesSinceLongBreak)
    }

    @Test fun focusCountToday_keptOnSameDayRestart() {
        val st = fire(started(mon(9, 0))).state
        val r = CycleEngine.start(st, mon(10, 0), zone, settings)
        assertEquals(1, r.state.focusCountToday)
    }

    @Test fun dayStartAlarm_nextDay_resetsCounters() {
        val st = CycleState(dayKey = "2026-11-30", focusCountToday = 5, focusesSinceLongBreak = 1)
        val r = CycleEngine.onAlarm(st, at(2026, 12, 1, 9), zone, settings)
        assertEquals(Phase.FOCUS, r.state.phase)
        assertEquals(0, r.state.focusCountToday)
        assertEquals(0, r.state.focusesSinceLongBreak)
        assertEquals("2026-12-01", r.state.dayKey)
    }

    // 16
    @Test fun xp_isMinutesOfFocus() {
        val r = fire(started(mon(9, 0)))
        assertEquals(20, r.completedFocusBlocks[0].xp)
        val s = settings.copy(focusMinutes = 45)
        assertEquals(45, fire(started(mon(9, 0), s), s).completedFocusBlocks[0].xp)
    }

    @Test fun xp_testModeUsesSecondsAsUnit() {
        val s = settings.copy(testMode = true)
        val r = fire(started(mon(9, 0), s), s)
        assertEquals(20, r.completedFocusBlocks[0].xp)
        assertEquals(mon(9, 0, 20), r.completedFocusBlocks[0].endedAt)
    }

    // 17
    @Test fun xp_notIncreasedByPauses() {
        val s0 = started(mon(9, 0))
        val p = CycleEngine.pause(s0, mon(9, 10), zone, settings).state
        val resumed = CycleEngine.resume(p, mon(9, 15), zone, settings).state // 5 min pause
        assertEquals(mon(9, 25), resumed.phaseEndsAt)
        val r = fire(resumed)
        val block = r.completedFocusBlocks.single()
        assertEquals(20, block.xp)
        assertEquals(mon(9, 0), block.startedAt)
        assertEquals(mon(9, 25), block.endedAt)
        assertEquals(mon(9, 25), r.state.phaseStartedAt)
    }

    // misc
    @Test fun differentDurations_areApplied() {
        val s = settings.copy(focusMinutes = 50, breakMinutes = 10, longBreakEvery = 2, longBreakMinutes = 30)
        var st = started(mon(9, 0), s)
        assertEquals(mon(9, 50), st.phaseEndsAt)
        st = fire(st, s).state
        assertEquals(mon(10, 0), st.phaseEndsAt)
        st = fire(st, s).state
        st = fire(st, s).state
        assertEquals(Phase.LONG_BREAK, st.phase)
        assertEquals(30 * min, st.phaseDurationMillis)
    }

    @Test fun engine_isDeterministicForSameInputs() {
        val s0 = started(mon(9, 0))
        assertEquals(fire(s0), fire(s0))
    }
}
