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
import app.focuser.data.cycle.CycleStateStore
import app.focuser.domain.CycleController
import app.focuser.system.AlarmScheduler
import app.focuser.system.PermissionChecker
import app.focuser.system.alert.ServiceAlertLauncher
import app.focuser.system.notifications.OngoingNotification
import app.focuser.system.notifications.PhaseEndNotification
import app.focuser.system.widget.FocuserWidgetUpdater
import app.focuser.ui.dashboard.nextStartMillis
import app.focuser.domain.pickSuggestions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

private val Context.settingsDataStore by preferencesDataStore(name = "settings")
private val Context.cycleDataStore by preferencesDataStore(name = "cycle_state")

class AppContainer(val context: Context) {
    val clock: Clock = SystemClock()

    val database: FocuserDatabase by lazy { FocuserDatabase.create(context) }
    val taskRepository: TaskRepository by lazy { TaskRepository(database.taskDao(), clock) }
    val focusBlockRepository: FocusBlockRepository by lazy { FocusBlockRepository(database.focusBlockDao()) }
    val suggestionRepository: SuggestionRepository by lazy { SuggestionRepository(database.breakSuggestionDao(), clock) }

    val backupManager: app.focuser.data.backup.BackupManager by lazy {
        app.focuser.data.backup.BackupManager(database, settingsRepository, clock)
    }

    val settingsRepository: SettingsRepository by lazy { SettingsRepository(context.settingsDataStore) }

    /** Application-wide scope for work that must outlive any screen. */
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val cycleStateStore: CycleStateStore by lazy { CycleStateStore(context.cycleDataStore) }

    // System ports: alarm, notification and alert launcher are real (TASK-9..11); the widget is real (TASK-22).
    val alarmScheduler by lazy { AlarmScheduler(context) }
    val cycleNotifier by lazy {
        OngoingNotification(
            context,
            PhaseEndNotification(
                context, appScope, settingsRepository, taskRepository::topTasks,
                stateProvider = { cycleController.state.value },
                firstSuggestion = { seed -> pickSuggestions(suggestionRepository.observeEnabled().first(), seed).firstOrNull()?.text },
            ),
        )
    }
    val permissionChecker by lazy { PermissionChecker(context) }
    val alertLauncher by lazy { ServiceAlertLauncher(context) }
    val widgetUpdater by lazy {
        FocuserWidgetUpdater(context, appScope, nowProvider = { clock.now() }) {
            nextStartMillis(cycleStateStore.current(), settingsRepository.current(), clock.now(), java.time.ZoneId.systemDefault())
        }
    }

    val cycleController: CycleController by lazy {
        CycleController(
            cycleStateStore, settingsRepository, focusBlockRepository,
            alarmScheduler, cycleNotifier, alertLauncher, widgetUpdater, clock,
        )
    }
}
