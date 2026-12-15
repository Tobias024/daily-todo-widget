package app.dailytodo.data.remote

import app.dailytodo.domain.Priority
import app.dailytodo.domain.Task
import app.dailytodo.domain.TaskSize
import app.dailytodo.domain.TaskStatus
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.OffsetDateTime

/** Fila de `public.tasks`. `user_id` no se manda: lo completa `default auth.uid()`. */
@Serializable
data class RemoteTask(
    val id: String,
    val title: String,
    val status: String,
    val priority: String?,
    val size: String?,
    @SerialName("due_date") val dueDate: String?,
    @SerialName("due_time") val dueTime: String?,
    val notes: String,
    @SerialName("completed_at") val completedAt: String?,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    val deleted: Boolean,
    // Solo lectura: el trigger del servidor lo pisa siempre.
    @SerialName("synced_at") val syncedAt: String? = null,
)

private fun ts(s: String): Instant = OffsetDateTime.parse(s).toInstant()

fun Task.toRemote() = RemoteTask(
    id = id,
    title = title,
    status = status.name,
    priority = priority?.name,
    size = size?.name,
    dueDate = dueDate?.toString(),
    dueTime = dueTime?.toString(),
    notes = notes,
    completedAt = completedAt?.toString(),
    createdAt = createdAt.toString(),
    updatedAt = updatedAt.toString(),
    deleted = deleted,
)

fun RemoteTask.toLocal() = Task(
    id = id,
    title = title,
    status = TaskStatus.valueOf(status),
    priority = priority?.let(Priority::valueOf),
    size = size?.let(TaskSize::valueOf),
    dueDate = dueDate?.let(LocalDate::parse),
    dueTime = dueTime?.let(LocalTime::parse),
    notes = notes,
    completedAt = completedAt?.let(::ts),
    createdAt = ts(createdAt),
    updatedAt = ts(updatedAt),
    deleted = deleted,
    dirty = false,
)

fun RemoteTask.updatedInstant(): Instant = ts(updatedAt)
