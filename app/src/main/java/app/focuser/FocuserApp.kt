package app.focuser

import android.app.Application
import android.app.LocaleManager
import android.os.LocaleList
import app.focuser.system.notifications.NotificationChannels
import kotlinx.coroutines.launch

class FocuserApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // The app starts in English even on an Italian phone (doc-2 9-bis).
        val localeManager = getSystemService(LocaleManager::class.java)
        if (localeManager.applicationLocales.isEmpty) {
            localeManager.applicationLocales = LocaleList.forLanguageTags("en")
        }
        // Load the persisted cycle state so receivers and UI never see the default state.
        container.appScope.launch { container.cycleController.loadState() }
        NotificationChannels.create(this)
    }
}
