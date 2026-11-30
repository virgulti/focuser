package app.focuser.core

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val HH_MM: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/** Formats a duration as mm:ss (minutes may exceed 59). Negative values are clamped to 0. */
fun formatMmSs(millis: Long): String {
    val totalSeconds = (millis.coerceAtLeast(0L)) / 1000
    return "%02d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}

/** Formats an epoch timestamp as HH:mm in the given zone. */
fun formatHhMm(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    HH_MM.format(Instant.ofEpochMilli(epochMillis).atZone(zone))
