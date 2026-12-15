package app.dailytodo.widget

import androidx.glance.material3.ColorProviders
import app.dailytodo.ui.theme.DarkColors
import app.dailytodo.ui.theme.LightColors

/** Tema claro/oscuro del widget: sigue el modo del sistema. */
object WidgetColors {
    val scheme = ColorProviders(light = LightColors, dark = DarkColors)
}
