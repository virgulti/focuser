package app.focuser

import android.content.Context
import app.focuser.core.Clock
import app.focuser.core.SystemClock
import app.focuser.data.db.FocuserDatabase
import app.focuser.data.repo.FocusBlockRepository
import app.focuser.data.repo.SuggestionRepository
import app.focuser.data.repo.TaskRepository
import app.focuser.data.settings.SettingsRepository
import androidx.datastore.preferences.preferencesDataStore

private val Context.settingsDataStore by preferencesDataStore(name = "settings")

class AppContainer(val context: Context) {
    val clock: Clock = SystemClock()

    val database: FocuserDatabase by lazy { FocuserDatabase.create(context) }
    val taskRepository: TaskRepository by lazy { TaskRepository(database.taskDao(), clock) }
    val focusBlockRepository: FocusBlockRepository by lazy { FocusBlockRepository(database.focusBlockDao()) }
    val suggestionRepository: SuggestionRepository by lazy { SuggestionRepository(database.breakSuggestionDao(), clock) }

    val settingsRepository: SettingsRepository by lazy { SettingsRepository(context.settingsDataStore) }

    // TODO: CycleStateStore (DataStore)
    // TODO: AlarmScheduler, CycleController
}
