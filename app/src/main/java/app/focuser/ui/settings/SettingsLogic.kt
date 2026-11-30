package app.focuser.ui.settings

import app.focuser.data.settings.AppSettings
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

val FOCUS_RANGE = 1..180
val BREAK_RANGE = 1..60
val LONG_BREAK_RANGE = 1..90
val LONG_BREAK_EVERY_RANGE = 2..12

/** Adds [delta] to [value], clamped to [range]. */
fun stepValue(value: Int, delta: Int, range: IntRange): Int = (value + delta).coerceIn(range)

/** The day window is valid only if the end is strictly after the start (same day). */
fun isValidDayWindow(start: LocalTime, end: LocalTime): Boolean = end.isAfter(start)

/** Days in display order, Monday to Sunday. */
fun orderedDays(): List<DayOfWeek> = DayOfWeek.entries.toList()

/** Narrow day label (e.g. "M", "L") in the given locale. */
fun dayLabel(day: DayOfWeek, locale: Locale): String = day.getDisplayName(TextStyle.NARROW, locale)

/** Full day name, used for accessibility. */
fun dayFullName(day: DayOfWeek, locale: Locale): String = day.getDisplayName(TextStyle.FULL, locale)

fun toggleDay(days: Set<DayOfWeek>, day: DayOfWeek): Set<DayOfWeek> =
    if (day in days) days - day else days + day

/** Short localized time (e.g. 09:00 or 9:00 AM depending on the locale). */
fun formatTimeOfDay(time: LocalTime, locale: Locale): String =
    DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).format(time)

/**
 * Value to store for the sound the picker returned: null (system default alarm) if the user kept the
 * default or chose the default alarm URI itself, otherwise the URI string.
 */
fun normalizePickedSound(picked: String?, defaultAlarm: String?): String? =
    if (picked == null || picked == defaultAlarm) null else picked

/** Only a change of window, days or auto start affects when the next cycle starts. */
fun affectsSchedule(old: AppSettings, new: AppSettings): Boolean =
    old.dayStart != new.dayStart || old.dayEnd != new.dayEnd ||
        old.activeDays != new.activeDays || old.autoStart != new.autoStart
