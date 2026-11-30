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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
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

    val state: StateFlow<DashboardUiState> = combine(
        controller.state, settingsRepository.settings, filter, period, suggestions.observeEnabled(),
    ) { cycle, settings, f, (stats, unassigned), ideas ->
        DashboardUiState(cycle, settings, f, stats, unassigned, ideas)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DashboardUiState())

    init {
        viewModelScope.launch { controller.loadState() }
    }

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
