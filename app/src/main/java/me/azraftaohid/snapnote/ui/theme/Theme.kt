package me.azraftaohid.snapnote.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import me.azraftaohid.snapnote.core.designsystem.LocalFontProvider
import me.azraftaohid.snapnote.core.rendering.FontProvider

private val SnapNoteDarkColorScheme =
    darkColorScheme(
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
        outline = Color(0xFF3A4256),
    )

@Composable
fun MyApplicationTheme(content: @Composable () -> Unit) {
    val injectedProvider = LocalFontProvider.current
    val appContext = LocalContext.current.applicationContext
    val fontProvider = injectedProvider ?: remember(appContext) { FontProvider(appContext) }
    val typography = remember(fontProvider) { createSnapNoteTypography(fontProvider) }

    MaterialTheme(
        colorScheme = SnapNoteDarkColorScheme,
        typography = typography,
        content = content,
    )
}
