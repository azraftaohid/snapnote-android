package me.azraftaohid.snapnote.core.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import me.azraftaohid.snapnote.core.rendering.FontProvider

private val SnapNoteDarkColorScheme =
    darkColorScheme(
        primary = ShutterAmber,
        onPrimary = OnShutterAmber,
        primaryContainer = ShutterAmberContainer,
        onPrimaryContainer = ShutterAmberBright,
        secondary = StudioCyan,
        onSecondary = OnStudioCyan,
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
        outline = HairlineBorder,
        outlineVariant = HairlineDivider,
        surfaceContainer = ObsidianElevated,
        surfaceContainerHigh = ObsidianElevated,
    )

@Composable
fun SnapNoteTheme(content: @Composable () -> Unit) {
    val injectedProvider = LocalFontProvider.current
    val appContext = LocalContext.current.applicationContext
    val fontProvider = injectedProvider ?: remember(appContext) { FontProvider(appContext) }
    val fontVersion by fontProvider.loadedVersion.collectAsState()
    val typography = remember(fontProvider, fontVersion) { createSnapNoteTypography(fontProvider) }

    MaterialTheme(
        colorScheme = SnapNoteDarkColorScheme,
        typography = typography,
        content = content,
    )
}
