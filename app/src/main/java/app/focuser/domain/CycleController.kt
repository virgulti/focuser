package app.focuser.domain

import app.focuser.core.Clock
import app.focuser.data.cycle.CycleState
import app.focuser.data.cycle.CycleStateStore
import app.focuser.data.cycle.Phase
import app.focuser.data.settings.AppSettings
import app.focuser.data.settings.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.ZoneId

/**
 * Orchestrator: the only place that calls [CycleEngine] and saves the [CycleState].
 * Every operation is serialized by a [Mutex] and re-reads the state from the store, so the
 * state survives process restarts.
 */
class CycleController(
    private val store: CycleStateStore,
    private val settingsRepository: SettingsRepository,
    private val blocks: FocusBlockWriter,
    private val scheduler: AlarmSchedulerPort,
    private val notifier: CycleNotifier,
    private val alerts: AlertLauncher,
    private val widget: WidgetUpdater,
    private val clock: Clock,
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
) {
    private val mutex = Mutex()
    private val _state = MutableStateFlow(CycleState())
    val state: StateFlow<CycleState> = _state.asStateFlow()

    /** Loads the persisted state into [state] without touching the system (e.g. at app start). */
    suspend fun loadState() = mutex.withLock { _state.value = store.current() }

    suspend fun start() = run { s, now, z, set -> CycleEngine.start(s, now, z, set) }
    suspend fun pause() = run { s, now, z, set -> CycleEngine.pause(s, now, z, set) }
    suspend fun resume() = run { s, now, z, set -> CycleEngine.resume(s, now, z, set) }
    suspend fun reset() = run { s, now, z, set -> CycleEngine.reset(s, now, z, set) }
    suspend fun stop() = run { s, now, z, set -> CycleEngine.stop(s, now, z, set) }

    /** Called by the alarm receiver. */
    suspend fun handleAlarm() = run { s, now, z, set -> CycleEngine.onAlarm(s, now, z, set) }

    /** Catches up on missed transitions and reschedules (boot, time change, app start). */
    suspend fun reconcile() = run { s, now, z, set -> CycleEngine.catchUp(s, now, z, set) }

    /** Republishes the ongoing notification and the widget (e.g. after a language change). */
    suspend fun refreshSystemUi() = mutex.withLock {
        val s = store.current()
        _state.value = s
        publishUi(s)
    }

    /** Assigns a completed focus block to a task and dismisses the phase-end notification. */
    suspend fun assignBlock(blockId: Long, taskId: Long?) {
        blocks.assign(blockId, taskId)
        notifier.clearPhaseEnd()
    }

    private suspend fun run(op: (CycleState, Long, ZoneId, AppSettings) -> EngineResult) = mutex.withLock {
        val settings = settingsRepository.current()
        val result = op(store.current(), clock.now(), zone(), settings)
        apply(result)
    }

    /** Post-operation sequence of doc-2 section 7. */
    private suspend fun apply(result: EngineResult) {
        // 1. save the state
        store.save(result.state)
        _state.value = result.state
        // 2. insert completed focus blocks (with their xp), remembering the ids
        val ids = result.completedFocusBlocks.map { blocks.insert(it.startedAt, it.endedAt, it.xp) }
        // 3. schedule or cancel the alarm
        val at = result.nextAlarmAt
        val kind = result.alarmKind
        if (at != null && kind != null) scheduler.schedule(at, kind) else scheduler.cancel()
        // 4-5. ongoing notification and widget
        publishUi(result.state)
        // 6. feedback: alert and phase-end notification
        result.feedback?.let { fb ->
            val index = fb.focusBlockToAssign?.let { result.completedFocusBlocks.indexOf(it) } ?: -1
            alerts.launch(fb)
            notifier.showPhaseEnd(fb, ids.getOrNull(index))
        }
    }

    private fun publishUi(state: CycleState) {
        if (state.phase == Phase.IDLE) notifier.clearOngoing() else notifier.showOngoing(state)
        widget.update(state)
    }
}
