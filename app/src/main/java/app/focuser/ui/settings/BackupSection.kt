package app.focuser.ui.settings

import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.focuser.R
import app.focuser.data.backup.BackupException
import app.focuser.data.backup.CsvDialect
import app.focuser.system.AppLanguage
import app.focuser.system.LanguageManager
import app.focuser.ui.rememberAppContainer
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Default export file name, e.g. focuser-backup-20261130.json (doc-1 5.5). */
fun backupFileName(date: LocalDate, extension: String): String =
    "focuser-backup-${date.format(DateTimeFormatter.BASIC_ISO_DATE)}.$extension"

/** Backup rows: export JSON, import JSON (after confirmation), export CSV. [onMessage] shows a Snackbar. */
@Composable
fun BackupSection(onMessage: (String) -> Unit) {
    val context = LocalContext.current
    val container = rememberAppContainer()
    val scope = rememberCoroutineScope()
    var pendingImport by remember { mutableStateOf<Uri?>(null) }

    val okExport = stringResource(R.string.backup_export_ok)
    val okCsv = stringResource(R.string.backup_csv_ok)
    val okImport = stringResource(R.string.backup_import_ok)
    val errExport = stringResource(R.string.backup_export_error)
    val errImport = stringResource(R.string.backup_import_error)

    fun exportTo(uri: Uri?, success: String, write: suspend (java.io.OutputStream) -> Unit) {
        if (uri == null) return
        scope.launch {
            try {
                val out = context.contentResolver.openOutputStream(uri, "wt") ?: error("no output stream")
                out.use { write(it) }
                onMessage(success)
            } catch (e: Exception) {
                Log.e("Focuser", "Backup export failed", e)
                onMessage(errExport)
            }
        }
    }

    val jsonLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
        exportTo(it, okExport) { out -> container.backupManager.exportJson(out) }
    }
    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) {
        exportTo(it, okCsv) { out ->
            val dialect = if (LanguageManager(context.applicationContext).current() == AppLanguage.ITALIAN) CsvDialect.IT else CsvDialect.EN
            container.backupManager.exportCsv(out, dialect)
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { pendingImport = it }

    ListItem(
        headlineContent = { Text(stringResource(R.string.backup_export_json)) },
        modifier = Modifier.clickable { jsonLauncher.launch(backupFileName(LocalDate.now(), "json")) },
    )
    ListItem(
        headlineContent = { Text(stringResource(R.string.backup_import_json)) },
        modifier = Modifier.clickable { importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
    )
    ListItem(
        headlineContent = { Text(stringResource(R.string.backup_export_csv)) },
        modifier = Modifier.clickable { csvLauncher.launch(backupFileName(LocalDate.now(), "csv").replace("-backup", "-blocks")) },
    )

    pendingImport?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text(stringResource(R.string.backup_import_confirm_title)) },
            text = { Text(stringResource(R.string.backup_import_confirm_body)) },
            confirmButton = {
                TextButton(onClick = {
                    pendingImport = null
                    scope.launch {
                        try {
                            val input = context.contentResolver.openInputStream(uri) ?: throw BackupException("no input stream")
                            input.use { container.backupManager.importJson(it) }
                            container.cycleController.reconcile()
                            onMessage(okImport)
                        } catch (e: Exception) {
                            Log.e("Focuser", "Backup import rejected", e)
                            onMessage(errImport)
                        }
                    }
                }) { Text(stringResource(R.string.backup_import_confirm_action)) }
            },
            dismissButton = { TextButton(onClick = { pendingImport = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}
