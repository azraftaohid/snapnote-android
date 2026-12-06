package me.azraftaohid.snapnote.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontLoadingStrategy
import me.azraftaohid.snapnote.core.model.TextFontOption
import me.azraftaohid.snapnote.core.rendering.FontProvider

val LocalFontProvider = staticCompositionLocalOf<FontProvider?> { null }

fun FontProvider.toComposeFontFamily(option: TextFontOption): FontFamily =
    cachedTypeface(option)?.let { FontFamily(it) }
        ?: FontFamily(
            Font(
                resId = fontRes(option),
                loadingStrategy = FontLoadingStrategy.Async,
            ),
        )

@Composable
fun TextFontOption.toComposeFontFamily(): FontFamily {
    val injectedProvider = LocalFontProvider.current
    val appContext = LocalContext.current.applicationContext
    val provider = injectedProvider ?: remember(appContext) { FontProvider(appContext) }
    val fontVersion by provider.loadedVersion.collectAsState()
    return remember(provider, this, fontVersion) { provider.toComposeFontFamily(this) }
}
