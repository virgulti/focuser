package app.focuser.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks ORDER BY id ASC")
    suspend fun getAll(): List<TaskEntity>

    @Query("DELETE FROM tasks")
    suspend fun deleteAll()

    @Insert
    suspend fun insertAll(items: List<TaskEntity>)

    @Insert
    suspend fun insert(task: TaskEntity): Long

    @Query("UPDATE tasks SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Query("UPDATE tasks SET weight = :weight WHERE id = :id")
    suspend fun setWeight(id: Long, weight: Int)

    @Query("UPDATE tasks SET archived = :archived WHERE id = :id")
    suspend fun setArchived(id: Long, archived: Boolean)

    @Query("SELECT * FROM tasks WHERE archived = 0 ORDER BY name COLLATE NOCASE ASC")
    fun observeActive(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks ORDER BY name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<TaskEntity>>

    @Query("SELECT name FROM tasks")
    suspend fun allNames(): List<String>

    @Query("SELECT name FROM tasks WHERE id != :excludeId")
    suspend fun allNamesExcept(excludeId: Long): List<String>

    /** Non-archived tasks ordered by all-time block count (DESC), then name. */
    @Query(
        """
        SELECT t.* FROM tasks t LEFT JOIN focus_blocks b ON b.taskId = t.id
        WHERE t.archived = 0
        GROUP BY t.id ORDER BY COUNT(b.id) DESC, t.name COLLATE NOCASE ASC LIMIT :limit
        """
    )
    suspend fun topTasks(limit: Int): List<TaskEntity>

    @Query(
        """
        SELECT t.id AS id, t.name AS name, t.archived AS archived, t.createdAt AS createdAt,
               COALESCE(SUM((b.xp * t.weight + 5) / 10), 0) AS xp, COUNT(b.id) AS blocks,
               t.weight AS weight
        FROM tasks t LEFT JOIN focus_blocks b ON b.taskId = t.id
        WHERE :includeArchived = 1 OR t.archived = 0
        GROUP BY t.id ORDER BY t.name COLLATE NOCASE ASC
        """
    )
    fun observeWithXp(includeArchived: Boolean): Flow<List<TaskWithXp>>
}

@Dao
interface FocusBlockDao {
    @Query("SELECT * FROM focus_blocks ORDER BY id ASC")
    suspend fun getAll(): List<FocusBlockEntity>

    @Query("DELETE FROM focus_blocks")
    suspend fun deleteAll()

    @Insert
    suspend fun insertAll(items: List<FocusBlockEntity>)

    @Insert
    suspend fun insert(block: FocusBlockEntity): Long

    @Query("UPDATE focus_blocks SET taskId = :taskId WHERE id = :blockId")
    suspend fun assign(blockId: Long, taskId: Long?)

    @Query("DELETE FROM focus_blocks WHERE id = :id")
    suspend fun delete(id: Long)

    @Query(
        """
        SELECT t.id AS taskId, t.name AS name, COUNT(b.id) AS blocks,
               SUM(b.endedAt - b.startedAt) AS totalMillis,
               SUM((b.xp * t.weight + 5) / 10) AS xp, t.weight AS weight
        FROM focus_blocks b JOIN tasks t ON t.id = b.taskId
        WHERE b.startedAt >= :fromMillis
        GROUP BY t.id ORDER BY blocks DESC, name COLLATE NOCASE ASC
        """
    )
    fun observeStats(fromMillis: Long): Flow<List<TaskStat>>

    @Query("SELECT COUNT(*) FROM focus_blocks WHERE taskId IS NULL AND startedAt >= :fromMillis")
    fun countUnassigned(fromMillis: Long): Flow<Int>

    @Query(
        """
        SELECT b.id AS id, b.startedAt AS startedAt, b.endedAt AS endedAt, b.taskId AS taskId,
               t.name AS taskName, b.xp AS xp, t.weight AS weight
        FROM focus_blocks b LEFT JOIN tasks t ON t.id = b.taskId
        WHERE b.startedAt >= :fromMillis AND b.startedAt < :toMillis
        ORDER BY b.startedAt DESC
        """
    )
    fun observeBlocksBetween(fromMillis: Long, toMillis: Long): Flow<List<FocusBlockWithTask>>
}

@Dao
interface BreakSuggestionDao {
    @Query("SELECT * FROM break_suggestions ORDER BY id ASC")
    suspend fun getAll(): List<BreakSuggestionEntity>

    @Query("DELETE FROM break_suggestions")
    suspend fun deleteAll()

    @Insert
    suspend fun insertAll(items: List<BreakSuggestionEntity>)

    @Insert
    suspend fun insert(suggestion: BreakSuggestionEntity): Long

    @Update
    suspend fun update(suggestion: BreakSuggestionEntity)

    @Query("UPDATE break_suggestions SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    @Query("DELETE FROM break_suggestions WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT * FROM break_suggestions ORDER BY id ASC")
    fun observeAll(): Flow<List<BreakSuggestionEntity>>

    @Query("SELECT * FROM break_suggestions WHERE enabled = 1 ORDER BY id ASC")
    fun observeEnabled(): Flow<List<BreakSuggestionEntity>>
}
