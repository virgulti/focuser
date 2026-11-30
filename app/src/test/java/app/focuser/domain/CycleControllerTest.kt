package app.focuser.domain

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import app.focuser.core.Clock
import app.focuser.data.cycle.CycleState
import app.focuser.data.cycle.CycleStateStore
import app.focuser.data.cycle.Phase
import app.focuser.data.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.atomic.AtomicInteger

class CycleControllerTest {
    private val zone: ZoneId = ZoneId.of("Europe/Rome")
    private val min = 60_000L
    private fun mon(h: Int, mi: Int = 0) = ZonedDateTime.of(2026, 11, 30, h, mi, 0, 0, zone).toInstant().toEpochMilli()

    private class FakeClock(var t: Long) : Clock { override fun now() = t }

    private class FakeBlocks(val insertDelay: Long = 0) : FocusBlockWriter {
        val inserted = mutableListOf<Triple<Long, Long, Int>>()
        val assigned = mutableListOf<Pair<Long, Long?>>()
        val running = AtomicInteger(0)
        @Volatile var maxConcurrent = 0
        override suspend fun insert(startedAt: Long, endedAt: Long, xp: Int): Long {
            maxConcurrent = maxOf(maxConcurrent, running.incrementAndGet())
            if (insertDelay > 0) delay(insertDelay)
            running.decrementAndGet()
            inserted += Triple(startedAt, endedAt, xp)
            return inserted.size.toLong() * 100
        }
        override suspend fun assign(blockId: Long, taskId: Long?) { assigned += blockId to taskId }
    }

    private val log = mutableListOf<String>()
    private val scheduled = mutableListOf<Pair<Long, AlarmKind>>()
    private var cancels = 0
    private val phaseEnds = mutableListOf<Pair<Feedback, Long?>>()
    private val alerts = mutableListOf<Feedback>()
    private var clearedPhaseEnd = 0

    private val scheduler = object : AlarmSchedulerPort {
        override fun schedule(atMillis: Long, kind: AlarmKind) { log += "schedule"; scheduled += atMillis to kind }
        override fun cancel() { log += "cancel"; cancels++ }
    }
    private val notifier = object : CycleNotifier {
        override fun showOngoing(state: CycleState) { log += "ongoing" }
        override fun clearOngoing() { log += "clearOngoing" }
        override fun showPhaseEnd(feedback: Feedback, blockId: Long?) { log += "phaseEnd"; phaseEnds += feedback to blockId }
        override fun clearPhaseEnd() { clearedPhaseEnd++ }
    }
    private val alertLauncher = object : AlertLauncher {
        override fun launch(feedback: Feedback) { log += "alert"; alerts += feedback }
        override fun stop() {}
    }
    private val widget = object : WidgetUpdater {
        override fun update(state: CycleState) { log += "widget" }
    }

    private fun ds(dir: File, name: String): DataStore<Preferences> = PreferenceDataStoreFactory.create(
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
        produceFile = { File(dir, "$name.preferences_pb") },
    )

    private fun controller(dir: File, clock: Clock, blocks: FocusBlockWriter): CycleController =
        CycleController(
            CycleStateStore(ds(dir, "cycle")), SettingsRepository(ds(dir, "settings")),
            blocks, scheduler, notifier, alertLauncher, widget, clock, { zone },
        )

    private fun tmp() = Files.createTempDirectory("ctl").toFile()

    @Test fun handleAlarmAtFocusEnd_insertsBlockReschedulesNotifiesAndAlerts() = runBlocking {
        val clock = FakeClock(mon(9))
        val blocks = FakeBlocks()
        val c = controller(tmp(), clock, blocks)
        c.start()
        assertEquals(Phase.FOCUS, c.state.value.phase)
        assertEquals(mon(9) + 20 * min, scheduled.last().first)
        log.clear(); scheduled.clear()

        clock.t = mon(9, 20)
        c.handleAlarm()

        assertEquals(listOf(Triple(mon(9), mon(9, 20), 20)), blocks.inserted)
        assertEquals(Phase.BREAK, c.state.value.phase)
        assertEquals(listOf(mon(9, 25) to AlarmKind.PHASE_END), scheduled)
        assertEquals(1, alerts.size)
        assertEquals(Phase.FOCUS, alerts[0].endedPhase)
        assertEquals(1, phaseEnds.size)
        assertEquals(100L, phaseEnds[0].second)
        // doc-2 section 7 order
        assertEquals(listOf("schedule", "ongoing", "widget", "alert", "phaseEnd"), log)
    }

