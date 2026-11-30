package app.focuser.data.cycle

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

internal object CycleKeys {
    val phase = stringPreferencesKey("phase")
    val phaseStartedAt = longPreferencesKey("phaseStartedAt")
    val phaseEndsAt = longPreferencesKey("phaseEndsAt")
    val phaseDurationMillis = longPreferencesKey("phaseDurationMillis")
    val pausedRemainingMillis = longPreferencesKey("pausedRemainingMillis")
    val focusesSinceLongBreak = intPreferencesKey("focusesSinceLongBreak")
    val focusCountToday = intPreferencesKey("focusCountToday")
    val dayKey = stringPreferencesKey("dayKey")
}

/** Pure mapping Preferences -> CycleState. Missing or invalid values fall back to the defaults. */
fun Preferences.toCycleState(): CycleState {
    val d = CycleState()
    return CycleState(
        phase = Phase.entries.firstOrNull { it.name == this[CycleKeys.phase] } ?: d.phase,
        phaseStartedAt = this[CycleKeys.phaseStartedAt] ?: d.phaseStartedAt,
        phaseEndsAt = this[CycleKeys.phaseEndsAt] ?: d.phaseEndsAt,
        phaseDurationMillis = this[CycleKeys.phaseDurationMillis] ?: d.phaseDurationMillis,
        pausedRemainingMillis = this[CycleKeys.pausedRemainingMillis],
        focusesSinceLongBreak = this[CycleKeys.focusesSinceLongBreak] ?: d.focusesSinceLongBreak,
        focusCountToday = this[CycleKeys.focusCountToday] ?: d.focusCountToday,
        dayKey = this[CycleKeys.dayKey] ?: d.dayKey,
    )
}

/** Persists the [CycleState] in a DataStore ("cycle_state"). Only CycleController should call [save]. */
class CycleStateStore(private val dataStore: DataStore<Preferences>) {
    val state: Flow<CycleState> = dataStore.data.map { it.toCycleState() }

    suspend fun current(): CycleState = state.first()

    suspend fun save(state: CycleState) {
        dataStore.edit { p ->
            p[CycleKeys.phase] = state.phase.name
            p[CycleKeys.phaseStartedAt] = state.phaseStartedAt
            p[CycleKeys.phaseEndsAt] = state.phaseEndsAt
            p[CycleKeys.phaseDurationMillis] = state.phaseDurationMillis
            val paused = state.pausedRemainingMillis
            if (paused != null) p[CycleKeys.pausedRemainingMillis] = paused else p.remove(CycleKeys.pausedRemainingMillis)
            p[CycleKeys.focusesSinceLongBreak] = state.focusesSinceLongBreak
            p[CycleKeys.focusCountToday] = state.focusCountToday
            p[CycleKeys.dayKey] = state.dayKey
        }
    }
}
