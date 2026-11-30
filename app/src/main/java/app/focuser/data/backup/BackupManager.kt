package app.focuser.data.backup

import android.util.Log
import androidx.room.withTransaction
import app.focuser.core.Clock
import app.focuser.data.db.FocuserDatabase
import app.focuser.data.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream
import java.time.ZoneId

/** Export/import of the whole app state (doc-2 section 11). */
class BackupManager(
    private val db: FocuserDatabase,
    private val settings: SettingsRepository,
    private val clock: Clock,
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
) {
    suspend fun exportJson(out: OutputStream) = withContext(Dispatchers.IO) {
        val backup = buildBackup(
            settings.current(),
            db.taskDao().getAll(),
            db.focusBlockDao().getAll(),
            db.breakSuggestionDao().getAll(),
            clock.now(), zone(),
        )
        out.write(BackupJson.encode(backup).toByteArray(Charsets.UTF_8))
        out.flush()
    }

    suspend fun exportCsv(out: OutputStream, dialect: CsvDialect) = withContext(Dispatchers.IO) {
        val names = db.taskDao().getAll().associate { it.id to it.name }
        val blocks = db.focusBlockDao().getAll()
            .map { CsvBlock(it.startedAt, it.endedAt, it.xp, it.taskId?.let(names::get)) }
        out.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
        out.write(buildCsv(blocks, dialect, zone()).toByteArray(Charsets.UTF_8))
        out.flush()
    }

    /**
     * Replaces all data. Parsing and validation happen before touching anything; the DB part is a single
     * transaction, so a failure rolls back. Throws [BackupException] on invalid input.
     */
    suspend fun importJson(input: InputStream) = withContext(Dispatchers.IO) {
        val text = try {
            input.readBytes().toString(Charsets.UTF_8)
        } catch (e: java.io.IOException) {
            throw BackupException("Cannot read file", e)
        }
        val data = BackupJson.decode(text).toRestored()
        try {
            db.withTransaction {
                db.focusBlockDao().deleteAll()
                db.taskDao().deleteAll()
                db.breakSuggestionDao().deleteAll()
                db.taskDao().insertAll(data.tasks)
                db.focusBlockDao().insertAll(data.blocks)
                db.breakSuggestionDao().insertAll(data.suggestions)
            }
        } catch (e: Exception) {
            Log.e("Focuser", "Backup import failed", e)
            throw BackupException("Database error", e)
        }
        settings.update { data.settings }
        Unit
    }
}
