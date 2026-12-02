package app.focuser.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.focuser.core.Clock
import app.focuser.data.cycle.CycleState
import app.focuser.data.db.BreakSuggestionEntity
import app.focuser.data.db.TaskStat
import app.focuser.data.repo.SuggestionRepository
import app.focuser.data.repo.FocusBlockRepository
import app.focuser.data.settings.AppSettings
import app.focuser.data.settings.SettingsRepository
import app.focuser.domain.CycleController
import app.focuser.domain.DailySummary
import app.focuser.domain.SummaryBlock
import app.focuser.domain.dailySummary
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.ZoneId

data class DashboardUiState(
    val cycle: CycleState = CycleState(),
    val settings: AppSettings = AppSettings(),
    val filter: StatsFilter = StatsFilter.TODAY,
    val stats: List<TaskStat> = emptyList(),
    val unassigned: Int = 0,
    val enabledSuggestions: List<BreakSuggestionEntity> = emptyList(),
    val today: DailySummary = DailySummary(0, 0, null),
)

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModel(
    private val controller: CycleController,
    private val settingsRepository: SettingsRepository,
    blocks: FocusBlockRepository,
    private val clock: Clock,
    suggestions: SuggestionRepository,
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
) : ViewModel() {
    private val filter = MutableStateFlow(StatsFilter.TODAY)

    private val period = filter.flatMapLatest { f ->
        val from = filterFrom(f, clock.now(), zone())
        combine(blocks.observeStats(from), blocks.observeUnassignedCount(from)) { s, u -> Pair(s, u) }
    }

    // Bumped when the app returns to the foreground so the start of "today" is recomputed after midnight.
    private val dayTick = MutableStateFlow(0)

    private val today = dayTick.flatMapLatest {
        blocks.observeBlocksBetween(filterFrom(StatsFilter.TODAY, clock.now(), zone()), Long.MAX_VALUE)
            .map { list -> dailySummary(list.map { SummaryBlock(it.xp, it.weight) }) }
    }

    val state: StateFlow<DashboardUiState> = combine(
        combine(controller.state, settingsRepository.settings, filter, period) { cycle, settings, f, p ->
            DashboardUiState(cycle, settings, f, p.first, p.second)
        },
        suggestions.observeEnabled(), today,
    ) { base, ideas, summary ->
        base.copy(enabledSuggestions = ideas, today = summary)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DashboardUiState())

    init {
        viewModelScope.launch { controller.loadState() }
    }

    fun refreshDay() { dayTick.value++ }
    fun setFilter(f: StatsFilter) { filter.value = f }
    fun start() { viewModelScope.launch { controller.start() } }
    fun pause() { viewModelScope.launch { controller.pause() } }
    fun resume() { viewModelScope.launch { controller.resume() } }
    fun reset() { viewModelScope.launch { controller.reset() } }
    fun stop() { viewModelScope.launch { controller.stop() } }
    fun toggleSilent() {
        viewModelScope.launch { settingsRepository.update { it.copy(silentMode = !it.silentMode) } }
    }
}
