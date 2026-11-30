package app.focuser.system.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.util.Log
import app.focuser.FocuserApp
import app.focuser.LOG_TAG
import kotlinx.coroutines.launch

/** Widget provider: on any update request it reads the current state from the store and redraws. */
class FocuserWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val container = (context.applicationContext as FocuserApp).container
        val pending = goAsync()
        container.appScope.launch {
            try {
                val state = container.cycleStateStore.current()
                (container.widgetUpdater as FocuserWidgetUpdater).updateNow(state)
            } catch (e: Exception) {
                Log.e(LOG_TAG, "widget onUpdate failed", e)
            } finally {
                pending.finish()
            }
        }
    }
}
