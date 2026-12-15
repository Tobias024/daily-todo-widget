package app.dailytodo.data

import android.content.Context
import app.dailytodo.data.local.TaskDao
import app.dailytodo.domain.Task
import app.dailytodo.domain.TaskRules
import app.dailytodo.domain.TaskStatus
import app.dailytodo.notify.ReminderScheduler
import app.dailytodo.sync.SyncScheduler
import app.dailytodo.widget.TaskWidget
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

/**
 * Única puerta de escritura. Toda escritura va primero a Room (offline-first), queda marcada
 * `dirty` y después: refresca el widget, reprograma el recordatorio y encola una sync.
 */
class TaskRepository(
    private val context: Context,
    private val dao: TaskDao,
    private val reminders: ReminderScheduler,
) {
    fun observeAll(): Flow<List<Task>> = dao.observeAll()
    fun observe(id: String): Flow<Task?> = dao.observe(id)
    fun observeWidgetCandidates(today: LocalDate): Flow<List<Task>> = dao.observeDueUpTo(today)
    fun observePendingCount(): Flow<Int> = dao.observePendingCount()

    suspend fun get(id: String): Task? = dao.get(id)?.takeIf { !it.deleted }

    fun newDraft(): Task {
        val now = Instant.now()
        return Task(id = UUID.randomUUID().toString(), title = "", dueDate = LocalDate.now(), createdAt = now, updatedAt = now)
    }

    /** Crea o actualiza. `completedAt` se deriva del cambio de estado. */
    suspend fun save(task: Task) {
        val now = Instant.now()
        val previous = dao.get(task.id)
        val base = previous?.let { task.copy(status = it.status, completedAt = it.completedAt) } ?: task.copy(status = TaskStatus.TODO)
        val saved = TaskRules.withStatus(base, task.status, now).copy(
            title = task.title.trim(),
            dueTime = if (task.dueDate == null) null else task.dueTime,
            createdAt = previous?.createdAt ?: task.createdAt,
            updatedAt = now,
            dirty = true,
            deleted = false,
        )
        dao.upsert(saved)
        afterChange(saved)
    }

    suspend fun setStatus(id: String, status: TaskStatus) {
        val t = get(id) ?: return
        if (t.status == status) return
        val updated = TaskRules.withStatus(t, status, Instant.now()).copy(updatedAt = Instant.now(), dirty = true)
        dao.upsert(updated)
        afterChange(updated)
    }

    /** Check del widget/app: no-Done → Done; Done → To do. */
    suspend fun toggleDone(id: String) {
        val t = get(id) ?: return
        setStatus(id, if (t.status == TaskStatus.DONE) TaskStatus.TODO else TaskStatus.DONE)
    }

    /** Borrado lógico hasta que Supabase lo confirma. */
    suspend fun delete(id: String) {
        val t = dao.get(id) ?: return
        val tomb = t.copy(deleted = true, dirty = true, updatedAt = Instant.now())
        dao.upsert(tomb)
        afterChange(tomb)
    }

    suspend fun clearLocal() {
        dao.withReminders().forEach { reminders.cancel(it.id) }
        dao.clear()
        TaskWidget.refreshAll(context)
    }

    private suspend fun afterChange(task: Task) {
        reminders.schedule(task)
        TaskWidget.refreshAll(context)
        SyncScheduler.requestSync(context)
    }
}
