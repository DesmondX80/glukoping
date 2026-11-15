package fi.libre3ping.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Tumma kojelauta (issue #1, ehdotus C). Sovellus on aina tumma. */
object Palette {
    val Background = Color(0xFF0F1418)
    val Surface = Color(0xFF1A2127)
    val SurfaceHigh = Color(0xFF242D34)
    val NavBar = Color(0xFF161C21)
    val Track = Color(0xFF2A343C)
    val Outline = Color(0xFF3A4650)
    val Text = Color(0xFFE8EEF2)
    val TextDim = Color(0xFF9AA7B0)
    val Accent = Color(0xFFF5B544)
    val OnAccent = Color(0xFF1C1300)
    val AccentContainer = Color(0xFF3A2E12)
    val Success = Color(0xFF5CD6A0)
    val SuccessContainer = Color(0xFF16352A)
    val Error = Color(0xFFFF8A80)
    val ErrorContainer = Color(0xFF3D1C1A)
}

private val scheme = darkColorScheme(
    primary = Palette.Accent,
    onPrimary = Palette.OnAccent,
    primaryContainer = Palette.AccentContainer,
    onPrimaryContainer = Palette.Accent,
    secondaryContainer = Palette.AccentContainer,
    onSecondaryContainer = Palette.Text,
    background = Palette.Background,
    onBackground = Palette.Text,
    surface = Palette.Background,
    onSurface = Palette.Text,
    surfaceVariant = Palette.Surface,
    onSurfaceVariant = Palette.TextDim,
    surfaceContainer = Palette.NavBar,
    surfaceContainerHigh = Palette.Surface,
    surfaceContainerHighest = Palette.SurfaceHigh,
    outline = Palette.Outline,
    outlineVariant = Palette.SurfaceHigh,
    error = Palette.Error,
    errorContainer = Palette.ErrorContainer,
)

@Composable
fun Libre3Theme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, content = content)
}
