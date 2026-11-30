package app.focuser.ui.navigation

import androidx.annotation.StringRes
import app.focuser.R

/** Navigation routes (doc-2 §9). */
object Routes {
    const val DASHBOARD = "dashboard"
    const val HISTORY = "history"
    const val ARG_ONLY_UNASSIGNED = "onlyUnassigned"
    const val HISTORY_PATTERN = "history?$ARG_ONLY_UNASSIGNED={$ARG_ONLY_UNASSIGNED}"

    fun history(onlyUnassigned: Boolean = false) = "history?$ARG_ONLY_UNASSIGNED=$onlyUnassigned"
    const val TASKS = "tasks"
    const val SUGGESTIONS = "suggestions"
    const val SETTINGS = "settings"
    const val ONBOARDING = "onboarding"
}

/** Entries of the overflow menu in the dashboard TopAppBar. */
enum class MenuDestination(val route: String, @StringRes val titleRes: Int) {
    HISTORY(Routes.HISTORY, R.string.screen_history),
    TASKS(Routes.TASKS, R.string.screen_tasks),
    SUGGESTIONS(Routes.SUGGESTIONS, R.string.screen_suggestions),
    SETTINGS(Routes.SETTINGS, R.string.screen_settings),
}

@StringRes
fun titleForRoute(route: String?): Int = when (route?.substringBefore('?')) {
    Routes.HISTORY -> R.string.screen_history
    Routes.TASKS -> R.string.screen_tasks
    Routes.SUGGESTIONS -> R.string.screen_suggestions
    Routes.SETTINGS -> R.string.screen_settings
    Routes.ONBOARDING -> R.string.screen_onboarding
    else -> R.string.screen_dashboard
}
