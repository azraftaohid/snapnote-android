package me.azraftaohid.snapnote.core.model

enum class PostCaptureBehavior {
    INSTANT_TEXT,
    FREEHAND_SKETCH,
    ASK_EVERY_TIME,
}

enum class ActiveAnnotationTool {
    TEXT,
    SKETCH,
    NONE,
}

enum class TextBgStyle {
    TRANSLUCENT_PILL,
    SOLID_BANNER,
    OUTLINE_SHADOW,
    TECHNICAL_STAMP,
}

enum class TextFontOption {
    DISPLAY_GROTESK,
    CLEAN_SANS,
    MARKER_HAND,
    MONO_CODE,
}

enum class BrushType {
    INK_PEN,
    HIGHLIGHTER,
    ARROW_CALLOUT,
    NEON_GLOW,
}

enum class CameraAspectRatio(
    val portraitWidthOverHeight: Float?,
) {
    RATIO_4_3(portraitWidthOverHeight = 3f / 4f),
    RATIO_16_9(portraitWidthOverHeight = 9f / 16f),
    RATIO_1_1(portraitWidthOverHeight = 1f),
    FULL(portraitWidthOverHeight = null),
    ;

    fun targetWidthOverHeight(
        containerWidth: Float,
        containerHeight: Float,
    ): Float {
        val safeW = containerWidth.coerceAtLeast(1f)
        val safeH = containerHeight.coerceAtLeast(1f)
        val basePortrait = portraitWidthOverHeight ?: return (safeW / safeH)
        if (basePortrait == 1f) return 1f
        val isLandscape = safeW > safeH
        return if (isLandscape) 1f / basePortrait else basePortrait
    }

    val usesWideSensorBucket: Boolean
        get() = this == RATIO_16_9 || this == FULL

    fun next(): CameraAspectRatio =
        when (this) {
            RATIO_4_3 -> RATIO_16_9
            RATIO_16_9 -> RATIO_1_1
            RATIO_1_1 -> FULL
            FULL -> RATIO_4_3
        }
}

data class NormalizedPoint(
    val x: Float,
    val y: Float,
)

data class SketchStroke(
    val id: String,
    val points: List<NormalizedPoint>,
    val colorArgb: Int,
    val strokeWidthDp: Float,
    val brushType: BrushType,
)

data class TextOverlayItem(
    val id: String,
    val text: String,
    val normalizedX: Float = 0.5f,
    val normalizedY: Float = 0.42f,
    val colorArgb: Int = 0xFFFFFFFF.toInt(),
    val fontSizeSp: Float = 24f,
    val bgStyle: TextBgStyle = TextBgStyle.TRANSLUCENT_PILL,
    val fontOption: TextFontOption = TextFontOption.DISPLAY_GROTESK,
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
    val showWorkflowHints: Boolean = false,
) {
    companion object {
        const val MIN_TEXT_SIZE_SP: Float = 14f
        const val MAX_TEXT_SIZE_SP: Float = 48f
        const val MIN_BRUSH_WIDTH_DP: Float = 2f
        const val MAX_BRUSH_WIDTH_DP: Float = 22f
    }
}

data class SettingsPatch(
    val postCaptureBehavior: PostCaptureBehavior? = null,
    val autoShowKeyboardInTextMode: Boolean? = null,
    val defaultTextBgStyle: TextBgStyle? = null,
    val defaultTextFont: TextFontOption? = null,
    val defaultTextSizeSp: Float? = null,
    val defaultTextColorArgb: Int? = null,
    val defaultBrushType: BrushType? = null,
    val defaultBrushColorArgb: Int? = null,
    val defaultBrushWidthDp: Float? = null,
    val cameraAspectRatio: CameraAspectRatio? = null,
    val autoStampTimestamp: Boolean? = null,
    val showCompositionGrid: Boolean? = null,
    val hapticFeedback: Boolean? = null,
    val showWorkflowHints: Boolean? = null,
)

fun SnapNoteSettings.toPatch(): SettingsPatch =
    SettingsPatch(
        postCaptureBehavior = postCaptureBehavior,
        autoShowKeyboardInTextMode = autoShowKeyboardInTextMode,
        defaultTextBgStyle = defaultTextBgStyle,
        defaultTextFont = defaultTextFont,
        defaultTextSizeSp = defaultTextSizeSp,
        defaultTextColorArgb = defaultTextColorArgb,
        defaultBrushType = defaultBrushType,
        defaultBrushColorArgb = defaultBrushColorArgb,
        defaultBrushWidthDp = defaultBrushWidthDp,
        cameraAspectRatio = cameraAspectRatio,
        autoStampTimestamp = autoStampTimestamp,
        showCompositionGrid = showCompositionGrid,
        hapticFeedback = hapticFeedback,
        showWorkflowHints = showWorkflowHints,
    )

data class AnnotationDoc(
    val textOverlays: List<TextOverlayItem> = emptyList(),
    val strokes: List<SketchStroke> = emptyList(),
)

data class Snap(
    val id: String,
    val baseFile: String,
    val renderFile: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val galleryUri: String? = null,
    val width: Int,
    val height: Int,
    val caption: String,
    val annotations: AnnotationDoc = AnnotationDoc(),
)

data class Draft(
    val id: String,
    val snapId: String? = null,
    val baseFile: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val width: Int,
    val height: Int,
    val annotations: AnnotationDoc = AnnotationDoc(),
)
