package app.focuser.data.backup

import app.focuser.data.db.BreakSuggestionEntity
import app.focuser.data.db.FocusBlockEntity
import app.focuser.data.db.TaskEntity
import app.focuser.data.settings.AppSettings
import app.focuser.data.settings.RingMode
import app.focuser.data.settings.VibrationPatternType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZoneId

class BackupFormatTest {
    private val rome = ZoneId.of("Europe/Rome")
    private val settings = AppSettings(
        focusMinutes = 25, breakMinutes = 7, longBreakEnabled = false,
        dayStart = LocalTime.of(8, 30), dayEnd = LocalTime.of(19, 15),
        activeDays = setOf(DayOfWeek.MONDAY, DayOfWeek.SUNDAY), soundUri = "content://media/x",
        ringMode = RingMode.UNTIL_STOPPED, vibrationPattern = VibrationPatternType.TRIPLE, testMode = true,
    )
    private val tasks = listOf(
        TaskEntity(3, "Write, \"report\"", false, 100),
        TaskEntity(9, "Old", true, 200),
    )
    private val blocks = listOf(
        FocusBlockEntity(1, 1_000_000, 2_200_000, 3, 20),
        FocusBlockEntity(2, 3_000_000, 4_200_000, null, 20),
        FocusBlockEntity(5, 5_000_000, 6_200_000, 9, 20),
    )
    private val suggestions = listOf(
        BreakSuggestionEntity(1, "Stretch", true, 1),
        BreakSuggestionEntity(4, "Water\nbreak", false, 2),
    )

    private fun backup() = buildBackup(settings, tasks, blocks, suggestions, 1_700_000_000_000, rome)

    @Test fun jsonRoundTripPreservesEverythingIncludingIdsAndXp() {
        val restored = BackupJson.decode(BackupJson.encode(backup())).toRestored()
        assertEquals(settings, restored.settings)
        assertEquals(tasks, restored.tasks)
        assertEquals(blocks, restored.blocks)
        assertEquals(suggestions, restored.suggestions)
        assertEquals(blocks.sumOf { it.xp }, restored.blocks.sumOf { it.xp })
    }

    @Test fun jsonContainsVersionAndIsoExportedAt() {
        val text = BackupJson.encode(backup())
        assertTrue(text.contains("\"version\": 1"))
        assertTrue(text.contains("2023-11-14T23:13:20+01:00"))
    }

    @Test fun bomIsTolerated() {
        BackupJson.decode("﻿" + BackupJson.encode(backup()))
    }

    @Test fun malformedFilesAreRejected() {
        listOf("", "not json", "[]", "{}", "{\"version\":1}", "{\"version\":\"x\"}").forEach {
            assertThrows(it, BackupException::class.java) { BackupJson.decode(it) }
        }
    }

    @Test fun unknownVersionIsRejected() {
        val text = BackupJson.encode(backup()).replace("\"version\": 1", "\"version\": 2")
        assertThrows(BackupException::class.java) { BackupJson.decode(text) }
    }

    @Test fun invalidSettingsAreRejected() {
        val bad = backup().let { it.copy(settings = it.settings.copy(focusMinutes = 0)) }
        assertThrows(BackupException::class.java) { bad.toRestored() }
        val badDay = backup().let { it.copy(settings = it.settings.copy(activeDays = listOf("FUNDAY"))) }
        assertThrows(BackupException::class.java) { badDay.toRestored() }
    }

    @Test fun duplicateIdsOrNamesAreRejected() {
        val dupId = backup().let { it.copy(tasks = it.tasks + it.tasks.first().copy(name = "Other")) }
        assertThrows(BackupException::class.java) { dupId.toRestored() }
        val dupName = backup().let { it.copy(tasks = it.tasks + it.tasks.first().copy(id = 99, name = "OLD")) }
        assertThrows(BackupException::class.java) { dupName.toRestored() }
    }

    @Test fun blockWithUnknownTaskBecomesUnassigned() {
        val b = backup().let { it.copy(focusBlocks = it.focusBlocks + FocusBlockDto(7, 1, 2, 123, 5)) }
        assertNull(b.toRestored().blocks.last().taskId)
    }

    @Test fun csvEscapeHandlesSeparatorQuotesAndNewlines() {
        assertEquals("plain", csvEscape("plain", ','))
        assertEquals("\"a,b\"", csvEscape("a,b", ','))
        assertEquals("a;b", csvEscape("a;b", ','))
        assertEquals("\"a;b\"", csvEscape("a;b", ';'))
        assertEquals("\"say \"\"hi\"\"\"", csvEscape("say \"hi\"", ','))
        assertEquals("\"l1\nl2\"", csvEscape("l1\nl2", ','))
        assertEquals("\"l1\r\nl2\"", csvEscape("l1\r\nl2", ';'))
    }

    @Test fun csvEnglishUsesCommaAndIsoDatesWithOffset() {
        val start = 1_700_000_000_000 // 2023-11-14T23:13:20+01:00
        val csv = buildCsv(listOf(CsvBlock(start, start + 20 * 60_000, 20, "Write, \"report\"")), CsvDialect.EN, rome)
        val lines = csv.split("\r\n")
        assertEquals("date,start,end,minutes,xp,task", lines[0])
        assertEquals(
            "2023-11-14,2023-11-14T23:13:20+01:00,2023-11-14T23:33:20+01:00,20,20,\"Write, \"\"report\"\"\"",
            lines[1],
        )
        assertEquals("", lines[2])
    }

    @Test fun csvItalianUsesSemicolonAndHeader() {
        val csv = buildCsv(listOf(CsvBlock(0, 60_000, 1, null)), CsvDialect.IT, rome)
        val lines = csv.split("\r\n")
        assertEquals("data;inizio;fine;minuti;xp;task", lines[0])
        assertEquals("1970-01-01;1970-01-01T01:00:00+01:00;1970-01-01T01:01:00+01:00;1;1;", lines[1])
    }

    @Test fun csvRowsAreSortedByStartAndSummerOffsetIsUsed() {
        val july = 1_720_000_000_000
        val csv = buildCsv(listOf(CsvBlock(july + 1000, july + 2000, 1, "b"), CsvBlock(july, july + 500, 1, "a")), CsvDialect.EN, rome)
        val rows = csv.trim().split("\r\n").drop(1)
        assertTrue(rows[0].endsWith(",a"))
        assertTrue(rows[0].contains("+02:00"))
    }
}
