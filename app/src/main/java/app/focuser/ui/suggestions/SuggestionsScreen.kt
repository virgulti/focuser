package app.focuser.ui.suggestions

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.focuser.R
import app.focuser.domain.SUGGESTION_MAX_LENGTH
import app.focuser.domain.SuggestionError
import app.focuser.ui.containerViewModel

/** Break suggestions screen (doc-1 5.4): list with enable switch, tap to edit, delete with confirmation, FAB add. */
@Composable
fun SuggestionsScreen(modifier: Modifier = Modifier) {
    val vm = containerViewModel { SuggestionsViewModel(it.suggestionRepository) }
    val state by vm.state.collectAsState()

    Box(modifier.fillMaxSize()) {
        if (state.items.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.suggestions_empty))
            }
        } else {
            LazyColumn(contentPadding = PaddingValues(bottom = 88.dp)) {
                items(state.items, key = { it.id }) { s ->
                    ListItem(
                        headlineContent = { Text(s.text) },
                        modifier = Modifier.clickable { vm.openEdit(s) },
                        trailingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Switch(checked = s.enabled, onCheckedChange = { vm.setEnabled(s, it) })
                                IconButton(onClick = { vm.askDelete(s) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.action_delete))
                                }
                            }
                        },
                    )
                    HorizontalDivider()
                }
            }
        }
        FloatingActionButton(
            onClick = vm::openCreate,
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        ) {
            Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.suggestions_add))
        }
    }

    state.dialog?.let { d ->
        AlertDialog(
            onDismissRequest = vm::dismissDialog,
            title = {
                Text(stringResource(if (d.editing == null) R.string.suggestions_add else R.string.suggestions_edit_title))
            },
            text = {
                OutlinedTextField(
                    value = d.text,
                    onValueChange = vm::onTextChange,
                    label = { Text(stringResource(R.string.suggestions_field)) },
                    isError = d.error != null,
                    supportingText = {
                        Text(
                            when (d.error) {
                                SuggestionError.EMPTY -> stringResource(R.string.suggestion_error_empty)
                                SuggestionError.TOO_LONG ->
                                    stringResource(R.string.suggestion_error_too_long, SUGGESTION_MAX_LENGTH)
                                null -> "${d.text.length}/$SUGGESTION_MAX_LENGTH"
                            },
                        )
                    },
                )
            },
            confirmButton = { TextButton(onClick = vm::confirm) { Text(stringResource(R.string.action_save)) } },
            dismissButton = { TextButton(onClick = vm::dismissDialog) { Text(stringResource(R.string.action_cancel)) } },
        )
    }

    state.pendingDelete?.let { s ->
        AlertDialog(
            onDismissRequest = vm::cancelDelete,
            title = { Text(stringResource(R.string.suggestions_delete_title)) },
            text = { Text(s.text) },
            confirmButton = { TextButton(onClick = vm::confirmDelete) { Text(stringResource(R.string.action_delete)) } },
            dismissButton = { TextButton(onClick = vm::cancelDelete) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}
