package app.focuser.data.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FocuserDatabaseTest {
    private lateinit var context: Context
    private lateinit var db: FocuserDatabase

    @Before fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, FocuserDatabase::class.java).build()
    }

    @After fun tearDown() = db.close()

    private suspend fun task(name: String) = db.taskDao().insert(TaskEntity(name = name, createdAt = 0))
    private suspend fun block(taskId: Long?, start: Long, xp: Int = 25) =
        db.focusBlockDao().insert(FocusBlockEntity(startedAt = start, endedAt = start + 1000, taskId = taskId, xp = xp))

    @Test fun seedCreatesThreeTablesAndFiveSuggestions() = runBlocking {
        val seeded = Room.inMemoryDatabaseBuilder(context, FocuserDatabase::class.java)
            .addCallback(FocuserDatabase.seedCallback(context)).build()
        try {
            assertEquals(5, seeded.breakSuggestionDao().observeAll().first().size)
            assertEquals(5, seeded.breakSuggestionDao().observeEnabled().first().size)
            val c = seeded.openHelper.readableDatabase.query(
                "SELECT name FROM sqlite_master WHERE type='table' AND name IN ('tasks','focus_blocks','break_suggestions')"
            )
            assertEquals(3, c.count)
            c.close()
        } finally {
            seeded.close()
        }
    }

    @Test fun statsOrderByBlocksThenNameAndExcludeUnassigned() = runBlocking {
        val a = task("beta"); val b = task("Alpha"); val c = task("Gamma")
        block(a, 1); block(a, 2)
        block(b, 3); block(b, 4)
        block(c, 5)
        block(null, 6)
        val stats = db.focusBlockDao().observeStats(0).first()
        assertEquals(listOf("Alpha", "beta", "Gamma"), stats.map { it.name })
        assertEquals(listOf(2, 2, 1), stats.map { it.blocks })
        assertEquals(1, db.focusBlockDao().countUnassigned(0).first())
        assertEquals(1, db.focusBlockDao().observeStats(5).first().size)
    }

    @Test fun deletingTaskKeepsBlocksWithNullTask() = runBlocking {
        val t = task("T")
        val id = block(t, 1)
        db.openHelper.writableDatabase.execSQL("DELETE FROM tasks WHERE id = $t")
        val blocks = db.focusBlockDao().observeBlocksBetween(0, 100).first()
        assertEquals(1, blocks.size)
        assertEquals(id, blocks[0].id)
        assertNull(blocks[0].taskId)
    }

    @Test fun taskXpFollowsReassignmentAndDeletion() = runBlocking {
        val a = task("A"); val b = task("B"); val empty = task("Empty")
        val b1 = block(a, 1, 25); block(a, 2, 10)
        fun xp(list: List<TaskWithXp>) = list.associate { it.name to it.xp }
        assertEquals(mapOf("A" to 35, "B" to 0, "Empty" to 0), xp(db.taskDao().observeWithXp(true).first()))
        db.focusBlockDao().assign(b1, b)
        assertEquals(mapOf("A" to 10, "B" to 25, "Empty" to 0), xp(db.taskDao().observeWithXp(true).first()))
        db.focusBlockDao().delete(b1)
        assertEquals(mapOf("A" to 10, "B" to 0, "Empty" to 0), xp(db.taskDao().observeWithXp(true).first()))
        db.taskDao().setArchived(empty, true)
        assertEquals(2, db.taskDao().observeWithXp(false).first().size)
    }
}
