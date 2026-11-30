package app.focuser.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.focuser.R
import app.focuser.system.AppLanguage
import app.focuser.system.LanguageManager
import app.focuser.system.notifications.NotificationChannels
import app.focuser.ui.rememberAppContainer
import kotlinx.coroutines.launch

/** Language row + single-choice dialog. Reusable as the first item of the Settings screen (TASK-21). */
@Composable
fun LanguageSection(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val container = rememberAppContainer()
    val manager = remember { LanguageManager(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var showDialog by remember { mutableStateOf(false) }
    val current = manager.current()

    ListItem(
        headlineContent = { Text(stringResource(R.string.settings_language)) },
        supportingContent = { Text(current.nativeName) },
        modifier = modifier.clickable { showDialog = true },
    )

    if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text(stringResource(R.string.settings_language)) },
            text = {
                androidx.compose.foundation.layout.Column {
                    AppLanguage.entries.forEach { lang ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showDialog = false
                                    if (lang != current) {
                                        manager.set(lang)
                                        NotificationChannels.create(context.applicationContext)
                                        scope.launch { container.cycleController.refreshSystemUi() }
                                    }
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = lang == current, onClick = null)
                            Text(lang.nativeName, Modifier.padding(start = 12.dp))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDialog = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}
