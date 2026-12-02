package app.focuser.ui.history

import app.focuser.data.db.FocusBlockWithTask
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class HistoryLogicTest {
    private val zone = ZoneId.of("Europe/Rome")
    private fun at(y: Int, m: Int, d: Int, h: Int, min: Int = 0) =
        ZonedDateTime.of(y, m, d, h, min, 0, 0, zone).toInstant().toEpochMilli()
    private fun block(id: Long, start: Long, taskId: Long? = null, len: Long = 25 * 60_000L) =
        FocusBlockWithTask(id, start, start + len, taskId, taskId?.let { "T$it" }, 25)

    @Test fun groupsByDayNewestFirst() {
        val b = listOf(
            block(1, at(2026, 11, 29, 10)), block(2, at(2026, 11, 30, 9)),
            block(3, at(2026, 11, 30, 11)), block(4, at(2026, 11, 29, 23, 30)),
        )
        val g = groupByDay(b, zone, false)
        assertEquals(listOf(LocalDate.of(2026, 11, 30), LocalDate.of(2026, 11, 29)), g.map { it.date })
        assertEquals(listOf(3L, 2L), g[0].blocks.map { it.id })
        assertEquals(listOf(4L, 1L), g[1].blocks.map { it.id })
    }

    @Test fun onlyUnassignedFilters() {
        val b = listOf(block(1, at(2026, 11, 30, 9), taskId = 5), block(2, at(2026, 11, 30, 10)))
        assertEquals(listOf(2L), groupByDay(b, zone, true).single().blocks.map { it.id })
        assertEquals(emptyList<DayGroup>(), groupByDay(listOf(b[0]), zone, true))
    }

    @Test fun windowIs30DaysPerPageIncludingToday() {
        val now = at(2026, 11, 30, 15)
        assertEquals(at(2026, 11, 1, 0), historyFrom(now, zone, 1))
        assertEquals(at(2026, 10, 2, 0), historyFrom(now, zone, 2))
    }

    @Test fun headerFollowsLocale() {
        val d = LocalDate.of(2026, 11, 30)
        assertEquals("Mon 30 Nov", formatDayHeader(d, Locale.ENGLISH))
        assertEquals("lun 30 nov", formatDayHeader(d, Locale.ITALIAN))
    }

    @Test fun durationInMinutes() {
        assertEquals(25, durationMinutes(block(1, 0)))
        assertEquals(0, durationMinutes(block(1, 0, len = 20_000)))
    }

    private fun weighted(id: Long, start: Long, weight: Int) =
        FocusBlockWithTask(id, start, start + 25 * 60_000L, 5, "T", 25, weight)

    @Test fun dayTotalSumsAssignedWeightedXpOnly() {
        val b = listOf(
            weighted(1, 0, 10), weighted(2, 0, 20), weighted(3, 0, 5), block(4, 0),
        )
        assertEquals(25 + 50 + 13, dayTotalXp(b))
    }

    @Test fun dayTotalOfEmptyIsZero() = assertEquals(0, dayTotalXp(emptyList()))

    @Test fun groupTotalCoversAllBlocksEvenWhenFiltered() {
        val b = listOf(weighted(1, at(2026, 11, 30, 9), 20), block(2, at(2026, 11, 30, 10)))
        assertEquals(50, groupByDay(b, zone, false).single().totalXp)
        val filtered = groupByDay(b, zone, true).single()
        assertEquals(listOf(2L), filtered.blocks.map { it.id })
        assertEquals(50, filtered.totalXp)
    }
}
