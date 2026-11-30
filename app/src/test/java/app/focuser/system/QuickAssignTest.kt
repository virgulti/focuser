package app.focuser.system

import app.focuser.data.db.TaskEntity
import app.focuser.system.notifications.assignRequestCode
import app.focuser.system.notifications.quickActionLabel
import app.focuser.system.notifications.quickAssignTasks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class QuickAssignTest {
    private fun t(id: Long, archived: Boolean = false) = TaskEntity(id = id, name = "T$id", archived = archived, createdAt = 0)

    @Test fun takesAtMostThreeActive() {
        val r = quickAssignTasks(listOf(t(1), t(2, archived = true), t(3), t(4), t(5)))
        assertEquals(listOf(1L, 3L, 4L), r.map { it.id })
    }

    @Test fun fewerTasksAndEmpty() {
        assertEquals(1, quickAssignTasks(listOf(t(1))).size)
        assertEquals(0, quickAssignTasks(emptyList()).size)
    }

    @Test fun labelIsTruncated() {
        assertEquals("Short", quickActionLabel("Short"))
        assertEquals(20, quickActionLabel("x".repeat(50)).length)
    }

    @Test fun requestCodesAreUniquePerTask() {
        val codes = (1L..3L).map { assignRequestCode(7, it) }.toSet()
        assertEquals(3, codes.size)
        assertNotEquals(assignRequestCode(7, 1), assignRequestCode(8, 1))
    }
}
