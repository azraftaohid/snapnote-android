package me.azraftaohid.snapnote.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val SnapNoteDarkColorScheme = darkColorScheme(
    primary = ShutterAmber,
    onPrimary = OnShutterAmber,
    primaryContainer = ShutterAmberContainer,
    onPrimaryContainer = ShutterAmberBright,
    secondary = StudioCyan,
    onSecondary = Color(0xFF001E2C),
    secondaryContainer = StudioCyanContainer,
    onSecondaryContainer = StudioCyan,
    tertiary = MintSuccess,
    background = ObsidianBackground,
    onBackground = TextPrimaryDark,
    surface = ObsidianSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = TextSecondaryDark,
    error = CoralAlert,
    outline = Color(0xFF3A4256)
)

@Composable
fun MyApplicationTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = SnapNoteDarkColorScheme,
        typography = Typography,
        content = content
    )
}
