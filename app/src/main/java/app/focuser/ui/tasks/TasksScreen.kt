package app.focuser.ui.tasks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import app.focuser.R
import app.focuser.data.db.TaskWithXp
import app.focuser.domain.MAX_WEIGHT
import app.focuser.domain.MIN_WEIGHT
import app.focuser.ui.components.taskNameErrorText
import app.focuser.ui.containerViewModel
import app.focuser.ui.theme.weightColor
import app.focuser.ui.theme.weightStrokeColor
import java.util.Locale
import kotlin.math.roundToInt

/** Tasks screen (doc-1 §5.3): list with always-count and XP, create/rename/archive. */
@Composable
fun TasksScreen(modifier: Modifier = Modifier) {
    val vm = containerViewModel { TasksViewModel(it.taskRepository) }
    val state by vm.state.collectAsState()
    val locale = LocalConfiguration.current.locales[0]

    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(stringResource(R.string.tasks_show_archived))
                Switch(checked = state.showArchived, onCheckedChange = vm::setShowArchived)
            }
            if (state.tasks.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.tasks_empty))
                }
            } else {
                LazyColumn(contentPadding = PaddingValues(bottom = 88.dp)) {
                    items(state.tasks, key = { it.id }) { task ->
                        TaskRow(
                            task = task,
                            locale = locale,
                            onRename = { vm.openRename(task) },
                            onWeight = { vm.openWeight(task) },
                            onArchive = { vm.setArchived(task, !task.archived) },
                        )
                    }
                }
            }
        }
        FloatingActionButton(
            onClick = vm::openCreate,
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        ) {
            Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.tasks_add))
        }
    }

    state.dialog?.let { d ->
        AlertDialog(
            onDismissRequest = vm::dismissDialog,
            title = {
                Text(stringResource(if (d.renamingId == null) R.string.tasks_add else R.string.tasks_rename_title))
            },
            text = {
                Column {
                    OutlinedTextField(
                        value = d.name,
                        onValueChange = vm::onNameChange,
                        label = { Text(stringResource(R.string.task_picker_new_task)) },
                        singleLine = true,
                        isError = d.error != null,
                        supportingText = d.error?.let { { Text(taskNameErrorText(it)) } },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { vm.confirm() }),
                    )
                    if (d.renamingId == null) {
                        WeightSlider(d.weight, vm::onWeightChange, Modifier.padding(top = 16.dp))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = vm::confirm) {
                    Text(stringResource(if (d.renamingId == null) R.string.task_picker_add else R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = vm::dismissDialog) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    state.weightDialog?.let { w ->
        AlertDialog(
            onDismissRequest = vm::dismissWeight,
            title = { Text(stringResource(R.string.tasks_weight_title, w.taskName)) },
            text = { WeightSlider(w.weight, vm::onDialogWeightChange) },
            confirmButton = {
                TextButton(onClick = vm::confirmWeight) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = {
                TextButton(onClick = vm::dismissWeight) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

/** Weight 0..10 slider with the current value visible and an explanatory hint. */
@Composable
private fun WeightSlider(weight: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(stringResource(R.string.tasks_weight_value, weight), style = MaterialTheme.typography.titleMedium)
        Slider(
            value = weight.toFloat(),
            onValueChange = { onChange(it.roundToInt()) },
            valueRange = MIN_WEIGHT.toFloat()..MAX_WEIGHT.toFloat(),
            steps = MAX_WEIGHT - MIN_WEIGHT - 1,
        )
        Text(
            stringResource(R.string.tasks_weight_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TaskRow(
    task: TaskWithXp,
    locale: Locale,
    onRename: () -> Unit,
    onWeight: () -> Unit,
    onArchive: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val muted = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
    ListItem(
        // Fixed-width badge on the left: names and subtitles line up in one column.
        leadingContent = { WeightBadge(task.weight, dimmed = task.archived) },
        headlineContent = {
            Text(
                task.name,
                color = if (task.archived) muted else MaterialTheme.colorScheme.onSurface,
                textDecoration = if (task.archived) TextDecoration.LineThrough else null,
            )
        },
        supportingContent = {
            val base = pluralStringResource(R.plurals.tasks_blocks_always, task.blocks, task.blocks)
            Text(
                if (task.archived) "$base · ${stringResource(R.string.tasks_archived_tag)}" else base,
                color = if (task.archived) muted else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = if (task.archived) MaterialTheme.colorScheme.surfaceVariant
                    else MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        stringResource(R.string.tasks_xp_badge, formatXp(task.xp, locale)),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (task.archived) muted else MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
                Box {
                    IconButton(onClick = { menu = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.action_more))
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.tasks_menu_rename)) },
                            onClick = { menu = false; onRename() },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.tasks_menu_weight)) },
                            onClick = { menu = false; onWeight() },
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    stringResource(
                                        if (task.archived) R.string.tasks_menu_restore else R.string.tasks_menu_archive
                                    )
                                )
                            },
                            onClick = { menu = false; onArchive() },
                        )
                    }
                }
            }
        },
    )
}

/**
 * Weight badge left of the task name: background = the task's Dashboard tile color, number in white
 * with a 1dp outline in the band's accent (blue 6-10, orange 1-5, red 0).
 */
@Composable
private fun WeightBadge(weight: Int, dimmed: Boolean) {
    val primary = MaterialTheme.colorScheme.primary
    val desc = stringResource(R.string.tasks_weight_value, weight)
    Surface(
        shape = RoundedCornerShape(percent = 50),
        color = weightColor(weight, primary),
        modifier = Modifier.alpha(if (dimmed) 0.5f else 1f).semantics { contentDescription = desc },
    ) {
        // Same width for every weight (fits "10"); shorter values are centered.
        Box(
            Modifier.defaultMinSize(minWidth = 32.dp).padding(horizontal = 4.dp, vertical = 2.dp),
            contentAlignment = Alignment.Center,
        ) {
            OutlinedText(
                weight.toString(),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                fill = Color.White,
                stroke = weightStrokeColor(weight, primary),
            )
        }
    }
}

/**
 * Text with an outline: a stroked copy underneath and the filled text on top. The stroke is drawn
 * 2x [outline] wide and centered on the glyph edge, so [outline] stays visible outside the letters.
 */
@Composable
private fun OutlinedText(text: String, style: TextStyle, fill: Color, stroke: Color, outline: Dp = 1.dp) {
    val strokePx = with(LocalDensity.current) { (outline * 2).toPx() }
    Box(contentAlignment = Alignment.Center) {
        Text(
            text,
            color = stroke,
            style = style.copy(drawStyle = Stroke(width = strokePx, join = StrokeJoin.Round)),
        )
        Text(text, color = fill, style = style)
    }
}
