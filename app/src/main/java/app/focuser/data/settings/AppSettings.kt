package app.focuser.data.settings

import java.time.DayOfWeek
import java.time.LocalTime

enum class RingMode { SHORT, UNTIL_STOPPED }

enum class VibrationPatternType { SHORT, LONG, TRIPLE }

data class AppSettings(
    val focusMinutes: Int = 20,
    val breakMinutes: Int = 5,
    val longBreakEnabled: Boolean = true,
    val longBreakEvery: Int = 4,
    val longBreakMinutes: Int = 15,
    val dayStart: LocalTime = LocalTime.of(9, 0),
    val dayEnd: LocalTime = LocalTime.of(18, 0),
    val activeDays: Set<DayOfWeek> = setOf(
        DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY,
    ),
    val autoStart: Boolean = true,
    val soundEnabled: Boolean = true,
    val soundUri: String? = null,
    val ringMode: RingMode = RingMode.SHORT,
    val silentMode: Boolean = false,
    val followRingerMode: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val vibrationPattern: VibrationPatternType = VibrationPatternType.SHORT,
    val wakeScreen: Boolean = true,
    val askTaskOnFocusEnd: Boolean = true,
    val testMode: Boolean = false,
) {
    /** True if all durations are in range and dayEnd is after dayStart. */
    fun isValid(): Boolean =
        focusMinutes in 1..180 &&
            breakMinutes in 1..60 &&
            longBreakMinutes in 1..90 &&
            longBreakEvery in 2..12 &&
            dayEnd.isAfter(dayStart)
}
