package app.focuser.ui.history

import app.focuser.data.db.FocusBlockWithTask
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Days covered by each page of the history (doc-1 5.2). */
const val HISTORY_PAGE_DAYS = 30

/** Blocks of one calendar day, newest first; [totalXp] covers all blocks of the day, even those hidden by the filter. */
data class DayGroup(val date: LocalDate, val blocks: List<FocusBlockWithTask>, val totalXp: Int = 0)

/** Weighted XP of the assigned blocks; unassigned blocks are "pending" and do not count. */
fun dayTotalXp(blocks: List<FocusBlockWithTask>): Int = blocks.filter { it.taskId != null }.sumOf { it.effectiveXp }

/** Start of the window: midnight of the day `pages * 30 - 1` days before today (today included). */
fun historyFrom(now: Long, zone: ZoneId, pages: Int): Long =
    Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        .minusDays((pages * HISTORY_PAGE_DAYS - 1).toLong())
        .atStartOfDay(zone).toInstant().toEpochMilli()

/** Groups blocks by local day (newest day first, newest block first), optionally keeping only unassigned ones. */
fun groupByDay(blocks: List<FocusBlockWithTask>, zone: ZoneId, onlyUnassigned: Boolean): List<DayGroup> {
    val totals = blocks.groupBy { Instant.ofEpochMilli(it.startedAt).atZone(zone).toLocalDate() }
        .mapValues { dayTotalXp(it.value) }
    return blocks.asSequence()
        .filter { !onlyUnassigned || it.taskId == null }
        .sortedByDescending { it.startedAt }
        .groupBy { Instant.ofEpochMilli(it.startedAt).atZone(zone).toLocalDate() }
        .map { (date, list) -> DayGroup(date, list, totals.getValue(date)) }
        .sortedByDescending { it.date }
}

/** Header like "Mon 30 Nov" (EN) / "lun 30 nov" (IT), in the given locale. */
fun formatDayHeader(date: LocalDate, locale: Locale): String =
    DateTimeFormatter.ofPattern("EEE d MMM", locale).format(date).replace(".", "")

/** Whole minutes of a block; sub-minute blocks (test mode) report 0. */
fun durationMinutes(block: FocusBlockWithTask): Int = ((block.endedAt - block.startedAt) / 60_000L).toInt()
