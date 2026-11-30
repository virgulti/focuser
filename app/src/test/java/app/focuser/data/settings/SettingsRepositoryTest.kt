package app.focuser.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.time.DayOfWeek
import java.time.LocalTime

class SettingsRepositoryTest {
    private fun repo(): SettingsRepository {
        val dir = Files.createTempDirectory("ds").toFile()
        val ds: DataStore<Preferences> = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
            produceFile = { File(dir, "settings.preferences_pb") },
        )
        return SettingsRepository(ds)
    }

    @Test fun emptyPreferencesGiveDefaults() {
        assertEquals(AppSettings(), emptyPreferences().toAppSettings())
        val d = AppSettings()
        assertEquals(20, d.focusMinutes)
        assertEquals(5, d.breakMinutes)
        assertEquals(LocalTime.of(9, 0), d.dayStart)
        assertEquals(LocalTime.of(18, 0), d.dayEnd)
        assertEquals(5, d.activeDays.size)
        assertFalse(DayOfWeek.SATURDAY in d.activeDays)
    }

    @Test fun repositoryWithoutDataEmitsDefaults() = runBlocking {
        val r = repo()
        assertEquals(AppSettings(), r.settings.first())
        assertEquals(AppSettings(), r.current())
    }

    @Test fun roundTripThroughMapping() {
        val s = AppSettings(
            focusMinutes = 45, breakMinutes = 10, longBreakEnabled = false, longBreakEvery = 3,
            longBreakMinutes = 30, dayStart = LocalTime.of(7, 30), dayEnd = LocalTime.of(23, 59),
            activeDays = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY), autoStart = false,
            soundEnabled = false, soundUri = "content://x/1", ringMode = RingMode.UNTIL_STOPPED,
            silentMode = true, followRingerMode = false, vibrationEnabled = false,
            vibrationPattern = VibrationPatternType.TRIPLE, wakeScreen = false,
            askTaskOnFocusEnd = false, testMode = true,
        )
        val prefs = mutablePreferencesOf().also { it.writeAppSettings(s) }
        assertEquals(s, prefs.toAppSettings())
        val s2 = AppSettings(activeDays = emptySet())
        assertEquals(s2, mutablePreferencesOf().also { it.writeAppSettings(s2) }.toAppSettings())
    }

    @Test fun invalidStoredValuesFallBackToDefaults() {
        val p = mutablePreferencesOf()
        p[SettingsKeys.focusMinutes] = 999
        p[SettingsKeys.ringMode] = "BOGUS"
        p[SettingsKeys.dayStart] = -5
        p[SettingsKeys.activeDays] = setOf("MONDAY", "FOO")
        val s = p.toAppSettings()
        assertEquals(20, s.focusMinutes)
        assertEquals(RingMode.SHORT, s.ringMode)
        assertEquals(LocalTime.of(9, 0), s.dayStart)
        assertEquals(setOf(DayOfWeek.MONDAY), s.activeDays)
    }

    @Test fun validUpdateIsAcceptedAndPersisted() = runBlocking {
        val r = repo()
        assertTrue(r.update { it.copy(focusMinutes = 50, dayStart = LocalTime.of(8, 0)) })
        assertEquals(50, r.current().focusMinutes)
        assertEquals(LocalTime.of(8, 0), r.current().dayStart)
    }

    @Test fun invalidUpdatesAreRejected() = runBlocking {
        val r = repo()
        val bad: List<(AppSettings) -> AppSettings> = listOf(
            { it.copy(dayEnd = it.dayStart) },
            { it.copy(dayEnd = LocalTime.of(8, 0)) },
            { it.copy(focusMinutes = 0) }, { it.copy(focusMinutes = 181) },
            { it.copy(breakMinutes = 0) }, { it.copy(breakMinutes = 61) },
            { it.copy(longBreakMinutes = 0) }, { it.copy(longBreakMinutes = 91) },
            { it.copy(longBreakEvery = 1) }, { it.copy(longBreakEvery = 13) },
        )
        for (t in bad) assertFalse(r.update(t))
        assertEquals(AppSettings(), r.current())
        assertTrue(r.update { it.copy(focusMinutes = 180, breakMinutes = 60, longBreakMinutes = 90, longBreakEvery = 12) })
        assertTrue(r.update { it.copy(focusMinutes = 1, breakMinutes = 1, longBreakMinutes = 1, longBreakEvery = 2) })
    }
}
