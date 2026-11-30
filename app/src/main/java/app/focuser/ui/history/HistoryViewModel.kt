package app.focuser.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.focuser.core.Clock
import app.focuser.data.repo.FocusBlockRepository
import app.focuser.domain.CycleController
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HistoryUiState(
    val groups: List<DayGroup> = emptyList(),
    val onlyUnassigned: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModel(
    private val repo: FocusBlockRepository,
    private val controller: CycleController,
    private val clock: Clock,
    initialOnlyUnassigned: Boolean,
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
) : ViewModel() {
    private val pages = MutableStateFlow(1)
    private val onlyUnassigned = MutableStateFlow(initialOnlyUnassigned)

    val state: StateFlow<HistoryUiState> = combine(
        pages.flatMapLatest { repo.observeBlocksBetween(historyFrom(clock.now(), zone(), it), Long.MAX_VALUE) },
        onlyUnassigned,
    ) { blocks, only -> HistoryUiState(groupByDay(blocks, zone(), only), only) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryUiState(onlyUnassigned = initialOnlyUnassigned))

    fun loadMore() { pages.value += 1 }

    fun setOnlyUnassigned(value: Boolean) { onlyUnassigned.value = value }

    fun assign(blockId: Long, taskId: Long?) {
        viewModelScope.launch { controller.assignBlock(blockId, taskId) }
    }

    fun delete(blockId: Long) {
        viewModelScope.launch { repo.delete(blockId) }
    }
}
