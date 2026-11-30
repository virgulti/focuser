package app.focuser.ui.components

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.focuser.data.db.TaskEntity
import app.focuser.data.repo.TaskNameError
import app.focuser.data.repo.TaskNameException
import app.focuser.data.repo.TaskRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Maps a failure of [TaskRepository.create] to a validation error, or null if it is another failure. */
fun taskNameErrorOf(t: Throwable?): TaskNameError? = (t as? TaskNameException)?.error

data class TaskPickerState(
    val tasks: List<TaskEntity> = emptyList(),
    val newName: String = "",
    val error: TaskNameError? = null,
)

/** State holder of the task picker: active tasks ordered by usage + creation of new tasks. */
class TaskPickerViewModel(private val repo: TaskRepository) : ViewModel() {
    private val _state = MutableStateFlow(TaskPickerState())
    val state: StateFlow<TaskPickerState> = _state

    init {
        reload()
    }

    private fun reload() {
        viewModelScope.launch {
            val tasks = repo.topTasks(Int.MAX_VALUE)
            _state.value = _state.value.copy(tasks = tasks)
        }
    }

    fun onNameChange(name: String) {
        _state.value = _state.value.copy(newName = name, error = null)
    }

    /** Creates the task from the current text; on success clears the field and calls [onCreated] with the new id. */
    fun create(onCreated: (Long) -> Unit) {
        val name = _state.value.newName
        viewModelScope.launch {
            val result = repo.create(name)
            val id = result.getOrNull()
            if (id != null) {
                _state.value = _state.value.copy(newName = "", error = null)
                reload()
                onCreated(id)
            } else {
                _state.value = _state.value.copy(error = taskNameErrorOf(result.exceptionOrNull()))
            }
        }
    }
}
