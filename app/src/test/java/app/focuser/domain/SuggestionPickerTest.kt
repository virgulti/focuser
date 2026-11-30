package app.focuser.domain

import app.focuser.data.db.BreakSuggestionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SuggestionPickerTest {
    private fun s(id: Long, enabled: Boolean = true) = BreakSuggestionEntity(id, "s$id", enabled, 0L)
    private val all = (1L..8L).map { s(it) }

    @Test fun sameSeedSameResult() {
        assertEquals(pickSuggestions(all, 42L), pickSuggestions(all, 42L))
        assertEquals(pickSuggestions(all, 42L), pickSuggestions(all.reversed(), 42L))
    }

    @Test fun returnsThreeDistinct() {
        val r = pickSuggestions(all, 7L)
        assertEquals(3, r.size)
        assertEquals(3, r.map { it.id }.toSet().size)
    }

    @Test fun differentSeedsEventuallyDiffer() {
        assertTrue((1L..20L).map { pickSuggestions(all, it).map { s -> s.id } }.toSet().size > 1)
    }

    @Test fun disabledAreNeverPicked() {
        val mixed = listOf(s(1), s(2, false), s(3), s(4, false), s(5))
        (1L..30L).forEach { seed -> assertTrue(pickSuggestions(mixed, seed).none { !it.enabled }) }
        assertEquals(3, pickSuggestions(mixed, 1L).size)
    }

    @Test fun fewerThanNAndEmpty() {
        assertEquals(2, pickSuggestions(listOf(s(1), s(2)), 1L).size)
        assertTrue(pickSuggestions(emptyList(), 1L).isEmpty())
        assertTrue(pickSuggestions(listOf(s(1, false)), 1L).isEmpty())
    }

    @Test fun validation() {
        assertEquals(SuggestionError.EMPTY, validateSuggestion("   "))
        assertEquals(SuggestionError.TOO_LONG, validateSuggestion("a".repeat(121)))
        assertNull(validateSuggestion("a".repeat(120)))
        assertNull(validateSuggestion(" ok "))
    }
}
