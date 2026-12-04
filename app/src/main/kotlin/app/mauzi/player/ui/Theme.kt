package app.mauzi.player.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val Accent = Color(0xFF7DD3C0)

private val MauziColors = darkColorScheme(
    primary = Accent,
    onPrimary = Color(0xFF06241E),
    primaryContainer = Color(0xFF1F3D37),
    onPrimaryContainer = Color(0xFFD5F5EE),
    secondary = Color(0xFFA1A1AA),
    onSecondary = Color(0xFF0D0D0F),
    secondaryContainer = Color(0xFF26262A),
    onSecondaryContainer = Color.White,
    background = Color(0xFF0D0D0F),
    onBackground = Color.White,
    surface = Color(0xFF0D0D0F),
    onSurface = Color.White,
    surfaceVariant = Color(0xFF1C1C1F),
    onSurfaceVariant = Color(0xFFB4B4BC),
    outline = Color(0xFF52525B),
    outlineVariant = Color(0xFF2E2E33),
    surfaceContainerLowest = Color(0xFF08080A),
    surfaceContainerLow = Color(0xFF131316),
    surfaceContainer = Color(0xFF161619),
    surfaceContainerHigh = Color(0xFF1F1F23),
    surfaceContainerHighest = Color(0xFF27272B),
)

private val MauziShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun MauziTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MauziColors,
        shapes = MauziShapes,
        content = content,
    )
}
