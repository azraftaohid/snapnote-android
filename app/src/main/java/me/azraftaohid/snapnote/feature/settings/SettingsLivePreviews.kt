package me.azraftaohid.snapnote.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import me.azraftaohid.snapnote.R
import me.azraftaohid.snapnote.core.designsystem.HairlineBorder
import me.azraftaohid.snapnote.core.designsystem.annotationColorNameRes
import me.azraftaohid.snapnote.core.designsystem.labelRes
import me.azraftaohid.snapnote.core.designsystem.toComposeFontFamily
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.SnapNoteSettings
import me.azraftaohid.snapnote.core.model.TextBgStyle
import me.azraftaohid.snapnote.core.model.TextFontOption
import me.azraftaohid.snapnote.core.rendering.AnnotationRenderSpec
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private val PreviewShape = RoundedCornerShape(14.dp)
private val TextPreviewHeight = 80.dp
private val SketchPreviewHeight = 68.dp

/** Dark "photo" backdrop so light and dark annotation colors both read clearly. */
private val PreviewBackdrop =
    Brush.linearGradient(
        colors = listOf(Color(0xFF2A2E36), Color(0xFF15171B), Color(0xFF1F2228)),
    )

/**
 * Settings text preview scale: 48sp (max) maps to 30dp so the badge never clips the 80.dp banner,
 * while every slider step still visibly changes the badge.
 */
internal const val TEXT_PREVIEW_SCALE: Float = 30f / SnapNoteSettings.MAX_TEXT_SIZE_SP

/**
 * Proportional width scale for the brush preview strip so the widest stroke of [brushType]
 * (incl. highlighter/glow multipliers and arrowheads) fits in [stripHeightDp]. Ink at <= 22dp
 * stays 1:1; wider effective brushes shrink uniformly so relative width changes remain visible.
 */
internal fun brushPreviewScale(
    brushType: BrushType,
    stripHeightDp: Float,
): Float {
    val (extentMultiplier, heightFraction) =
        when (brushType) {
            BrushType.INK_PEN -> 1f to 0.42f
            BrushType.HIGHLIGHTER -> AnnotationRenderSpec.HIGHLIGHTER_WIDTH_MULTIPLIER to 0.42f
            BrushType.NEON_GLOW -> AnnotationRenderSpec.NEON_GLOW_LAYERS.maxOf { it.widthMultiplier } to 0.42f
            BrushType.ARROW_CALLOUT -> arrowPreviewExtentMultiplier() to 0.8f
        }
    val maxExtent = SnapNoteSettings.MAX_BRUSH_WIDTH_DP * extentMultiplier
    return min(1f, stripHeightDp * heightFraction / maxExtent)
}

/**
 * Stroke-inclusive vertical extent of a horizontal arrow per unit of brush width: the wings span
 * `2·sin(wing)·headLength` between their tip centres, and each rounded tip adds half the arrow
 * line width ([AnnotationRenderSpec.ARROW_WIDTH_MULTIPLIER]) on either side.
 */
internal fun arrowPreviewExtentMultiplier(): Float =
    2f * sin(Math.toRadians(AnnotationRenderSpec.ARROW_WING_ANGLE_DEGREES)).toFloat() *
        AnnotationRenderSpec.ARROW_HEAD_LENGTH_MULTIPLIER + AnnotationRenderSpec.ARROW_WIDTH_MULTIPLIER

