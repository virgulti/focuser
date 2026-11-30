package app.focuser.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** Settings screen. TASK-26 only provides the language section; TASK-21 adds the rest below it. */
@Composable
fun SettingsScreen() {
    Column(Modifier.fillMaxSize()) {
        LanguageSection()
    }
}
