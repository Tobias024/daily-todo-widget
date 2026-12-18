package app.dailytodo.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.dailytodo.R

/**
 * Estética "terminal": tokens Breeze-dark / Konsole compartidos con Mobile-File-system
 * (rama feature/terminal-gallery, res/values/colors_terminal.xml). Siempre oscuro.
 */
object Terminal {
    val primary = Color(0xFF2A7AB0)
    val onPrimary = Color(0xFFEAF4FB)
    val primaryContainer = Color(0xFF123047)
    val onPrimaryContainer = Color(0xFFA9D3F0)
    val secondary = Color(0xFF16A394)
    val onSecondary = Color(0xFFE8FBF8)
    val secondaryContainer = Color(0xFF134A43)
    val onSecondaryContainer = Color(0xFFB8F3EA)
    val tertiary = Color(0xFFF67400)
    val onTertiary = Color(0xFF3A1A00)
    val tertiaryContainer = Color(0xFF5A2E00)
    val onTertiaryContainer = Color(0xFFFFDCC2)
    val error = Color(0xFFFF6B6B)
    val onError = Color(0xFF3E0000)
    val surface = Color(0xFF141A21)
    val onSurface = Color(0xFFE1E8EF)
    val onSurfaceVariant = Color(0xFF93A4B6)
    val surfaceContainerLowest = Color(0xFF0E1318)
    val surfaceContainerLow = Color(0xFF18202A)
    val surfaceContainer = Color(0xFF1C2530)
    val surfaceContainerHigh = Color(0xFF232D39)
    val surfaceContainerHighest = Color(0xFF2B3644)
    val outline = Color(0xFF475668)
    val outlineVariant = Color(0xFF2C3846)

    /** ~85% opaco: el fondo de pantalla se ve apenas detrás del contenido. */
    val windowScrim = Color(0xD90C1218)
    val appBar = Color(0x800C1218)
}

val TerminalColors = darkColorScheme(
    primary = Terminal.primary,
    onPrimary = Terminal.onPrimary,
    primaryContainer = Terminal.primaryContainer,
    onPrimaryContainer = Terminal.onPrimaryContainer,
    inversePrimary = Terminal.primaryContainer,
    secondary = Terminal.secondary,
    onSecondary = Terminal.onSecondary,
    secondaryContainer = Terminal.secondaryContainer,
    onSecondaryContainer = Terminal.onSecondaryContainer,
    tertiary = Terminal.tertiary,
    onTertiary = Terminal.onTertiary,
    tertiaryContainer = Terminal.tertiaryContainer,
    onTertiaryContainer = Terminal.onTertiaryContainer,
    error = Terminal.error,
    onError = Terminal.onError,
    background = Terminal.surface,
    onBackground = Terminal.onSurface,
    surface = Terminal.surface,
    onSurface = Terminal.onSurface,
    surfaceVariant = Terminal.surfaceContainerHighest,
    onSurfaceVariant = Terminal.onSurfaceVariant,
    surfaceTint = Terminal.primary,
    inverseSurface = Terminal.onSurface,
    inverseOnSurface = Terminal.surface,
    outline = Terminal.outline,
    outlineVariant = Terminal.outlineVariant,
    surfaceBright = Terminal.surfaceContainerHighest,
    surfaceDim = Terminal.surface,
    surfaceContainerLowest = Terminal.surfaceContainerLowest,
    surfaceContainerLow = Terminal.surfaceContainerLow,
    surfaceContainer = Terminal.surfaceContainer,
    surfaceContainerHigh = Terminal.surfaceContainerHigh,
    surfaceContainerHighest = Terminal.surfaceContainerHighest,
)

val JetBrainsMono = FontFamily(
    Font(R.font.jetbrains_mono_regular, FontWeight.Normal),
    Font(R.font.jetbrains_mono_medium, FontWeight.Medium),
    Font(R.font.jetbrains_mono_bold, FontWeight.Bold),
)

private fun TextStyle.mono(weight: FontWeight) = copy(fontFamily = JetBrainsMono, fontWeight = weight, letterSpacing = 0.sp)

private val TerminalTypography = Typography().run {
    Typography(
        displayLarge = displayLarge.mono(FontWeight.Medium),
        displayMedium = displayMedium.mono(FontWeight.Medium),
        displaySmall = displaySmall.mono(FontWeight.Medium),
        headlineLarge = headlineLarge.mono(FontWeight.Bold),
        headlineMedium = headlineMedium.mono(FontWeight.Bold),
        headlineSmall = headlineSmall.mono(FontWeight.Bold),
        titleLarge = titleLarge.mono(FontWeight.Bold),
        titleMedium = titleMedium.mono(FontWeight.Medium),
        titleSmall = titleSmall.mono(FontWeight.Medium),
        bodyLarge = bodyLarge.mono(FontWeight.Normal),
        bodyMedium = bodyMedium.mono(FontWeight.Normal),
        bodySmall = bodySmall.mono(FontWeight.Normal),
        labelLarge = labelLarge.mono(FontWeight.Medium),
        labelMedium = labelMedium.mono(FontWeight.Medium),
        labelSmall = labelSmall.mono(FontWeight.Medium),
    )
}

private val TerminalShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(4.dp),
    medium = RoundedCornerShape(6.dp),
    large = RoundedCornerShape(10.dp),
    extraLarge = RoundedCornerShape(10.dp),
)

@Composable
fun DailyTodoTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = TerminalColors, typography = TerminalTypography, shapes = TerminalShapes, content = content)
}
