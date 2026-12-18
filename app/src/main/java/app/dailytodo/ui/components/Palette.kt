package app.dailytodo.ui.components

import androidx.compose.ui.graphics.Color
import app.dailytodo.domain.Priority
import app.dailytodo.ui.theme.Terminal

/** Colores por prioridad sobre la paleta terminal. Compartidos por la app y el widget. */
object Palette {
    fun priority(p: Priority?): Color = when (p) {
        Priority.MUST -> Terminal.error
        Priority.SHOULD -> Terminal.tertiary
        Priority.COULD -> Terminal.primary
        Priority.WONT, null -> Terminal.outline
    }

    fun onPriority(p: Priority?): Color = when (p) {
        Priority.MUST -> Terminal.onError
        Priority.SHOULD -> Terminal.onTertiary
        Priority.COULD -> Terminal.onPrimary
        Priority.WONT, null -> Terminal.onSurface
    }

    val overdue = Terminal.error
}
