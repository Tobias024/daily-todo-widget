package app.dailytodo.domain

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

object TaskRules {

    /** Prioridad (Must primero, sin prioridad al final), después hora (sin hora al final), después título. */
    val byPriorityThenTime: Comparator<Task> =
        compareBy<Task> { it.priority?.ordinal ?: Int.MAX_VALUE }
            .thenBy { it.dueTime ?: LocalTime.MAX }
            .thenBy { it.dueDate ?: LocalDate.MAX }
            .thenBy { it.title.lowercase() }

    /**
     * Tareas del widget: de hoy o vencidas que no están en Done. Las que se completaron hoy
     * también se muestran (tachadas) para que otro toque las pueda devolver a To do.
     */
    fun widgetTasks(all: List<Task>, today: LocalDate, zone: ZoneId): List<Task> =
        all.filter { t ->
            val due = t.dueDate ?: return@filter false
            if (t.deleted || due.isAfter(today)) return@filter false
            when (t.status) {
                TaskStatus.DONE -> t.completedAt?.atZone(zone)?.toLocalDate() == today
                else -> true
            }
        }

    /** Agrupa por estado en el orden To do, Doing, Done y ordena cada grupo. Omite grupos vacíos. */
    fun groupByStatus(tasks: List<Task>): List<Pair<TaskStatus, List<Task>>> =
        TaskStatus.entries.mapNotNull { s ->
            tasks.filter { it.status == s }.sortedWith(byPriorityThenTime).takeIf { it.isNotEmpty() }?.let { s to it }
        }

    /** Agrupa por prioridad (Must..Won't, y "Sin prioridad" al final con clave null). */
    fun groupByPriority(tasks: List<Task>): List<Pair<Priority?, List<Task>>> =
        (Priority.entries + listOf(null)).mapNotNull { p ->
            tasks.filter { it.priority == p }.sortedWith(byPriorityThenTime).takeIf { it.isNotEmpty() }?.let { p to it }
        }

    fun isOverdue(t: Task, today: LocalDate): Boolean =
        t.status != TaskStatus.DONE && t.dueDate != null && t.dueDate.isBefore(today)

    /** Aplica la transición de estado y mantiene `completedAt` coherente. */
    fun withStatus(t: Task, status: TaskStatus, now: Instant): Task = t.copy(
        status = status,
        completedAt = when {
            status != TaskStatus.DONE -> null
            t.status == TaskStatus.DONE -> t.completedAt ?: now
            else -> now
        },
    )
}
