package app.focuser.data.backup

import app.focuser.data.db.BreakSuggestionEntity
import app.focuser.data.db.FocusBlockEntity
import app.focuser.data.db.TaskEntity
import app.focuser.data.settings.AppSettings
import app.focuser.data.settings.RingMode
import app.focuser.data.settings.VibrationPatternType
import app.focuser.domain.DEFAULT_WEIGHT
import app.focuser.domain.MAX_WEIGHT
import app.focuser.domain.MIN_WEIGHT
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/** Pure backup format code (doc-2 section 11): DTOs, mappers, JSON and CSV. No android.* here. */

const val BACKUP_VERSION = 2

/** Versions accepted on import: v1 has no task weight (defaults to 10). */
val SUPPORTED_BACKUP_VERSIONS = setOf(1, 2)

/** Raised for any unreadable or invalid backup; the message is for logs, the UI shows a localized text. */
class BackupException(message: String, cause: Throwable? = null) : Exception(message, cause)

@Serializable
data class BackupV1(
    val version: Int = BACKUP_VERSION,
    /** ISO-8601 with offset, informational. */
    val exportedAt: String,
    val settings: SettingsDto,
    val tasks: List<TaskDto>,
    val focusBlocks: List<FocusBlockDto>,
    val suggestions: List<SuggestionDto>,
)

@Serializable
data class TaskDto(
    val id: Long,
    val name: String,
    val archived: Boolean,
    val createdAt: Long,
    val weight: Int = DEFAULT_WEIGHT,
)

@Serializable
data class FocusBlockDto(val id: Long, val startedAt: Long, val endedAt: Long, val taskId: Long?, val xp: Int)

@Serializable
data class SuggestionDto(val id: Long, val text: String, val enabled: Boolean, val createdAt: Long)

@Serializable
data class SettingsDto(
    val focusMinutes: Int,
    val breakMinutes: Int,
    val longBreakEnabled: Boolean,
    val longBreakEvery: Int,
    val longBreakMinutes: Int,
    /** "HH:mm" */
    val dayStart: String,
    val dayEnd: String,
    /** DayOfWeek names, e.g. "MONDAY". */
    val activeDays: List<String>,
    val autoStart: Boolean,
    val soundEnabled: Boolean,
    val soundUri: String? = null,
    val ringMode: String,
    val silentMode: Boolean,
    val followRingerMode: Boolean,
    val vibrationEnabled: Boolean,
    val vibrationPattern: String,
    val wakeScreen: Boolean,
    val askTaskOnFocusEnd: Boolean,
    val testMode: Boolean,
)

private val HHMM: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

fun AppSettings.toDto() = SettingsDto(
    focusMinutes, breakMinutes, longBreakEnabled, longBreakEvery, longBreakMinutes,
    dayStart.format(HHMM), dayEnd.format(HHMM),
    activeDays.sortedBy { it.value }.map { it.name },
    autoStart, soundEnabled, soundUri, ringMode.name, silentMode, followRingerMode,
    vibrationEnabled, vibrationPattern.name, wakeScreen, askTaskOnFocusEnd, testMode,
)

/** Throws [BackupException] if a value is unparsable or the resulting settings are invalid. */
fun SettingsDto.toSettings(): AppSettings {
    try {
        val s = AppSettings(
            focusMinutes = focusMinutes, breakMinutes = breakMinutes,
            longBreakEnabled = longBreakEnabled, longBreakEvery = longBreakEvery,
            longBreakMinutes = longBreakMinutes,
            dayStart = LocalTime.parse(dayStart), dayEnd = LocalTime.parse(dayEnd),
            activeDays = activeDays.map { DayOfWeek.valueOf(it) }.toSet(),
            autoStart = autoStart, soundEnabled = soundEnabled, soundUri = soundUri,
            ringMode = RingMode.valueOf(ringMode), silentMode = silentMode,
            followRingerMode = followRingerMode, vibrationEnabled = vibrationEnabled,
            vibrationPattern = VibrationPatternType.valueOf(vibrationPattern),
            wakeScreen = wakeScreen, askTaskOnFocusEnd = askTaskOnFocusEnd, testMode = testMode,
        )
        if (!s.isValid()) throw BackupException("Settings out of range")
        return s
    } catch (e: BackupException) {
        throw e
    } catch (e: Exception) {
        throw BackupException("Invalid settings", e)
    }
}

fun buildBackup(
    settings: AppSettings,
    tasks: List<TaskEntity>,
    blocks: List<FocusBlockEntity>,
    suggestions: List<BreakSuggestionEntity>,
    nowMillis: Long,
    zone: ZoneId,
) = BackupV1(
    exportedAt = Instant.ofEpochMilli(nowMillis).atZone(zone).truncatedTo(ChronoUnit.SECONDS)
        .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
    settings = settings.toDto(),
    tasks = tasks.map { TaskDto(it.id, it.name, it.archived, it.createdAt, it.weight) },
    focusBlocks = blocks.map { FocusBlockDto(it.id, it.startedAt, it.endedAt, it.taskId, it.xp) },
    suggestions = suggestions.map { SuggestionDto(it.id, it.text, it.enabled, it.createdAt) },
)

