package app.focuser.ui.tasks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.focuser.data.db.TaskWithXp
import app.focuser.data.repo.TaskNameError
import app.focuser.data.repo.TaskRepository
import app.focuser.domain.DEFAULT_WEIGHT
import app.focuser.domain.MAX_WEIGHT
import app.focuser.domain.MIN_WEIGHT
import app.focuser.ui.components.taskNameErrorOf
import java.text.NumberFormat
import java.util.Locale
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** XP formatted with the grouping of [locale] (e.g. 1,240 / 1.240). */
fun formatXp(xp: Int, locale: Locale): String = NumberFormat.getIntegerInstance(locale).format(xp)

/** Keeps a slider value inside the allowed weight range. */
fun clampWeight(value: Int): Int = value.coerceIn(MIN_WEIGHT, MAX_WEIGHT)

/** Create/rename dialog: [renamingId] is null when creating. */
data class TaskDialogState(
    val renamingId: Long? = null,
    val name: String = "",
    val error: TaskNameError? = null,
    val weight: Int = DEFAULT_WEIGHT,
)

/** Dialog to change the weight of an existing task. */
data class WeightDialogState(val taskId: Long, val taskName: String, val weight: Int)

data class TasksUiState(
    val tasks: List<TaskWithXp> = emptyList(),
    val showArchived: Boolean = false,
    val dialog: TaskDialogState? = null,
    val weightDialog: WeightDialogState? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class TasksViewModel(private val repo: TaskRepository) : ViewModel() {
    private val showArchived = MutableStateFlow(false)
    private val dialog = MutableStateFlow<TaskDialogState?>(null)
    private val weightDialog = MutableStateFlow<WeightDialogState?>(null)

    val state: StateFlow<TasksUiState> = combine(
        showArchived.flatMapLatest { repo.observeActiveWithXp(it) },
        showArchived,
        dialog,
        weightDialog,
    ) { tasks, archived, d, w -> TasksUiState(tasks, archived, d, w) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TasksUiState())

    fun setShowArchived(value: Boolean) { showArchived.value = value }

    fun openCreate() { dialog.value = TaskDialogState() }

    fun openRename(task: TaskWithXp) { dialog.value = TaskDialogState(task.id, task.name) }

    fun dismissDialog() { dialog.value = null }

    fun onWeightChange(weight: Int) {
        val w = clampWeight(weight)
        dialog.update { it?.copy(weight = w) }
    }

    fun openWeight(task: TaskWithXp) { weightDialog.value = WeightDialogState(task.id, task.name, task.weight) }

    fun dismissWeight() { weightDialog.value = null }

    fun onDialogWeightChange(weight: Int) { weightDialog.update { it?.copy(weight = clampWeight(weight)) } }

    fun confirmWeight() {
        val d = weightDialog.value ?: return
        viewModelScope.launch {
            repo.setWeight(d.taskId, d.weight)
            weightDialog.value = null
        }
    }

    fun onNameChange(name: String) { dialog.update { it?.copy(name = name, error = null) } }

    fun confirm() {
        val d = dialog.value ?: return
        viewModelScope.launch {
            val result = if (d.renamingId == null) repo.create(d.name, d.weight).map { } else repo.rename(d.renamingId, d.name)
            if (result.isSuccess) {
                dialog.value = null
            } else {
                dialog.update { it?.copy(error = taskNameErrorOf(result.exceptionOrNull())) }
            }
        }
    }

    fun setArchived(task: TaskWithXp, archived: Boolean) {
        viewModelScope.launch { repo.setArchived(task.id, archived) }
    }
}
