package app.focuser.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.focuser.data.settings.AppSettings
import app.focuser.data.settings.SettingsRepository
import app.focuser.domain.CycleController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val repo: SettingsRepository,
    private val controller: CycleController,
) : ViewModel() {
    /** Null until the first read of the DataStore. */
    val settings: StateFlow<AppSettings?> = repo.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _windowError = MutableStateFlow(false)

    /** True after a rejected day window (end not after start); cleared by the next accepted change. */
    val windowError: StateFlow<Boolean> = _windowError

    /** Applies [transform]; if it changes the schedule, the controller re-plans (doc-2 reconcile). */
    fun update(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            val old = repo.current()
            val next = transform(old)
            if (!isValidDayWindow(next.dayStart, next.dayEnd)) {
                _windowError.value = true
                return@launch
            }
            if (repo.update(transform)) {
                _windowError.value = false
                if (affectsSchedule(old, next)) controller.reconcile()
            }
        }
    }

    fun dismissWindowError() {
        _windowError.value = false
    }
}
