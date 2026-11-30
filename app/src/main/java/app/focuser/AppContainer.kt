package app.focuser

import android.content.Context
import app.focuser.core.Clock
import app.focuser.core.SystemClock

class AppContainer(val context: Context) {
    val clock: Clock = SystemClock()

    // TODO: FocuserDatabase and repositories (data/db, data/repo)
    // TODO: SettingsRepository, CycleStateStore (DataStore)
    // TODO: AlarmScheduler, CycleController
}
