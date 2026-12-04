package me.azraftaohid.snapnote.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import me.azraftaohid.snapnote.core.model.TextFontOption
import me.azraftaohid.snapnote.core.rendering.FontProvider

val LocalFontProvider = staticCompositionLocalOf<FontProvider?> { null }

fun FontProvider.toComposeFontFamily(option: TextFontOption): FontFamily = FontFamily(typeface(option))

@Composable
fun TextFontOption.toComposeFontFamily(): FontFamily {
    val injectedProvider = LocalFontProvider.current
    val appContext = LocalContext.current.applicationContext
    val provider = injectedProvider ?: remember(appContext) { FontProvider(appContext) }
    return remember(provider, this) { provider.toComposeFontFamily(this) }
}
