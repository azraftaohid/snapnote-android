package me.azraftaohid.snapnote.core.rendering

import android.graphics.Color
import me.azraftaohid.snapnote.core.model.SnapNoteSettings
import me.azraftaohid.snapnote.core.model.TextBgStyle
import kotlin.math.min
import kotlin.math.pow

/**
 * Single source of truth for all annotation geometry, alpha, color, and contrast rules
 * shared between [AnnotationRenderer] and Studio's live text input overlay.
 */
object AnnotationRenderSpec {
    const val BASE_REFERENCE_DIMENSION_PX: Float = 390f

    const val MIN_NORMALIZED_COORD: Float = 0.02f
    const val MAX_NORMALIZED_COORD: Float = 0.98f

    const val MAX_TEXT_WIDTH_FRACTION: Float = 0.78f
    const val TEXT_LINE_SPACING_MULTIPLIER: Float = 1.05f
    const val TEXT_PAD_H_DP: Float = 14f
    const val TEXT_PAD_V_DP: Float = 8f
    const val TEXT_MIN_FONT_SIZE_SP: Float = SnapNoteSettings.MIN_TEXT_SIZE_SP
    const val TEXT_MAX_FONT_SIZE_SP: Float = SnapNoteSettings.MAX_TEXT_SIZE_SP

    const val HIGHLIGHTER_WIDTH_MULTIPLIER: Float = 2.4f
    const val HIGHLIGHTER_ALPHA: Int = 0x78

    const val ARROW_WIDTH_MULTIPLIER: Float = 1.2f
    const val ARROW_HEAD_LENGTH_MULTIPLIER: Float = 4.5f
    const val ARROW_WING_ANGLE_DEGREES: Double = 28.0
    const val MIN_ARROW_LENGTH_DP: Float = 12f

    const val BRUSH_MIN_WIDTH_DP: Float = SnapNoteSettings.MIN_BRUSH_WIDTH_DP
    const val BRUSH_MAX_WIDTH_DP: Float = SnapNoteSettings.MAX_BRUSH_WIDTH_DP

    const val SOLID_BANNER_DARK_TEXT_ARGB: Int = 0xFF111318.toInt()
    const val SOLID_BANNER_LIGHT_TEXT_ARGB: Int = 0xFFFFFFFF.toInt()

    const val TRANSLUCENT_PILL_BG_ARGB: Int = 0xBF0E1118.toInt()
    const val TRANSLUCENT_PILL_BORDER_ALPHA: Int = 0x8C
    const val TRANSLUCENT_PILL_BORDER_WIDTH_DP: Float = 1.5f
    const val TRANSLUCENT_PILL_RADIUS_DP: Float = 18f

    const val SOLID_BANNER_RADIUS_DP: Float = 12f

    const val TECHNICAL_STAMP_BG_ARGB: Int = 0x990A0C12.toInt()
    const val TECHNICAL_STAMP_BORDER_WIDTH_DP: Float = 2f
    const val TECHNICAL_STAMP_RADIUS_DP: Float = 4f

    const val OUTLINE_SHADOW_EDITING_BG_ARGB: Int = 0x40000000
    const val OUTLINE_SHADOW_RADIUS_FACTOR: Float = 0.25f
    const val OUTLINE_SHADOW_DX_DP: Float = 2f
    const val OUTLINE_SHADOW_DY_DP: Float = 3f
    const val OUTLINE_SHADOW_COLOR_ARGB: Int = 0xDC000000.toInt()

    const val TIMESTAMP_TEXT_SIZE_SP: Float = 12f
    const val TIMESTAMP_TEXT_COLOR_ARGB: Int = 0xFFFF9E44.toInt()
    const val TIMESTAMP_BG_COLOR_ARGB: Int = 0xA50C0E14.toInt()
    const val TIMESTAMP_PAD_H_DP: Float = 10f
    const val TIMESTAMP_PAD_V_DP: Float = 7f
    const val TIMESTAMP_MARGIN_DP: Float = 12f
    const val TIMESTAMP_CORNER_RADIUS_DP: Float = 6f
    const val TIMESTAMP_SHADOW_RADIUS_DP: Float = 3f
    const val TIMESTAMP_SHADOW_DY_DP: Float = 1.5f

    const val DRAG_OVER_TRASH_SCALE: Float = 0.82f
    const val DRAG_OVER_TRASH_ALPHA: Float = 0.7f

