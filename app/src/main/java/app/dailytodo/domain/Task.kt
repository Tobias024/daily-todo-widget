package app.dailytodo.domain

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

enum class TaskStatus(val label: String) { TODO("To do"), DOING("Doing"), DONE("Done") }

/** El orden de declaración define el orden de prioridad (Must primero). */
enum class Priority(val label: String) { MUST("Must"), SHOULD("Should"), COULD("Could"), WONT("Won't") }

enum class TaskSize(val label: String) { XS("XS"), S("S"), M("M"), L("L"), XL("XL") }

/**
 * Tarea, tal cual se guarda en Room. `dirty` marca cambios locales pendientes de subir
 * (la "cola" offline) y `deleted` es un tombstone hasta que el borrado llega a Supabase.
 */
@Entity(tableName = "tasks", indices = [Index("dueDate"), Index("dirty")])
data class Task(
    @PrimaryKey val id: String,
    val title: String,
    val status: TaskStatus = TaskStatus.TODO,
    val priority: Priority? = null,
    val size: TaskSize? = null,
    val dueDate: LocalDate? = null,
    val dueTime: LocalTime? = null,
    val notes: String = "",
    val completedAt: Instant? = null,
    val createdAt: Instant,
    val updatedAt: Instant,
    val deleted: Boolean = false,
    val dirty: Boolean = true,
)
