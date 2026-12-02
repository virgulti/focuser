package app.focuser.ui.history

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import app.focuser.ui.components.FocuserFilterChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import app.focuser.R
import app.focuser.core.formatHhMm
import app.focuser.data.db.FocusBlockWithTask
import app.focuser.ui.components.TaskPickerSheet
import app.focuser.ui.containerViewModel
import java.time.ZoneId

/** History screen (doc-1 5.2): blocks grouped by day; tap to (re)assign, long press to delete. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HistoryScreen(onlyUnassigned: Boolean, modifier: Modifier = Modifier) {
    val vm = containerViewModel {
        HistoryViewModel(it.focusBlockRepository, it.cycleController, it.clock, onlyUnassigned)
    }
    val ui by vm.state.collectAsState()
    val locale = LocalConfiguration.current.locales[0]
    val zone = remember { ZoneId.systemDefault() }
    var picking by remember { mutableStateOf<FocusBlockWithTask?>(null) }
    var deleting by remember { mutableStateOf<FocusBlockWithTask?>(null) }

    Column(modifier.fillMaxSize()) {
        FocuserFilterChip(
            selected = ui.onlyUnassigned,
            onClick = { vm.setOnlyUnassigned(!ui.onlyUnassigned) },
            label = { Text(stringResource(R.string.history_only_unassigned)) },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
            if (ui.groups.isEmpty()) {
                item {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.history_empty))
                    }
                }
            }
            ui.groups.forEach { group ->
                stickyHeader(key = "h${group.date}") {
                    Surface(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceVariant) {
                        Text(
                            formatDayHeader(group.date, locale),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        )
                    }
                }
                items(group.blocks, key = { it.id }) { b ->
                    ListItem(
                        headlineContent = {
                            Text("${formatHhMm(b.startedAt, zone)}–${formatHhMm(b.endedAt, zone)}")
                        },
                        supportingContent = {
                            if (b.taskName != null) Text(b.taskName)
                            else Text(stringResource(R.string.history_unassigned), fontStyle = FontStyle.Italic)
                        },
                        trailingContent = {
                            Column(horizontalAlignment = Alignment.End) {
                                Text(stringResource(R.string.history_xp, b.effectiveXp))
                                Text(durationText(b), style = MaterialTheme.typography.bodySmall)
                            }
                        },
                        modifier = Modifier.combinedClickable(
                            onClick = { picking = b },
                            onLongClick = { deleting = b },
                        ),
                    )
                }
            }
            item {
                OutlinedButton(
                    onClick = vm::loadMore,
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                ) { Text(stringResource(R.string.history_load_more)) }
            }
        }
    }

    picking?.let { b ->
        TaskPickerSheet(
            onPick = { id -> vm.assign(b.id, id); picking = null },
            onDismiss = { picking = null },
            hasAssignment = b.taskId != null,
        )
    }
    deleting?.let { b ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.history_delete_title)) },
            text = { Text(stringResource(R.string.history_delete_text)) },
            confirmButton = {
                TextButton(onClick = { vm.delete(b.id); deleting = null }) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@Composable
private fun durationText(b: FocusBlockWithTask): String {
    val min = durationMinutes(b)
    return if (min > 0) stringResource(R.string.history_duration_min, min)
    else stringResource(R.string.history_duration_sec, ((b.endedAt - b.startedAt) / 1000L).toInt())
}
