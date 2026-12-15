package me.azraftaohid.snapnote.feature.settings

import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.SnapNoteSettings
import me.azraftaohid.snapnote.core.rendering.AnnotationRenderSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

class SettingsLivePreviewsTest {
    private val stripHeightDp = 68f

    @Test
    fun inkPen_previewsAtTrueScale() {
        assertEquals(1f, brushPreviewScale(BrushType.INK_PEN, stripHeightDp), 0.0001f)
    }

    @Test
    fun widestEffectiveStrokeOfEveryBrush_fitsInsideStrip() {
        BrushType.entries.forEach { brush ->
            val scale = brushPreviewScale(brush, stripHeightDp)
            assertTrue("$brush scale must be in (0, 1]", scale > 0f && scale <= 1f)
            val maxWidth = SnapNoteSettings.MAX_BRUSH_WIDTH_DP * scale
            val extent =
                when (brush) {
                    BrushType.INK_PEN -> maxWidth
                    BrushType.HIGHLIGHTER -> maxWidth * AnnotationRenderSpec.HIGHLIGHTER_WIDTH_MULTIPLIER
                    BrushType.NEON_GLOW -> maxWidth * AnnotationRenderSpec.NEON_GLOW_LAYERS.maxOf { it.widthMultiplier }
                    BrushType.ARROW_CALLOUT -> arrowStrokeInclusiveHeightDp(maxWidth)
                }
            assertTrue("$brush max extent $extent must fit the ${stripHeightDp}dp strip", extent < stripHeightDp)
        }
    }

    @Test
    fun arrowAtMaxBrushWidth_strokeInclusiveHeightFitsStrip() {
        val scale = brushPreviewScale(BrushType.ARROW_CALLOUT, stripHeightDp)
        val strokeDp = SnapNoteSettings.MAX_BRUSH_WIDTH_DP * scale
        val height = arrowStrokeInclusiveHeightDp(strokeDp)
        assertTrue("Arrow height $height dp at max width must be <= ${stripHeightDp}dp", height <= stripHeightDp)
        // Regression guard: ignoring the rounded wing tips (the old scale) overflowed the strip.
        val wingOnlyScale =
            stripHeightDp * 0.8f /
                (
                    SnapNoteSettings.MAX_BRUSH_WIDTH_DP * 2f *
                        sin(
                            Math.toRadians(AnnotationRenderSpec.ARROW_WING_ANGLE_DEGREES),
                        ).toFloat() *
                        AnnotationRenderSpec.ARROW_HEAD_LENGTH_MULTIPLIER
                )
        assertTrue(
            "Wing-only scale should have clipped",
            arrowStrokeInclusiveHeightDp(SnapNoteSettings.MAX_BRUSH_WIDTH_DP * wingOnlyScale) > stripHeightDp,
        )
    }

    /**
     * True drawn height of the horizontal preview arrow for a brush of [strokeDp]: the wing tips sit
     * `headLen·sin(wing)` above and below the shaft, and each round cap adds half the line width.
     */
    private fun arrowStrokeInclusiveHeightDp(strokeDp: Float): Float {
        val lineWidth = strokeDp * AnnotationRenderSpec.ARROW_WIDTH_MULTIPLIER
        val headLen = strokeDp * AnnotationRenderSpec.ARROW_HEAD_LENGTH_MULTIPLIER
        val wingRise = headLen * sin(Math.toRadians(AnnotationRenderSpec.ARROW_WING_ANGLE_DEGREES)).toFloat()
        return 2f * wingRise + lineWidth
    }

    @Test
    fun textPreviewScale_keepsMaxSizeWithinBanner() {
        assertEquals(30f, SnapNoteSettings.MAX_TEXT_SIZE_SP * TEXT_PREVIEW_SCALE, 0.0001f)
    }
}
