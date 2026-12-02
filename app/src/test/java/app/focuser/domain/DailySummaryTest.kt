package app.focuser.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DailySummaryTest {
    @Test fun example() {
        val s = dailySummary(
            listOf(
                SummaryBlock(25, 10), SummaryBlock(25, 10), SummaryBlock(25, 10),
                SummaryBlock(20, 5), SummaryBlock(25, null),
            ),
        )
        assertEquals(7.0, s.productivity!!, 0.0)
        assertEquals(4, s.assignedBlocks)
        assertEquals(25 * 3 + 10, s.xp)
    }

    @Test fun noBlocks() {
        val s = dailySummary(emptyList())
        assertNull(s.productivity)
        assertEquals(0, s.xp)
        assertEquals(0, s.assignedBlocks)
    }

    @Test fun onlyUnassigned() {
        val s = dailySummary(listOf(SummaryBlock(25, null), SummaryBlock(25, null)))
        assertEquals(0.0, s.productivity!!, 0.0)
        assertEquals(0, s.xp)
        assertEquals(0, s.assignedBlocks)
    }

    @Test fun roundsHalfUp() {
        // (10+10+10+5+... ) 29/4 = 7.25 -> 7.3
        val s = dailySummary(listOf(10, 10, 5, 4).map { SummaryBlock(25, it) })
        assertEquals(7.3, s.productivity!!, 0.0)
    }

    @Test fun roundsDown() {
        // 22/3 = 7.333 -> 7.3 ; 1/3 -> 0.3
        assertEquals(7.3, dailySummary(listOf(10, 10, 2).map { SummaryBlock(25, it) }).productivity!!, 0.0)
        assertEquals(0.3, dailySummary(listOf(1, 0, 0).map { SummaryBlock(25, it) }).productivity!!, 0.0)
    }
}
