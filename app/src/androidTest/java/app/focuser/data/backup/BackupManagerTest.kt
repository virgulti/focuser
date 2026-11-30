package app.focuser.data.backup

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.focuser.core.Clock
import app.focuser.data.db.BreakSuggestionEntity
import app.focuser.data.db.FocusBlockEntity
import app.focuser.data.db.FocuserDatabase
import app.focuser.data.db.TaskEntity
import app.focuser.data.settings.SettingsRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(AndroidJUnit4::class)
class BackupManagerTest {
    private lateinit var db: FocuserDatabase
    private lateinit var settings: SettingsRepository
    private lateinit var manager: BackupManager
    private lateinit var file: File

    @Before fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, FocuserDatabase::class.java).build()
        file = File.createTempFile("settings", ".preferences_pb", context.cacheDir)
        file.delete()
        settings = SettingsRepository(PreferenceDataStoreFactory.create { file })
        manager = BackupManager(db, settings, object : Clock { override fun now() = 1_700_000_000_000 })
    }

    @After fun tearDown() {
        db.close()
        file.delete()
    }

    private suspend fun seed() {
        val t = db.taskDao().insert(TaskEntity(name = "Alpha", createdAt = 1))
        db.focusBlockDao().insert(FocusBlockEntity(startedAt = 10, endedAt = 20, taskId = t, xp = 20))
        db.focusBlockDao().insert(FocusBlockEntity(startedAt = 30, endedAt = 40, taskId = null, xp = 15))
        db.breakSuggestionDao().insert(BreakSuggestionEntity(text = "Walk", createdAt = 2))
        settings.update { it.copy(focusMinutes = 33) }
    }

    private suspend fun export(): ByteArray = ByteArrayOutputStream().also { manager.exportJson(it) }.toByteArray()

    @Test fun exportThenImportRestoresStateWithSameIdsAndXp() = runBlocking {
        seed()
        val bytes = export()
        db.taskDao().insert(TaskEntity(name = "Extra", createdAt = 5))
        db.focusBlockDao().deleteAll()
        settings.update { it.copy(focusMinutes = 50) }

        manager.importJson(ByteArrayInputStream(bytes))

        assertEquals(listOf("Alpha"), db.taskDao().getAll().map { it.name })
        assertEquals(listOf(20, 15), db.focusBlockDao().getAll().map { it.xp })
        assertEquals(1, db.breakSuggestionDao().getAll().size)
        assertEquals(33, settings.current().focusMinutes)
        assertEquals(bytes.toString(Charsets.UTF_8).substringAfter("\"settings\""), export().toString(Charsets.UTF_8).substringAfter("\"settings\""))
    }

    @Test fun invalidFileLeavesDataIntact() = runBlocking {
        seed()
        assertThrows(BackupException::class.java) {
            runBlocking { manager.importJson(ByteArrayInputStream("{\"version\":1,\"oops\":true}".toByteArray())) }
        }
        assertEquals(1, db.taskDao().getAll().size)
        assertEquals(2, db.focusBlockDao().getAll().size)
        assertEquals(33, settings.current().focusMinutes)
    }

    @Test fun duplicateIdsRejectedAndDataIntact() = runBlocking {
        seed()
        val bad = BackupJson.decode(String(export()))
        val text = BackupJson.encode(bad.copy(suggestions = bad.suggestions + bad.suggestions)) // duplicate ids
        assertThrows(BackupException::class.java) {
            runBlocking { manager.importJson(ByteArrayInputStream(text.toByteArray())) }
        }
        assertEquals(1, db.taskDao().getAll().size)
    }
}