    @Test fun breakEnd_hasNoBlockId() = runBlocking {
        val clock = FakeClock(mon(9))
        val c = controller(tmp(), clock, FakeBlocks())
        c.start()
        clock.t = mon(9, 20); c.handleAlarm()
        clock.t = mon(9, 25); c.handleAlarm()
        assertEquals(Phase.FOCUS, c.state.value.phase)
        assertNull(phaseEnds.last().second)
    }

    @Test fun pauseCancelsAlarm_resumeReschedules() = runBlocking {
        val clock = FakeClock(mon(9))
        val c = controller(tmp(), clock, FakeBlocks())
        c.start()
        clock.t = mon(9, 5); c.pause()
        assertTrue(c.state.value.isPaused)
        assertEquals(1, cancels)
        clock.t = mon(9, 10); c.resume()
        assertEquals(mon(9, 25) to AlarmKind.PHASE_END, scheduled.last())
    }

    @Test fun stopGoesIdleAndClearsOngoing_nextDayAlarm() = runBlocking {
        val clock = FakeClock(mon(9))
        val c = controller(tmp(), clock, FakeBlocks())
        c.start(); log.clear()
        c.stop()
        assertEquals(Phase.IDLE, c.state.value.phase)
        assertTrue("clearOngoing" in log)
        assertEquals(AlarmKind.DAY_START, scheduled.last().second)
    }

    @Test fun reconcile_catchesUpWithoutAlertButInsertsBlocks() = runBlocking {
        val clock = FakeClock(mon(9))
        val blocks = FakeBlocks()
        val c = controller(tmp(), clock, blocks)
        c.start()
        clock.t = mon(10)
        c.reconcile()
        assertEquals(2, blocks.inserted.size)
        assertTrue(alerts.isEmpty())
        assertTrue(phaseEnds.isEmpty())
        assertEquals(Phase.FOCUS, c.state.value.phase)
    }

    @Test fun stateSurvivesProcessRestart() = runBlocking {
        val dir = tmp()
        val first = controller(dir, FakeClock(mon(9)), FakeBlocks())
        first.start()
        val saved = first.state.value
        // "New process": DataStore forbids two instances on one file, so reopen a copy of the file.
        val copy = tmp()
        File(dir, "cycle.preferences_pb").copyTo(File(copy, "cycle.preferences_pb"))
        val second = controller(copy, FakeClock(mon(9, 5)), FakeBlocks())
        assertEquals(Phase.IDLE, second.state.value.phase)
        second.loadState()
        assertEquals(saved, second.state.value)
        // and operations act on the persisted state
        second.pause()
        assertEquals(15 * min, second.state.value.pausedRemainingMillis)
    }

    @Test fun storeRoundTripIncludingPausedAndNull() = runBlocking {
        val store = CycleStateStore(ds(tmp(), "cycle"))
        assertEquals(CycleState(), store.current())
        val s = CycleState(Phase.LONG_BREAK, 1, 2, 3, 4L, 5, 6, "2026-11-30")
        store.save(s)
        assertEquals(s, store.current())
        store.save(s.copy(pausedRemainingMillis = null))
        assertNull(store.current().pausedRemainingMillis)
    }

    @Test fun concurrentOperationsAreSerialized() = runBlocking {
        val clock = FakeClock(mon(9))
        val blocks = FakeBlocks(insertDelay = 20)
        val c = controller(tmp(), clock, blocks)
        c.start()
        clock.t = mon(9, 20)
        // 5 concurrent alarms at the same instant: only the first transitions, the others see the new state
        (1..5).map { async(Dispatchers.Default) { c.handleAlarm() } }.awaitAll()
        assertEquals(1, blocks.inserted.size)
        assertEquals(1, blocks.maxConcurrent)
        assertEquals(1, alerts.size)
    }

    @Test fun assignBlock_delegatesAndClearsNotification() = runBlocking {
        val blocks = FakeBlocks()
        val c = controller(tmp(), FakeClock(mon(9)), blocks)
        c.assignBlock(100, 7)
        assertEquals(listOf(100L to 7L), blocks.assigned)
        assertEquals(1, clearedPhaseEnd)
    }

    @Test fun refreshSystemUi_republishesOngoingAndWidget() = runBlocking {
        val c = controller(tmp(), FakeClock(mon(9)), FakeBlocks())
        c.start(); log.clear()
        c.refreshSystemUi()
        assertEquals(listOf("ongoing", "widget"), log)
        assertFalse(scheduled.isEmpty())
    }
}