    data class GlowStrokeLayer(
        val widthMultiplier: Float,
        val alpha: Int,
        val useWhiteCore: Boolean = false,
    )

    /**
     * Layered alpha strokes used for [me.azraftaohid.snapnote.core.model.BrushType.NEON_GLOW]
     * so hardware-accelerated preview canvases and software export bitmaps match pixel-for-pixel
     * without relying on BlurMaskFilter.
     */
    val NEON_GLOW_LAYERS: List<GlowStrokeLayer> =
        listOf(
            GlowStrokeLayer(widthMultiplier = 3.0f, alpha = 0x2E, useWhiteCore = false),
            GlowStrokeLayer(widthMultiplier = 2.1f, alpha = 0x59, useWhiteCore = false),
            GlowStrokeLayer(widthMultiplier = 1.35f, alpha = 0xAA, useWhiteCore = false),
            GlowStrokeLayer(widthMultiplier = 0.65f, alpha = 0xFF, useWhiteCore = true),
        )

    fun scaleFactor(
        widthPx: Float,
        heightPx: Float,
    ): Float = (min(widthPx, heightPx) / BASE_REFERENCE_DIMENSION_PX).coerceAtLeast(0.01f)

    fun minArrowLengthPx(scaleFactor: Float): Float = MIN_ARROW_LENGTH_DP * scaleFactor

    fun textCornerRadiusDp(bgStyle: TextBgStyle): Float =
        when (bgStyle) {
            TextBgStyle.TECHNICAL_STAMP -> TECHNICAL_STAMP_RADIUS_DP
            TextBgStyle.SOLID_BANNER -> SOLID_BANNER_RADIUS_DP
            TextBgStyle.TRANSLUCENT_PILL,
            TextBgStyle.OUTLINE_SHADOW,
            -> TRANSLUCENT_PILL_RADIUS_DP
        }

    fun textColorArgb(
        bgStyle: TextBgStyle,
        selectedColorArgb: Int,
    ): Int =
        when (bgStyle) {
            TextBgStyle.SOLID_BANNER -> solidBannerTextColorArgb(selectedColorArgb)
            TextBgStyle.TRANSLUCENT_PILL,
            TextBgStyle.OUTLINE_SHADOW,
            TextBgStyle.TECHNICAL_STAMP,
            -> selectedColorArgb
        }

    fun textContainerColorArgb(
        bgStyle: TextBgStyle,
        selectedColorArgb: Int,
        isEditing: Boolean,
    ): Int =
        when (bgStyle) {
            TextBgStyle.TRANSLUCENT_PILL -> TRANSLUCENT_PILL_BG_ARGB
            TextBgStyle.SOLID_BANNER -> selectedColorArgb
            TextBgStyle.OUTLINE_SHADOW -> if (isEditing) OUTLINE_SHADOW_EDITING_BG_ARGB else Color.TRANSPARENT
            TextBgStyle.TECHNICAL_STAMP -> TECHNICAL_STAMP_BG_ARGB
        }

    fun solidBannerTextColorArgb(backgroundArgb: Int): Int {
        val darkContrast = contrastRatio(SOLID_BANNER_DARK_TEXT_ARGB, backgroundArgb)
        val lightContrast = contrastRatio(SOLID_BANNER_LIGHT_TEXT_ARGB, backgroundArgb)
        return if (darkContrast >= lightContrast) SOLID_BANNER_DARK_TEXT_ARGB else SOLID_BANNER_LIGHT_TEXT_ARGB
    }

    fun withAlpha(
        colorArgb: Int,
        alpha: Int,
    ): Int = (colorArgb and 0x00FFFFFF) or ((alpha and 0xFF) shl 24)

    fun relativeLuminance(colorArgb: Int): Double {
        val r = linearizeChannel((colorArgb shr 16) and 0xFF)
        val g = linearizeChannel((colorArgb shr 8) and 0xFF)
        val b = linearizeChannel(colorArgb and 0xFF)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    fun contrastRatio(
        foregroundArgb: Int,
        backgroundArgb: Int,
    ): Double {
        val l1 = relativeLuminance(foregroundArgb)
        val l2 = relativeLuminance(backgroundArgb)
        val lighter = maxOf(l1, l2)
        val darker = minOf(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun linearizeChannel(channelByte: Int): Double {
        val s = channelByte / 255.0
        return if (s <= 0.03928) {
            s / 12.92
        } else {
            ((s + 0.055) / 1.055).pow(2.4)
        }
    }
}