@Composable
internal fun TextLivePreviewBanner(
    bgStyle: TextBgStyle,
    font: TextFontOption,
    colorArgb: Int,
    textSizeSp: Float,
    modifier: Modifier = Modifier,
) {
    val sizeLabel = textSizeSp.roundToInt()
    val sample = stringResource(R.string.settings_text_preview_sample_format, sizeLabel)
    val previewDescription =
        stringResource(
            R.string.settings_text_preview_cd_format,
            stringResource(bgStyle.labelRes()),
            stringResource(font.labelRes()),
            stringResource(annotationColorNameRes(colorArgb)),
        )
    val fontFamily = font.toComposeFontFamily()
    val textColor = Color(AnnotationRenderSpec.textColorArgb(bgStyle, colorArgb))
    val containerColor = Color(AnnotationRenderSpec.textContainerColorArgb(bgStyle, colorArgb, isEditing = false))
    val badgeShape = RoundedCornerShape((AnnotationRenderSpec.textCornerRadiusDp(bgStyle) * TEXT_PREVIEW_SCALE).dp)
    val padH = (AnnotationRenderSpec.TEXT_PAD_H_DP * TEXT_PREVIEW_SCALE).dp
    val padV = (AnnotationRenderSpec.TEXT_PAD_V_DP * TEXT_PREVIEW_SCALE).dp
    val borderModifier =
        when (bgStyle) {
            TextBgStyle.TRANSLUCENT_PILL ->
                Modifier.border(
                    width = 1.dp,
                    color = Color(AnnotationRenderSpec.withAlpha(colorArgb, AnnotationRenderSpec.TRANSLUCENT_PILL_BORDER_ALPHA)),
                    shape = badgeShape,
                )
            TextBgStyle.TECHNICAL_STAMP -> Modifier.border(width = 1.5.dp, color = Color(colorArgb), shape = badgeShape)
            TextBgStyle.SOLID_BANNER, TextBgStyle.OUTLINE_SHADOW -> Modifier
        }

    BoxWithConstraints(
        modifier =
            modifier
                .fillMaxWidth()
                .height(TextPreviewHeight)
                .clip(PreviewShape)
                .background(PreviewBackdrop, PreviewShape)
                .border(1.dp, HairlineBorder, PreviewShape)
                .semantics(mergeDescendants = true) {
                    // Size is spoken once, via the sample text; the description omits it.
                    contentDescription = previewDescription
                    text = AnnotatedString(sample)
                }.testTag("settings_text_live_preview")
                .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        val density = LocalDensity.current
        val textMeasurer = rememberTextMeasurer()
        // Size in dp (not sp) so a large system font scale can't push the badge past the banner.
        val targetFontPx = with(density) { (textSizeSp * TEXT_PREVIEW_SCALE).dp.toPx() }
        val baseStyle =
            TextStyle(
                fontFamily = fontFamily,
                fontWeight = FontWeight.Normal,
                color = textColor,
                textAlign = TextAlign.Center,
                shadow =
                    if (bgStyle == TextBgStyle.OUTLINE_SHADOW) {
                        Shadow(
                            color = Color(AnnotationRenderSpec.OUTLINE_SHADOW_COLOR_ARGB),
                            offset =
                                Offset(
                                    AnnotationRenderSpec.OUTLINE_SHADOW_DX_DP * density.density * TEXT_PREVIEW_SCALE,
                                    AnnotationRenderSpec.OUTLINE_SHADOW_DY_DP * density.density * TEXT_PREVIEW_SCALE,
                                ),
                            blurRadius = targetFontPx * AnnotationRenderSpec.OUTLINE_SHADOW_RADIUS_FACTOR,
                        )
                    } else {
                        null
                    },
            )
        val availableTextPx = with(density) { (maxWidth - padH * 2).toPx() }.coerceAtLeast(1f)
        val fittedFontPx =
            remember(sample, fontFamily, targetFontPx, availableTextPx) {
                val measured =
                    textMeasurer.measure(
                        text = sample,
                        style = baseStyle.copy(fontSize = with(density) { targetFontPx.toSp() }),
                        maxLines = 1,
                        softWrap = false,
                    )
                val width = measured.size.width.toFloat()
                if (width > availableTextPx) targetFontPx * (availableTextPx / width) else targetFontPx
            }

        Box(
            modifier =
                Modifier
                    .clip(badgeShape)
                    .background(containerColor, badgeShape)
                    .then(borderModifier)
                    .testTag("settings_text_live_preview_badge")
                    .padding(horizontal = padH, vertical = padV),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = sample,
                // The banner already exposes the sample; avoid announcing it twice.
                modifier = Modifier.clearAndSetSemantics {},
                style = baseStyle.copy(fontSize = with(density) { fittedFontPx.toSp() }),
                // Font is already fitted to the width above; no ellipsis (which would force max width).
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
internal fun BrushLivePreviewBanner(
    brushType: BrushType,
    colorArgb: Int,
    widthDp: Float,
    modifier: Modifier = Modifier,
) {
    val previewDescription =
        stringResource(
            R.string.settings_sketch_preview_cd_format,
            stringResource(brushType.labelRes()),
            stringResource(annotationColorNameRes(colorArgb)),
            stringResource(R.string.settings_stroke_width_value_format, widthDp.roundToInt()),
        )
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(SketchPreviewHeight)
                .clip(PreviewShape)
                .background(PreviewBackdrop, PreviewShape)
                .border(1.dp, HairlineBorder, PreviewShape)
                .testTag("settings_sketch_live_preview")
                .clearAndSetSemantics { contentDescription = previewDescription },
    ) {
        Spacer(
            modifier =
                Modifier.fillMaxSize().drawWithCache {
                    // Rebuilt only when size or the read state (type/width) changes, not on every draw.
                    val scale = brushPreviewScale(brushType, SketchPreviewHeight.value)
                    val strokePx = (widthDp * scale).dp.toPx().coerceAtLeast(1f)
                    val sample = brushSample(brushType, strokePx)
                    val color = Color(colorArgb)
                    onDrawBehind { drawBrushSample(sample, color) }
                },
        )
    }
}

/** Precomputed geometry for one brush preview: a single [path] stroked once per [strokes] entry. */
private class BrushSample(
    val path: Path,
    val strokes: List<BrushSampleStroke>,
)

private class BrushSampleStroke(
    val stroke: Stroke,
    val alpha: Float = 1f,
    val useWhite: Boolean = false,
)

private fun CacheDrawScope.brushSample(
    brushType: BrushType,
    strokePx: Float,
): BrushSample =
    when (brushType) {
        BrushType.ARROW_CALLOUT -> {
            val midY = size.height / 2f
            val lineWidth = strokePx * AnnotationRenderSpec.ARROW_WIDTH_MULTIPLIER
            val headLen = strokePx * AnnotationRenderSpec.ARROW_HEAD_LENGTH_MULTIPLIER
            val start = Offset(24.dp.toPx(), midY)
            val end = Offset(size.width - 24.dp.toPx() - lineWidth / 2f, midY)
            val wing = Math.toRadians(AnnotationRenderSpec.ARROW_WING_ANGLE_DEGREES)
            val arrow =
                Path().apply {
                    moveTo(start.x, start.y)
                    lineTo(end.x, end.y)
                    moveTo(end.x - (headLen * cos(wing)).toFloat(), end.y - (headLen * sin(wing)).toFloat())
                    lineTo(end.x, end.y)
                    lineTo(end.x - (headLen * cos(wing)).toFloat(), end.y + (headLen * sin(wing)).toFloat())
                }
            BrushSample(arrow, listOf(BrushSampleStroke(Stroke(lineWidth, cap = StrokeCap.Round, join = StrokeJoin.Round))))
        }

        BrushType.INK_PEN ->
            BrushSample(
                samplePath(strokePx),
                listOf(BrushSampleStroke(Stroke(strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round))),
            )

        BrushType.HIGHLIGHTER -> {
            val width = strokePx * AnnotationRenderSpec.HIGHLIGHTER_WIDTH_MULTIPLIER
            BrushSample(
                samplePath(width),
                listOf(
                    BrushSampleStroke(
                        Stroke(width, cap = StrokeCap.Square, join = StrokeJoin.Bevel),
                        alpha = AnnotationRenderSpec.HIGHLIGHTER_ALPHA / 255f,
                    ),
                ),
            )
        }

        BrushType.NEON_GLOW ->
            BrushSample(
                samplePath(strokePx * AnnotationRenderSpec.NEON_GLOW_LAYERS.maxOf { it.widthMultiplier }),
                AnnotationRenderSpec.NEON_GLOW_LAYERS.map { layer ->
                    BrushSampleStroke(
                        Stroke(strokePx * layer.widthMultiplier, cap = StrokeCap.Round, join = StrokeJoin.Round),
                        alpha = layer.alpha / 255f,
                        useWhite = layer.useWhiteCore,
                    )
                },
            )
    }

private fun DrawScope.drawBrushSample(
    sample: BrushSample,
    color: Color,
) {
    sample.strokes.forEach { s ->
        val strokeColor = if (s.useWhite) Color.White else color.copy(alpha = s.alpha)
        drawPath(sample.path, strokeColor, style = s.stroke)
    }
}

/** One smooth sine period across the strip, inset so a stroke of [thicknessPx] never clips. */
private fun CacheDrawScope.samplePath(thicknessPx: Float): Path {
    val insetX = 20.dp.toPx() + thicknessPx / 2f
    val amplitude = ((size.height - thicknessPx) / 2f - 6.dp.toPx()).coerceIn(0f, size.height * 0.24f)
    val left = insetX
    val right = (size.width - insetX).coerceAtLeast(left + 1f)
    val midY = size.height / 2f
    val steps = 48
    return Path().apply {
        for (i in 0..steps) {
            val t = i / steps.toFloat()
            val x = left + (right - left) * t
            val y = midY - amplitude * sin(2f * PI.toFloat() * t)
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
    }
}
