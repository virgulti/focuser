package app.focuser.ui.tasks

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class TasksLogicTest {
    @Test fun xpUsesLocaleGrouping() {
        assertEquals("1,240", formatXp(1240, Locale.US))
        assertEquals("1.240", formatXp(1240, Locale.ITALY))
        assertEquals("0", formatXp(0, Locale.US))
    }

    @Test fun weightIsClampedToRange() {
        assertEquals(0, clampWeight(-3))
        assertEquals(7, clampWeight(7))
        assertEquals(10, clampWeight(42))
    }

    @Test fun blockEffectiveXpUsesWeightOnlyWhenAssigned() {
        val assigned = app.focuser.data.db.FocusBlockWithTask(1, 0, 0, 1, "T", 20, weight = 7)
        val pending = app.focuser.data.db.FocusBlockWithTask(2, 0, 0, null, null, 20, weight = null)
        assertEquals(14, assigned.effectiveXp)
        assertEquals(20, pending.effectiveXp)
    }
}
