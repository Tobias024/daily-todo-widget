package app.dailytodo.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

class TaskRulesTest {
    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 12, 15)
    private val now = Instant.parse("2026-12-15T12:00:00Z")

    private fun t(
        id: String, p: Priority? = null, time: LocalTime? = null, date: LocalDate? = today,
        status: TaskStatus = TaskStatus.TODO, completedAt: Instant? = null,
    ) = Task(id, "t$id", status, p, null, date, time, completedAt = completedAt, createdAt = now, updatedAt = now)

    @Test fun `ordena por prioridad y despues por hora`() {
        val list = listOf(
            t("a", Priority.COULD, LocalTime.of(8, 0)),
            t("b", Priority.MUST, LocalTime.of(18, 0)),
            t("c", Priority.MUST, LocalTime.of(9, 0)),
            t("d", null, LocalTime.of(7, 0)),
            t("e", Priority.MUST, null),
        ).sortedWith(TaskRules.byPriorityThenTime)
        assertEquals(listOf("c", "b", "e", "a", "d"), list.map { it.id })
    }

    @Test fun `widget muestra hoy y vencidas no Done, y Done completadas hoy`() {
        val all = listOf(
            t("hoy"),
            t("vencida", date = today.minusDays(3), status = TaskStatus.DOING),
            t("manana", date = today.plusDays(1)),
            t("sinFecha", date = null),
            t("doneHoy", status = TaskStatus.DONE, completedAt = now),
            t("doneAyer", date = today.minusDays(1), status = TaskStatus.DONE, completedAt = now.minusSeconds(86_400)),
        )
        val ids = TaskRules.widgetTasks(all, today, zone).map { it.id }.toSet()
        assertEquals(setOf("hoy", "vencida", "doneHoy"), ids)
    }

    @Test fun `agrupa por estado en orden To do, Doing, Done`() {
        val groups = TaskRules.groupByStatus(listOf(t("1", status = TaskStatus.DONE), t("2"), t("3", status = TaskStatus.DOING)))
        assertEquals(listOf(TaskStatus.TODO, TaskStatus.DOING, TaskStatus.DONE), groups.map { it.first })
    }

    @Test fun `toggle a Done fija completedAt y volver a To do lo borra`() {
        val done = TaskRules.withStatus(t("x"), TaskStatus.DONE, now)
        assertEquals(now, done.completedAt)
        assertNull(TaskRules.withStatus(done, TaskStatus.TODO, now).completedAt)
    }
}
