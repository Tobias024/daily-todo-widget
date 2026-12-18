package app.dailytodo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import app.dailytodo.domain.Priority
import app.dailytodo.domain.Task
import app.dailytodo.domain.TaskSize
import app.dailytodo.domain.TaskStatus
import app.dailytodo.ui.board.BoardContent
import app.dailytodo.ui.theme.DailyTodoTheme
import app.dailytodo.ui.theme.Terminal
import org.junit.Rule
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/** Capturas de la UI sin dispositivo: ./gradlew recordPaparazziDebug (salida en app/src/test/snapshots). */
class ScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5)

    private val now = Instant.now()
    private val today = LocalDate.now()

    private fun task(
        id: String, title: String, status: TaskStatus, p: Priority?, size: TaskSize?,
        time: LocalTime? = null, date: LocalDate? = today,
    ) = Task(id, title, status, p, size, date, time, createdAt = now, updatedAt = now,
        completedAt = if (status == TaskStatus.DONE) now else null)

    private val sample = listOf(
        task("1", "Pagar expensas", TaskStatus.TODO, Priority.MUST, TaskSize.XS, LocalTime.of(10, 0)),
        task("2", "Revisar PR del widget", TaskStatus.TODO, Priority.SHOULD, TaskSize.M, LocalTime.of(15, 30)),
        task("3", "Comprar filtro de agua", TaskStatus.TODO, Priority.COULD, TaskSize.S, date = today.minusDays(2)),
        task("4", "Ordenar fotos", TaskStatus.TODO, Priority.WONT, TaskSize.L),
        task("5", "Migrar tablero de Notion", TaskStatus.DOING, Priority.MUST, TaskSize.XL),
        task("6", "Rutina de gimnasio", TaskStatus.DONE, Priority.SHOULD, TaskSize.M, LocalTime.of(8, 0)),
    )

    /** Simula el fondo de pantalla del teléfono detrás de la ventana translúcida. */
    @Composable
    private fun OverWallpaper(content: @Composable () -> Unit) {
        DailyTodoTheme {
            Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF1E4D6B), Color(0xFF3B2A55), Color(0xFF0F3A33))))) {
                Box(Modifier.fillMaxSize().background(Terminal.windowScrim)) {
                    Surface(color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface) { content() }
                }
            }
        }
    }

    private fun board(tab: Int) = paparazzi.snapshot {
        OverWallpaper {
            BoardContent(
                tasks = sample, pending = 2, lastSync = now,
                onOpen = {}, onNew = {}, onToggleDone = {}, onMove = { _, _ -> }, onSync = {}, onLogout = {},
                initialTab = tab,
            )
        }
    }

    @Test fun kanban() = board(0)
    @Test fun porPrioridad() = board(1)
}
