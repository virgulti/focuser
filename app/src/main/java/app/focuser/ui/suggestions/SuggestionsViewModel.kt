package app.focuser.ui.suggestions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.focuser.data.db.BreakSuggestionEntity
import app.focuser.data.repo.SuggestionRepository
import app.focuser.domain.SuggestionError
import app.focuser.domain.validateSuggestion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Create/edit dialog: [editing] is null when creating. */
data class SuggestionDialogState(
    val editing: BreakSuggestionEntity? = null,
    val text: String = "",
    val error: SuggestionError? = null,
)

data class SuggestionsUiState(
    val items: List<BreakSuggestionEntity> = emptyList(),
    val dialog: SuggestionDialogState? = null,
    val pendingDelete: BreakSuggestionEntity? = null,
)

class SuggestionsViewModel(private val repo: SuggestionRepository) : ViewModel() {
    private val dialog = MutableStateFlow<SuggestionDialogState?>(null)
    private val pendingDelete = MutableStateFlow<BreakSuggestionEntity?>(null)

    val state: StateFlow<SuggestionsUiState> = combine(repo.observeAll(), dialog, pendingDelete) { i, d, p ->
        SuggestionsUiState(i, d, p)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SuggestionsUiState())

    fun openCreate() { dialog.value = SuggestionDialogState() }
    fun openEdit(s: BreakSuggestionEntity) { dialog.value = SuggestionDialogState(s, s.text) }
    fun dismissDialog() { dialog.value = null }
    fun onTextChange(text: String) { dialog.update { it?.copy(text = text, error = null) } }

    fun confirm() {
        val d = dialog.value ?: return
        val error = validateSuggestion(d.text)
        if (error != null) {
            dialog.update { it?.copy(error = error) }
            return
        }
        viewModelScope.launch {
            if (d.editing == null) repo.add(d.text) else repo.update(d.editing.copy(text = d.text.trim()))
            dialog.value = null
        }
    }

    fun setEnabled(s: BreakSuggestionEntity, enabled: Boolean) {
        viewModelScope.launch { repo.setEnabled(s.id, enabled) }
    }

    fun askDelete(s: BreakSuggestionEntity) { pendingDelete.value = s }
    fun cancelDelete() { pendingDelete.value = null }
    fun confirmDelete() {
        val s = pendingDelete.value ?: return
        pendingDelete.value = null
        viewModelScope.launch { repo.delete(s.id) }
    }
}
