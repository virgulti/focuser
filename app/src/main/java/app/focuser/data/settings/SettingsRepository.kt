package app.focuser.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.DayOfWeek
import java.time.LocalTime

internal object SettingsKeys {
    val focusMinutes = intPreferencesKey("focusMinutes")
    val breakMinutes = intPreferencesKey("breakMinutes")
    val longBreakEnabled = booleanPreferencesKey("longBreakEnabled")
    val longBreakEvery = intPreferencesKey("longBreakEvery")
    val longBreakMinutes = intPreferencesKey("longBreakMinutes")
    val dayStart = intPreferencesKey("dayStart")
    val dayEnd = intPreferencesKey("dayEnd")
    val activeDays = stringSetPreferencesKey("activeDays")
    val autoStart = booleanPreferencesKey("autoStart")
    val soundEnabled = booleanPreferencesKey("soundEnabled")
    val soundUri = stringPreferencesKey("soundUri")
    val ringMode = stringPreferencesKey("ringMode")
    val silentMode = booleanPreferencesKey("silentMode")
    val followRingerMode = booleanPreferencesKey("followRingerMode")
    val vibrationEnabled = booleanPreferencesKey("vibrationEnabled")
    val vibrationPattern = stringPreferencesKey("vibrationPattern")
    val wakeScreen = booleanPreferencesKey("wakeScreen")
    val askTaskOnFocusEnd = booleanPreferencesKey("askTaskOnFocusEnd")
    val testMode = booleanPreferencesKey("testMode")

    /** UI flag, not part of [AppSettings] (so it is not exported in backups). */
    val onboardingCompleted = booleanPreferencesKey("onboardingCompleted")
}

private inline fun <reified E : Enum<E>> String?.toEnumOrNull(): E? =
    this?.let { name -> enumValues<E>().firstOrNull { it.name == name } }

private fun Int?.toLocalTimeOrNull(): LocalTime? =
    if (this != null && this in 0 until 24 * 60) LocalTime.of(this / 60, this % 60) else null

/** Pure mapping Preferences -> AppSettings. Missing or invalid values fall back to the defaults. */
fun Preferences.toAppSettings(): AppSettings {
    val d = AppSettings()
    val days = this[SettingsKeys.activeDays]?.let { set ->
        set.mapNotNull { n -> DayOfWeek.entries.firstOrNull { it.name == n } }.toSet()
    } ?: d.activeDays
    val parsed = AppSettings(
        focusMinutes = this[SettingsKeys.focusMinutes]?.takeIf { it in 1..180 } ?: d.focusMinutes,
        breakMinutes = this[SettingsKeys.breakMinutes]?.takeIf { it in 1..60 } ?: d.breakMinutes,
        longBreakEnabled = this[SettingsKeys.longBreakEnabled] ?: d.longBreakEnabled,
        longBreakEvery = this[SettingsKeys.longBreakEvery]?.takeIf { it in 2..12 } ?: d.longBreakEvery,
        longBreakMinutes = this[SettingsKeys.longBreakMinutes]?.takeIf { it in 1..90 } ?: d.longBreakMinutes,
        dayStart = this[SettingsKeys.dayStart].toLocalTimeOrNull() ?: d.dayStart,
        dayEnd = this[SettingsKeys.dayEnd].toLocalTimeOrNull() ?: d.dayEnd,
        activeDays = days,
        autoStart = this[SettingsKeys.autoStart] ?: d.autoStart,
        soundEnabled = this[SettingsKeys.soundEnabled] ?: d.soundEnabled,
        soundUri = this[SettingsKeys.soundUri],
        ringMode = this[SettingsKeys.ringMode].toEnumOrNull<RingMode>() ?: d.ringMode,
        silentMode = this[SettingsKeys.silentMode] ?: d.silentMode,
        followRingerMode = this[SettingsKeys.followRingerMode] ?: d.followRingerMode,
        vibrationEnabled = this[SettingsKeys.vibrationEnabled] ?: d.vibrationEnabled,
        vibrationPattern = this[SettingsKeys.vibrationPattern].toEnumOrNull<VibrationPatternType>()
            ?: d.vibrationPattern,
        wakeScreen = this[SettingsKeys.wakeScreen] ?: d.wakeScreen,
        askTaskOnFocusEnd = this[SettingsKeys.askTaskOnFocusEnd] ?: d.askTaskOnFocusEnd,
        testMode = this[SettingsKeys.testMode] ?: d.testMode,
    )
    // An inconsistent day window falls back to the default window.
    return if (parsed.dayEnd.isAfter(parsed.dayStart)) parsed
    else parsed.copy(dayStart = d.dayStart, dayEnd = d.dayEnd)
}

/** Pure mapping AppSettings -> Preferences (writes every key). */
fun MutablePreferences.writeAppSettings(s: AppSettings) {
    this[SettingsKeys.focusMinutes] = s.focusMinutes
    this[SettingsKeys.breakMinutes] = s.breakMinutes
    this[SettingsKeys.longBreakEnabled] = s.longBreakEnabled
    this[SettingsKeys.longBreakEvery] = s.longBreakEvery
    this[SettingsKeys.longBreakMinutes] = s.longBreakMinutes
    this[SettingsKeys.dayStart] = s.dayStart.hour * 60 + s.dayStart.minute
    this[SettingsKeys.dayEnd] = s.dayEnd.hour * 60 + s.dayEnd.minute
    this[SettingsKeys.activeDays] = s.activeDays.map { it.name }.toSet()
    this[SettingsKeys.autoStart] = s.autoStart
    this[SettingsKeys.soundEnabled] = s.soundEnabled
    val uri = s.soundUri
    if (uri != null) this[SettingsKeys.soundUri] = uri else this.remove(SettingsKeys.soundUri)
    this[SettingsKeys.ringMode] = s.ringMode.name
    this[SettingsKeys.silentMode] = s.silentMode
    this[SettingsKeys.followRingerMode] = s.followRingerMode
    this[SettingsKeys.vibrationEnabled] = s.vibrationEnabled
    this[SettingsKeys.vibrationPattern] = s.vibrationPattern.name
    this[SettingsKeys.wakeScreen] = s.wakeScreen
    this[SettingsKeys.askTaskOnFocusEnd] = s.askTaskOnFocusEnd
    this[SettingsKeys.testMode] = s.testMode
}

class SettingsRepository(private val dataStore: DataStore<Preferences>) {
    val settings: Flow<AppSettings> = dataStore.data.map { it.toAppSettings() }

    suspend fun current(): AppSettings = settings.first()

    val onboardingCompleted: Flow<Boolean> =
        dataStore.data.map { it[SettingsKeys.onboardingCompleted] ?: false }

    suspend fun setOnboardingCompleted() {
        dataStore.edit { it[SettingsKeys.onboardingCompleted] = true }
    }

    /**
     * Applies [transform] atomically. Returns false (and writes nothing) if the result is invalid:
     * durations out of range or dayEnd <= dayStart.
     */
    suspend fun update(transform: (AppSettings) -> AppSettings): Boolean {
        var accepted = false
        dataStore.edit { prefs ->
            val next = transform(prefs.toAppSettings())
            if (next.isValid()) {
                prefs.writeAppSettings(next)
                accepted = true
            }
        }
        return accepted
    }
}
