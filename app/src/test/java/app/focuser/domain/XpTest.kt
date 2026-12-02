package app.focuser.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class XpTest {
    @Test fun weightZeroGivesZero() = assertEquals(0, weightedXp(25, 0))

    @Test fun weightTenGivesBase() {
        listOf(0, 1, 15, 25, 90).forEach { assertEquals(it, weightedXp(it, 10)) }
    }

    @Test fun twentyMinutesAtSevenIsFourteen() = assertEquals(14, weightedXp(20, 7))

    @Test fun fifteenMinutesAtThreeRoundsHalfUpToFive() = assertEquals(5, weightedXp(15, 3)) // 4.5 -> 5

    @Test fun roundingIsPerBlock() {
        // 1 XP at weight 4 = 0.4 -> 0 each, so two blocks never add up to 1
        assertEquals(0, listOf(1, 1).sumOf { weightedXp(it, 4) })
        assertEquals(2, listOf(1, 1).sumOf { weightedXp(it, 5) }) // 0.5 -> 1 each
    }

    @Test fun constants() {
        assertEquals(0, MIN_WEIGHT)
        assertEquals(10, MAX_WEIGHT)
        assertEquals(10, DEFAULT_WEIGHT)
    }
}
