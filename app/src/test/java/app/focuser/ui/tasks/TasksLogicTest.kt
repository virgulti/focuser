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
}
