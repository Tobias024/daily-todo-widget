package app.dailytodo.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import app.dailytodo.domain.Task
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks WHERE deleted = 0")
    fun observeAll(): Flow<List<Task>>

    @Query("SELECT * FROM tasks WHERE id = :id AND deleted = 0")
    fun observe(id: String): Flow<Task?>

    /** Candidatas del widget: con fecha <= hoy (el filtro fino está en TaskRules). */
    @Query("SELECT * FROM tasks WHERE deleted = 0 AND dueDate IS NOT NULL AND dueDate <= :today")
    fun observeDueUpTo(today: LocalDate): Flow<List<Task>>

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun get(id: String): Task?

    @Upsert
    suspend fun upsert(task: Task)

    @Query("SELECT * FROM tasks WHERE dirty = 1")
    suspend fun pending(): List<Task>

    @Query("SELECT COUNT(*) FROM tasks WHERE dirty = 1")
    fun observePendingCount(): Flow<Int>

    /** Solo limpia si nadie la volvió a editar mientras se subía. */
    @Query("UPDATE tasks SET dirty = 0 WHERE id = :id AND updatedAt = :updatedAt")
    suspend fun markSynced(id: String, updatedAt: Instant)

    @Query("DELETE FROM tasks WHERE deleted = 1 AND dirty = 0")
    suspend fun purgeSyncedTombstones()

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun hardDelete(id: String)

    @Query("SELECT * FROM tasks WHERE deleted = 0 AND status != 'DONE' AND dueDate IS NOT NULL AND dueTime IS NOT NULL")
    suspend fun withReminders(): List<Task>

    @Query("DELETE FROM tasks")
    suspend fun clear()
}