/** Entities ready to be inserted with their original ids. */
data class RestoredData(
    val settings: AppSettings,
    val tasks: List<TaskEntity>,
    val blocks: List<FocusBlockEntity>,
    val suggestions: List<BreakSuggestionEntity>,
)

/** Validates a parsed backup and maps it to entities. Blocks pointing to unknown tasks become unassigned. */
fun BackupV1.toRestored(): RestoredData {
    if (version !in SUPPORTED_BACKUP_VERSIONS) throw BackupException("Unsupported version $version")
    val restoredSettings = settings.toSettings()
    if (tasks.map { it.id }.toSet().size != tasks.size) throw BackupException("Duplicate task ids")
    if (tasks.any { it.name.isBlank() } || tasks.map { it.name.trim().lowercase() }.toSet().size != tasks.size) {
        throw BackupException("Invalid or duplicate task names")
    }
    if (tasks.any { it.weight !in MIN_WEIGHT..MAX_WEIGHT }) throw BackupException("Invalid task weight")
    if (focusBlocks.map { it.id }.toSet().size != focusBlocks.size) throw BackupException("Duplicate block ids")
    if (suggestions.map { it.id }.toSet().size != suggestions.size) throw BackupException("Duplicate suggestion ids")
    if (focusBlocks.any { it.endedAt < it.startedAt || it.xp < 0 }) throw BackupException("Invalid block")
    val taskIds = tasks.map { it.id }.toSet()
    return RestoredData(
        restoredSettings,
        tasks.map { TaskEntity(it.id, it.name, it.archived, it.createdAt, it.weight) },
        focusBlocks.map {
            FocusBlockEntity(it.id, it.startedAt, it.endedAt, it.taskId?.takeIf { id -> id in taskIds }, it.xp)
        },
        suggestions.map { BreakSuggestionEntity(it.id, it.text, it.enabled, it.createdAt) },
    )
}

object BackupJson {
    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    fun encode(backup: BackupV1): String = json.encodeToString(BackupV1.serializer(), backup)

    /** Parses and validates the format version; throws [BackupException] on any problem. */
    fun decode(text: String): BackupV1 {
        try {
            val root: JsonObject = json.parseToJsonElement(text.removePrefix("﻿")).jsonObject
            val version = root["version"]?.jsonPrimitive?.int ?: throw BackupException("Missing version")
            if (version !in SUPPORTED_BACKUP_VERSIONS) throw BackupException("Unsupported version $version")
            return json.decodeFromJsonElement(BackupV1.serializer(), root)
        } catch (e: BackupException) {
            throw e
        } catch (e: SerializationException) {
            throw BackupException("Malformed backup", e)
        } catch (e: IllegalArgumentException) {
            throw BackupException("Malformed backup", e)
        }
    }
}

/** CSV language dialect: Excel in Italian locales expects ';', English ','. */
enum class CsvDialect(val separator: Char, val header: List<String>) {
    EN(',', listOf("date", "start", "end", "minutes", "xp", "task")),
    IT(';', listOf("data", "inizio", "fine", "minuti", "xp", "task")),
}

data class CsvBlock(val startedAt: Long, val endedAt: Long, val xp: Int, val taskName: String?)

/** Quotes a field if it contains the separator, a double quote, CR or LF. */
fun csvEscape(field: String, separator: Char): String =
    if (field.any { it == separator || it == '"' || it == '\n' || it == '\r' }) {
        "\"" + field.replace("\"", "\"\"") + "\""
    } else field

/**
 * Builds the CSV text (without BOM; the writer adds it). Date is the local ISO date (yyyy-MM-dd),
 * start and end are local HH:mm (Excel friendly). Rows are sorted by start time.
 */
fun buildCsv(blocks: List<CsvBlock>, dialect: CsvDialect, zone: ZoneId): String {
    val sep = dialect.separator
    val sb = StringBuilder()
    sb.append(dialect.header.joinToString(sep.toString())).append("\r\n")
    for (b in blocks.sortedBy { it.startedAt }) {
        val start = Instant.ofEpochMilli(b.startedAt).atZone(zone).truncatedTo(ChronoUnit.SECONDS)
        val end = Instant.ofEpochMilli(b.endedAt).atZone(zone).truncatedTo(ChronoUnit.SECONDS)
        val minutes = Math.round((b.endedAt - b.startedAt) / 60_000.0)
        val row = listOf(
            start.toLocalDate().toString(),
            start.format(HHMM),
            end.format(HHMM),
            minutes.toString(),
            b.xp.toString(),
            b.taskName.orEmpty(),
        )
        sb.append(row.joinToString(sep.toString()) { csvEscape(it, sep) }).append("\r\n")
    }
    return sb.toString()
}
