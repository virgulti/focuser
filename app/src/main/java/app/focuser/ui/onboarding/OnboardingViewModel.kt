package app.focuser.ui.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.focuser.data.settings.SettingsRepository
import app.focuser.system.PermissionChecker
import app.focuser.system.PermissionState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class OnboardingViewModel(
    private val checker: PermissionChecker,
    private val settings: SettingsRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(checker.check())
    val state: StateFlow<PermissionState> = _state

    /** Recomputes the permission state (called from onResume). */
    fun refresh() {
        _state.value = checker.check()
    }

    fun complete(onDone: () -> Unit) {
        viewModelScope.launch {
            settings.setOnboardingCompleted()
            onDone()
        }
    }
}
