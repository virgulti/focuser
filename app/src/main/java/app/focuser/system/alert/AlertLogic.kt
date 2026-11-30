package app.focuser.system.alert

import app.focuser.data.cycle.Phase
import app.focuser.data.settings.AppSettings
import app.focuser.data.settings.RingMode
import app.focuser.data.settings.VibrationPatternType

/** Phone ringer state, decoupled from AudioManager so the decision logic stays JVM-testable. */
enum class RingerMode { NORMAL, VIBRATE, SILENT }

const val SHORT_SOUND_MILLIS = 5_000L
const val MAX_SOUND_MILLIS = 60_000L
const val ALERT_WAKE_LOCK_MILLIS = 65_000L
private const val REPEAT_GAP_MILLIS = 400L

/** doc-2 section 8: silent = !soundEnabled || silentMode || (followRingerMode && ringer != NORMAL). */
fun shouldPlaySound(settings: AppSettings, ringerMode: RingerMode): Boolean =
    settings.soundEnabled && !settings.silentMode &&
        !(settings.followRingerMode && ringerMode != RingerMode.NORMAL)

/** Vibration is independent of the ringer mode. */
fun shouldVibrate(settings: AppSettings): Boolean = settings.vibrationEnabled

/** How long the sound plays for the given ring mode. */
fun soundDurationMillis(mode: RingMode): Long =
    if (mode == RingMode.SHORT) SHORT_SOUND_MILLIS else MAX_SOUND_MILLIS

/**
 * Waveform (off/on alternating, first entry is the initial delay). The pattern is doubled when a
 * Focus begins (end of a Break), so the two transitions feel different.
 */
fun vibrationPattern(type: VibrationPatternType, newPhase: Phase): LongArray {
    val base = when (type) {
        VibrationPatternType.SHORT -> longArrayOf(0, 400)
        VibrationPatternType.LONG -> longArrayOf(0, 1200)
        VibrationPatternType.TRIPLE -> longArrayOf(0, 300, 200, 300, 200, 300)
    }
    return if (newPhase == Phase.FOCUS) base + REPEAT_GAP_MILLIS + base.drop(1) else base
}
