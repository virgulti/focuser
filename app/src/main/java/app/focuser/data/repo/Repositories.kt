package app.focuser.data.repo

import app.focuser.core.Clock
import app.focuser.data.db.BreakSuggestionDao
import app.focuser.data.db.BreakSuggestionEntity
import app.focuser.data.db.FocusBlockDao
import app.focuser.data.db.FocusBlockEntity
import app.focuser.data.db.FocusBlockWithTask
import app.focuser.data.db.TaskDao
import app.focuser.data.db.TaskEntity
import app.focuser.data.db.TaskStat
import app.focuser.data.db.TaskWithXp
import app.focuser.domain.DEFAULT_WEIGHT
import app.focuser.domain.FocusBlockWriter
import app.focuser.domain.MAX_WEIGHT
import app.focuser.domain.MIN_WEIGHT
import kotlinx.coroutines.flow.Flow

class TaskRepository(private val dao: TaskDao, private val clock: Clock) {
    fun observeActive(): Flow<List<TaskEntity>> = dao.observeActive()

    fun observeAll(includeArchived: Boolean): Flow<List<TaskEntity>> =
        if (includeArchived) dao.observeAll() else dao.observeActive()

    fun observeActiveWithXp(includeArchived: Boolean): Flow<List<TaskWithXp>> =
        dao.observeWithXp(includeArchived)

    suspend fun create(name: String, weight: Int = DEFAULT_WEIGHT): Result<Long> =
        TaskNameValidator.validate(name, dao.allNames()).mapCatching { valid ->
            require(weight in MIN_WEIGHT..MAX_WEIGHT) { "Weight out of range: $weight" }
            dao.insert(TaskEntity(name = valid, createdAt = clock.now(), weight = weight))
        }

    /** Changes the XP weight (0..10); past XP follow automatically because they are derived. */
    suspend fun setWeight(id: Long, weight: Int) {
        require(weight in MIN_WEIGHT..MAX_WEIGHT) { "Weight out of range: $weight" }
        dao.setWeight(id, weight)
    }

    suspend fun rename(id: Long, name: String): Result<Unit> =
        TaskNameValidator.validate(name, dao.allNamesExcept(id)).mapCatching { valid ->
            dao.rename(id, valid)
        }

    suspend fun setArchived(id: Long, archived: Boolean) = dao.setArchived(id, archived)

    /** Most-used non-archived tasks of all time. */
    suspend fun topTasks(limit: Int): List<TaskEntity> = dao.topTasks(limit)
}

class FocusBlockRepository(private val dao: FocusBlockDao) : FocusBlockWriter {
    override suspend fun insert(startedAt: Long, endedAt: Long, xp: Int): Long =
        dao.insert(FocusBlockEntity(startedAt = startedAt, endedAt = endedAt, taskId = null, xp = xp))

    override suspend fun assign(blockId: Long, taskId: Long?) = dao.assign(blockId, taskId)

    suspend fun delete(id: Long) = dao.delete(id)

    fun observeStats(fromMillis: Long): Flow<List<TaskStat>> = dao.observeStats(fromMillis)

    fun observeUnassignedCount(fromMillis: Long): Flow<Int> = dao.countUnassigned(fromMillis)

    fun observeBlocksBetween(from: Long, to: Long): Flow<List<FocusBlockWithTask>> =
        dao.observeBlocksBetween(from, to)
}

class SuggestionRepository(private val dao: BreakSuggestionDao, private val clock: Clock) {
    fun observeAll(): Flow<List<BreakSuggestionEntity>> = dao.observeAll()

    fun observeEnabled(): Flow<List<BreakSuggestionEntity>> = dao.observeEnabled()

    suspend fun add(text: String): Long =
        dao.insert(BreakSuggestionEntity(text = text.trim(), createdAt = clock.now()))

    suspend fun update(suggestion: BreakSuggestionEntity) = dao.update(suggestion)

    suspend fun setEnabled(id: Long, enabled: Boolean) = dao.setEnabled(id, enabled)

    suspend fun delete(id: Long) = dao.delete(id)
}
