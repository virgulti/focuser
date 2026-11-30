package app.focuser.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.focuser.R
import app.focuser.data.db.TaskEntity
import app.focuser.data.repo.TaskNameError
import app.focuser.data.repo.TaskNameValidator
import app.focuser.ui.containerViewModel
import app.focuser.ui.theme.FocuserTheme

@Composable
fun taskNameErrorText(error: TaskNameError): String = when (error) {
    TaskNameError.EMPTY -> stringResource(R.string.task_error_empty)
    TaskNameError.TOO_LONG -> stringResource(R.string.task_error_too_long, TaskNameValidator.MAX_LENGTH)
    TaskNameError.DUPLICATE -> stringResource(R.string.task_error_duplicate)
}

/**
 * Bottom sheet wrapper. [onPick] receives the chosen/created task id, or null for "Remove assignment".
 * [onSkip] is called by "Skip" (defaults to [onDismiss]).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskPickerSheet(
    onPick: (Long?) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    hasAssignment: Boolean = false,
    onSkip: () -> Unit = onDismiss,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        TaskPickerContent(
            onPick = onPick,
            modifier = modifier,
            hasAssignment = hasAssignment,
            onSkip = onSkip,
        )
    }
}

/** Embeddable picker (e.g. inline in AlertActivity); owns its ViewModel. */
@Composable
fun TaskPickerContent(
    onPick: (Long?) -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
    hasAssignment: Boolean = false,
) {
    val vm = containerViewModel { TaskPickerViewModel(it.taskRepository) }
    val state by vm.state.collectAsState()
    TaskPickerBody(
        tasks = state.tasks,
        newName = state.newName,
        error = state.error,
        onNameChange = vm::onNameChange,
        onAdd = { vm.create { id -> onPick(id) } },
        onPick = onPick,
        onSkip = onSkip,
        hasAssignment = hasAssignment,
        modifier = modifier,
    )
}

/** Stateless UI of the picker. */
@Composable
fun TaskPickerBody(
    tasks: List<TaskEntity>,
    newName: String,
    error: TaskNameError?,
    onNameChange: (String) -> Unit,
    onAdd: () -> Unit,
    onPick: (Long?) -> Unit,
    onSkip: () -> Unit,
    hasAssignment: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.task_picker_title), style = MaterialTheme.typography.titleMedium)
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = newName,
                onValueChange = onNameChange,
                label = { Text(stringResource(R.string.task_picker_new_task)) },
                singleLine = true,
                isError = error != null,
                supportingText = error?.let { { Text(taskNameErrorText(it)) } },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onAdd() }),
                modifier = Modifier.weight(1f),
            )
            Button(onClick = onAdd, modifier = Modifier.padding(top = 8.dp)) {
                Text(stringResource(R.string.task_picker_add))
            }
        }
        LazyColumn(Modifier.weight(1f, fill = false)) {
            items(tasks, key = { it.id }) { task ->
                ListItem(
                    headlineContent = { Text(task.name) },
                    modifier = Modifier.fillMaxWidth().clickable { onPick(task.id) },
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            if (hasAssignment) {
                TextButton(onClick = { onPick(null) }) {
                    Text(stringResource(R.string.task_picker_remove))
                }
            }
            TextButton(onClick = onSkip) { Text(stringResource(R.string.task_picker_skip)) }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun TaskPickerBodyPreview() {
    FocuserTheme {
        TaskPickerBody(
            tasks = listOf(
                TaskEntity(id = 1, name = "Study", createdAt = 0),
                TaskEntity(id = 2, name = "Write report", createdAt = 0),
            ),
            newName = "Study",
            error = TaskNameError.DUPLICATE,
            onNameChange = {}, onAdd = {}, onPick = {}, onSkip = {},
            hasAssignment = true,
        )
    }
}
