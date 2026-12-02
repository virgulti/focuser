package app.focuser.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import app.focuser.domain.weightedXp
import app.focuser.domain.DEFAULT_WEIGHT

@Entity(tableName = "tasks", indices = [Index(value = ["name"], unique = true)])
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(collate = ColumnInfo.NOCASE) val name: String,
    val archived: Boolean = false,
    val createdAt: Long,
    /** XP multiplier 0..10 (10 = 100%); effective XP is derived, see domain/Xp.kt. */
    @ColumnInfo(defaultValue = "10") val weight: Int = DEFAULT_WEIGHT,
)

@Entity(
    tableName = "focus_blocks",
    foreignKeys = [ForeignKey(
        entity = TaskEntity::class,
        parentColumns = ["id"],
        childColumns = ["taskId"],
        onDelete = ForeignKey.SET_NULL,
    )],
    indices = [Index("taskId"), Index("startedAt")],
)
data class FocusBlockEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAt: Long,
    val endedAt: Long,
    val taskId: Long?,
    val xp: Int,
)

@Entity(tableName = "break_suggestions")
data class BreakSuggestionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val enabled: Boolean = true,
    val createdAt: Long,
)

data class TaskStat(
    val taskId: Long,
    val name: String,
    val blocks: Int,
    val totalMillis: Long,
    val xp: Int,
    val weight: Int,
)

data class TaskWithXp(
    val id: Long,
    val name: String,
    val archived: Boolean,
    val createdAt: Long,
    val xp: Int,
    val blocks: Int,
    val weight: Int,
)

data class FocusBlockWithTask(
    val id: Long,
    val startedAt: Long,
    val endedAt: Long,
    val taskId: Long?,
    val taskName: String?,
    /** Base XP (nominal minutes). */
    val xp: Int,
    /** Weight of the assigned task; null when the block is unassigned. */
    val weight: Int? = null,
) {
    /** Weighted XP for assigned blocks, base XP ("pending") for unassigned ones. */
    val effectiveXp: Int get() = weight?.let { weightedXp(xp, it) } ?: xp
}
