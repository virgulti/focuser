package app.focuser.ui.settings

import app.focuser.data.settings.AppSettings
import java.time.DayOfWeek
import java.time.LocalTime
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsLogicTest {
    @Test fun stepClampsToRange() {
        assertEquals(1, stepValue(1, -1, FOCUS_RANGE))
        assertEquals(180, stepValue(180, 1, FOCUS_RANGE))
        assertEquals(21, stepValue(20, 1, FOCUS_RANGE))
    }

    @Test fun dayWindowMustEndAfterStart() {
        assertTrue(isValidDayWindow(LocalTime.of(9, 0), LocalTime.of(9, 1)))
        assertFalse(isValidDayWindow(LocalTime.of(9, 0), LocalTime.of(9, 0)))
        assertFalse(isValidDayWindow(LocalTime.of(18, 0), LocalTime.of(9, 0)))
    }

    @Test fun daysAreOrderedMondayToSunday() {
        assertEquals(DayOfWeek.MONDAY, orderedDays().first())
        assertEquals(DayOfWeek.SUNDAY, orderedDays().last())
        assertEquals(7, orderedDays().size)
    }

    @Test fun dayLabelsFollowLocale() {
        assertEquals("M", dayLabel(DayOfWeek.MONDAY, Locale.ENGLISH))
        assertEquals("L", dayLabel(DayOfWeek.MONDAY, Locale.ITALIAN))
    }

    @Test fun toggleDayAddsAndRemoves() {
        val s = setOf(DayOfWeek.MONDAY)
        assertEquals(setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY), toggleDay(s, DayOfWeek.TUESDAY))
        assertEquals(emptySet<DayOfWeek>(), toggleDay(s, DayOfWeek.MONDAY))
    }

    @Test fun pickedDefaultSoundIsStoredAsNull() {
        assertNull(normalizePickedSound(null, "content://d"))
        assertNull(normalizePickedSound("content://d", "content://d"))
        assertEquals("content://x", normalizePickedSound("content://x", "content://d"))
    }

    @Test fun onlyScheduleChangesTriggerReplanning() {
        val a = AppSettings()
        assertFalse(affectsSchedule(a, a.copy(focusMinutes = 30, soundEnabled = false)))
        assertTrue(affectsSchedule(a, a.copy(dayStart = LocalTime.of(8, 0))))
        assertTrue(affectsSchedule(a, a.copy(activeDays = setOf(DayOfWeek.SUNDAY))))
        assertTrue(affectsSchedule(a, a.copy(autoStart = false)))
    }

    @Test fun timeFormatUsesLocale() {
        assertEquals("09:00", formatTimeOfDay(LocalTime.of(9, 0), Locale.ITALY))
    }
}
