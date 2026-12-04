package me.azraftaohid.snapnote.data

import androidx.compose.ui.text.font.FontFamily
import me.azraftaohid.snapnote.ui.theme.JetBrainsMonoFontFamily
import me.azraftaohid.snapnote.ui.theme.PermanentMarkerFontFamily
import me.azraftaohid.snapnote.ui.theme.PlusJakartaSansFontFamily
import me.azraftaohid.snapnote.ui.theme.SpaceGroteskFontFamily

enum class PostCaptureBehavior(
    val title: String,
    val shortBadge: String,
    val description: String
) {
    INSTANT_TEXT(
        title = "Instant Text & Keyboard",
        shortBadge = "AUTO: TEXT",
        description = "Open text input and keyboard right after capture."
    ),
    FREEHAND_SKETCH(
        title = "Freehand Sketch Canvas",
        shortBadge = "AUTO: SKETCH",
        description = "Start drawing immediately on the captured photo."
    ),
    ASK_EVERY_TIME(
        title = "Choose After Capture",
        shortBadge = "AUTO: PROMPT",
        description = "Choose Text or Sketch manually after capture."
    )
}

enum class ActiveAnnotationTool {
    TEXT,
    SKETCH,
    NONE
}

enum class TextBgStyle(val label: String) {
    TRANSLUCENT_PILL("Glass Pill"),
    SOLID_BANNER("Solid Tag"),
    OUTLINE_SHADOW("Clean Shadow"),
    TECHNICAL_STAMP("Stamp Box")
}

enum class TextFontOption(val label: String) {
    DISPLAY_GROTESK("Grotesk"),
    CLEAN_SANS("Jakarta"),
    MARKER_HAND("Marker"),
    MONO_CODE("Mono");

    fun toComposeFontFamily(): FontFamily = when (this) {
        DISPLAY_GROTESK -> SpaceGroteskFontFamily
        CLEAN_SANS -> PlusJakartaSansFontFamily
        MARKER_HAND -> PermanentMarkerFontFamily
        MONO_CODE -> JetBrainsMonoFontFamily
    }
}

enum class BrushType(val label: String) {
    INK_PEN("Ink Pen"),
    HIGHLIGHTER("Highlighter"),
    ARROW_CALLOUT("Arrow"),
    NEON_GLOW("Neon Glow")
}

enum class CameraAspectRatio(
    val label: String,
    val hudLabel: String,
    val portraitWidthOverHeight: Float?
) {
    RATIO_4_3(label = "4:3", hudLabel = "4:3", portraitWidthOverHeight = 3f / 4f),
    RATIO_16_9(label = "16:9", hudLabel = "16:9", portraitWidthOverHeight = 9f / 16f),
    RATIO_1_1(label = "1:1", hudLabel = "1:1", portraitWidthOverHeight = 1f),
    FULL(label = "Full", hudLabel = "FULL", portraitWidthOverHeight = null);

    /**
     * Computes the orientation-aware frame width/height ratio matching what is framed on screen.
     */
    fun targetWidthOverHeight(containerWidth: Float, containerHeight: Float): Float {
        val safeW = containerWidth.coerceAtLeast(1f)
        val safeH = containerHeight.coerceAtLeast(1f)
        val basePortrait = portraitWidthOverHeight ?: return (safeW / safeH)
        if (basePortrait == 1f) return 1f
        val isLandscape = safeW > safeH
        return if (isLandscape) 1f / basePortrait else basePortrait
    }

    /**
     * Groups ratios into their optimal native CameraX hardware sensor bucket (4:3 vs 16:9)
     * so switching between 4:3 <-> 1:1 or 16:9 <-> Full avoids unnecessary camera rebinds.
     */
    val usesWideSensorBucket: Boolean
        get() = this == RATIO_16_9 || this == FULL

    fun next(): CameraAspectRatio = when (this) {
        RATIO_4_3 -> RATIO_16_9
        RATIO_16_9 -> RATIO_1_1
        RATIO_1_1 -> FULL
        FULL -> RATIO_4_3
    }
}

data class NormalizedPoint(
    val x: Float,
    val y: Float
)

data class SketchStroke(
    val id: String,
    val points: List<NormalizedPoint>,
    val colorArgb: Int,
    val strokeWidthDp: Float,
    val brushType: BrushType
)

data class TextOverlayItem(
    val id: String,
    val text: String,
    val normalizedX: Float = 0.5f,
    val normalizedY: Float = 0.42f,
    val colorArgb: Int = 0xFFFFFFFF.toInt(),
    val fontSizeSp: Float = 24f,
    val bgStyle: TextBgStyle = TextBgStyle.TRANSLUCENT_PILL,
    val fontOption: TextFontOption = TextFontOption.DISPLAY_GROTESK
)

data class SnapNoteSettings(
    val postCaptureBehavior: PostCaptureBehavior = PostCaptureBehavior.INSTANT_TEXT,
    val autoShowKeyboardInTextMode: Boolean = true,
    val defaultTextBgStyle: TextBgStyle = TextBgStyle.TRANSLUCENT_PILL,
    val defaultTextFont: TextFontOption = TextFontOption.DISPLAY_GROTESK,
    val defaultTextSizeSp: Float = 24f,
    val defaultTextColorArgb: Int = 0xFFFFFFFF.toInt(),
    val defaultBrushType: BrushType = BrushType.INK_PEN,
    val defaultBrushColorArgb: Int = 0xFFFF8A2B.toInt(),
    val defaultBrushWidthDp: Float = 6f,
    val cameraAspectRatio: CameraAspectRatio = CameraAspectRatio.RATIO_4_3,
    val autoStampTimestamp: Boolean = true,
    val showCompositionGrid: Boolean = true,
    val hapticFeedback: Boolean = true,
    val showWorkflowHints: Boolean = false
)

data class SavedSnapItem(
    val id: String,
    val filePath: String,
    val baseFilePath: String = "",
    val createdAtMillis: Long,
    val primaryCaption: String,
    val textLayerCount: Int,
    val strokeCount: Int,
    val width: Int,
    val height: Int,
    val textOverlays: List<TextOverlayItem> = emptyList(),
    val strokes: List<SketchStroke> = emptyList()
)
