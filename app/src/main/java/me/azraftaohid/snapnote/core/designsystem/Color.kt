package me.azraftaohid.snapnote.core.designsystem

import androidx.compose.ui.graphics.Color

// Neutral matte-carbon surfaces & chrome (no blue cast against user photographs).
val ObsidianBackground = Color(0xFF0B0C0E)
val ObsidianSurface = Color(0xFF14161A)
val ObsidianSurfaceVariant = Color(0xFF1C1F26)
val ObsidianElevated = Color(0xFF242832)
val SurfaceScrim = Color(0xC714161A) // ObsidianSurface @ 78% for floating HUD pills.
val HairlineBorder = Color(0x14FFFFFF) // White @ 8%.
val HairlineDivider = Color(0x0FFFFFFF) // White @ 6%.

// Primary accent.
val ShutterAmber = Color(0xFFFF9233)
val ShutterAmberBright = Color(0xFFFFB066)
val ShutterAmberContainer = Color(0xFF36200B)
val OnShutterAmber = Color(0xFF140B00)

// Secondary accent (Sketch mode / brush / secondary info only).
val StudioCyan = Color(0xFF38BDF8)
val StudioCyanContainer = Color(0xFF0B2C3E)
val OnStudioCyan = Color(0xFF001B29)

val CoralAlert = Color(0xFFFF5A5F)
val MintSuccess = Color(0xFF2DD4BF)

val TextPrimaryDark = Color(0xFFF4F5F7)
val TextSecondaryDark = Color(0xFF9CA3AF)
val TextMutedDark = Color(0xFF6B7280)

val AnnotationPalette =
    listOf(
        0xFFFFFFFF.toInt(), // Crisp White
        0xFFFF8A2B.toInt(), // Leica Amber
        0xFFFFE600.toInt(), // Street Yellow
        0xFF38BDF8.toInt(), // Cyan Blueprint
        0xFF2DD4BF.toInt(), // Neo Mint
        0xFFFF4D6D.toInt(), // Crimson Rose
        0xFFA855F7.toInt(), // Electric Violet
        0xFF111318.toInt(), // Ink Black
    )
