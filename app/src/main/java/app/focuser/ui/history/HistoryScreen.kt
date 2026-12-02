package app.focuser.ui.history

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import app.focuser.ui.components.FocuserFilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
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
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                formatDayHeader(group.date, locale),
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f),
                            )
                            // Hidden with the "Only unassigned" filter: it would always read 0.
                            if (!ui.onlyUnassigned) {
                                Text(
                                    stringResource(R.string.history_day_xp, group.totalXp),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
                itemsIndexed(group.blocks, key = { _, b -> b.id }) { i, b ->
                    // Divider between blocks of the same day, like the Dashboard ranking (inset to the text).
                    if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 8.dp))
                    // One line: task, time range, duration, XP on the right; 48dp min height (touch target).
                    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .combinedClickable(onClick = { picking = b }, onLongClick = { deleting = b })
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (b.taskName != null) {
                            Text(
                                b.taskName, style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                            )
                        } else {
                            Text(
                                stringResource(R.string.history_unassigned), style = MaterialTheme.typography.bodyLarge,
                                fontStyle = FontStyle.Italic, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Text(
                            "${formatHhMm(b.startedAt, zone)}–${formatHhMm(b.endedAt, zone)}",
                            style = MaterialTheme.typography.bodyMedium, color = secondary,
                        )
                        Text(
                            durationText(b), style = MaterialTheme.typography.bodyMedium, color = secondary,
                            textAlign = TextAlign.End, modifier = Modifier.widthIn(min = 44.dp),
                        )
                        Text(
                            stringResource(R.string.history_xp, b.effectiveXp),
                            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.End, modifier = Modifier.widthIn(min = 56.dp),
                        )
                    }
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
