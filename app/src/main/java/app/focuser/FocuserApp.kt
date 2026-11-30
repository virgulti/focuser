package app.focuser

import android.app.Application
import android.app.LocaleManager
import android.os.LocaleList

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
        // TODO: create notification channels
    }
}
