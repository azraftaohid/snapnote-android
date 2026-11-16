package com.example.data

import androidx.compose.ui.text.font.FontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PermanentMarkerFontFamily
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily

enum class PostCaptureBehavior(
    val title: String,
    val shortBadge: String,
    val description: String
) {
    INSTANT_TEXT(
        title = "Instant Text & Keyboard",
        shortBadge = "AUTO: TEXT",
        description = "Immediately opens the on-photo text input overlay and raises the software keyboard after shutter click."
    ),
    FREEHAND_SKETCH(
        title = "Freehand Sketch Canvas",
        shortBadge = "AUTO: SKETCH",
        description = "Immediately activates freehand drawing tools (Pen, Highlighter, Arrow, Neon) on the captured frame."
    ),
    ASK_EVERY_TIME(
        title = "Floating Mode Picker",
        shortBadge = "AUTO: PROMPT",
        description = "Freezes the captured frame and shows a quick-action pill to pick Text, Sketch, or Instant Save."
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
