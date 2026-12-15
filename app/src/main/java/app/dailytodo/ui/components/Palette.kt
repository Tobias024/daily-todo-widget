package app.dailytodo.ui.components

import androidx.compose.ui.graphics.Color
import app.dailytodo.domain.Priority

/** Colores de chip por prioridad (día / noche). Compartidos por la app y el widget. */
object Palette {
    fun priorityDay(p: Priority?): Color = when (p) {
        Priority.MUST -> Color(0xFFC62828)
        Priority.SHOULD -> Color(0xFFEF6C00)
        Priority.COULD -> Color(0xFF1565C0)
        Priority.WONT -> Color(0xFF616161)
        null -> Color(0xFF9E9E9E)
    }

    fun priorityNight(p: Priority?): Color = when (p) {
        Priority.MUST -> Color(0xFFEF5350)
        Priority.SHOULD -> Color(0xFFFFA726)
        Priority.COULD -> Color(0xFF64B5F6)
        Priority.WONT -> Color(0xFF9E9E9E)
        null -> Color(0xFF757575)
    }

    val onChip = Color.White
    val overdueDay = Color(0xFFC62828)
    val overdueNight = Color(0xFFEF9A9A)
}
