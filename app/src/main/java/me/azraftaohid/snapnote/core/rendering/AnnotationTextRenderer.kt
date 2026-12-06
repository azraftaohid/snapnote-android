package me.azraftaohid.snapnote.core.rendering

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import android.text.Layout
import android.text.StaticLayout
import me.azraftaohid.snapnote.core.model.TextBgStyle
import me.azraftaohid.snapnote.core.model.TextFontOption
import me.azraftaohid.snapnote.core.model.TextOverlayItem
import kotlin.math.max
import kotlin.math.roundToInt

internal data class ComputedTextLayout(
    val staticLayout: StaticLayout,
    val centerX: Float,
    val centerY: Float,
    val blockHeight: Float,
    val bgRect: RectF,
)

internal fun drawRenderedTextOverlay(
    canvas: Canvas,
    scratch: RenderScratch,
    fontProvider: FontProvider,
    item: TextOverlayItem,
    widthPx: Float,
    heightPx: Float,
    scaleFactor: Float,
    scaleOverride: Float,
    alphaOverride: Float,
) {
    val layout = computeTextOverlayLayout(scratch, fontProvider, item, widthPx, heightPx, scaleFactor) ?: return

    val needsLayer = alphaOverride < 0.999f
    val saveCount =
        if (needsLayer) {
            canvas.saveLayerAlpha(null, (alphaOverride * 255f).roundToInt().coerceIn(0, 255))
        } else {
            canvas.save()
        }
    try {
        if (scaleOverride != 1f) {
            canvas.scale(scaleOverride, scaleOverride, layout.centerX, layout.centerY)
        }

        when (item.bgStyle) {
            TextBgStyle.TRANSLUCENT_PILL -> {
                val bgPaint =
                    scratch.fillPaint.apply {
                        color = AnnotationRenderSpec.TRANSLUCENT_PILL_BG_ARGB
                    }
                val borderPaint =
                    scratch.borderPaint.apply {
                        color =
                            AnnotationRenderSpec.withAlpha(
                                item.colorArgb,
                                AnnotationRenderSpec.TRANSLUCENT_PILL_BORDER_ALPHA,
                            )
                        strokeWidth = AnnotationRenderSpec.TRANSLUCENT_PILL_BORDER_WIDTH_DP * scaleFactor
                    }
                val radius = AnnotationRenderSpec.TRANSLUCENT_PILL_RADIUS_DP * scaleFactor
                canvas.drawRoundRect(layout.bgRect, radius, radius, bgPaint)
                canvas.drawRoundRect(layout.bgRect, radius, radius, borderPaint)
            }

            TextBgStyle.SOLID_BANNER -> {
                val bgPaint =
                    scratch.fillPaint.apply {
                        color = item.colorArgb
                    }
                val radius = AnnotationRenderSpec.SOLID_BANNER_RADIUS_DP * scaleFactor
                canvas.drawRoundRect(layout.bgRect, radius, radius, bgPaint)
            }

            TextBgStyle.TECHNICAL_STAMP -> {
                val bgPaint =
                    scratch.fillPaint.apply {
                        color = AnnotationRenderSpec.TECHNICAL_STAMP_BG_ARGB
                    }
                val borderPaint =
                    scratch.borderPaint.apply {
                        color = item.colorArgb
                        strokeWidth = AnnotationRenderSpec.TECHNICAL_STAMP_BORDER_WIDTH_DP * scaleFactor
                    }
                val radius = AnnotationRenderSpec.TECHNICAL_STAMP_RADIUS_DP * scaleFactor
                canvas.drawRoundRect(layout.bgRect, radius, radius, bgPaint)
                canvas.drawRoundRect(layout.bgRect, radius, radius, borderPaint)
            }

            TextBgStyle.OUTLINE_SHADOW -> Unit
        }

        canvas.save()
        canvas.translate(
            layout.centerX - layout.staticLayout.width / 2f,
            layout.centerY - layout.blockHeight / 2f,
        )
        layout.staticLayout.draw(canvas)
        canvas.restore()
    } finally {
        canvas.restoreToCount(saveCount)
    }
}

internal fun computeTextOverlayLayout(
    scratch: RenderScratch,
    fontProvider: FontProvider,
    item: TextOverlayItem,
    widthPx: Float,
    heightPx: Float,
    scaleFactor: Float,
): ComputedTextLayout? {
    val cleanText = item.text.trim()
    if (cleanText.isEmpty()) return null

    val typeface = fontProvider.typeface(item.fontOption)
    val textSizePx = (item.fontSizeSp * scaleFactor).coerceAtLeast(1f)
    val maxTextBoxWidth = (widthPx * AnnotationRenderSpec.MAX_TEXT_WIDTH_FRACTION).roundToInt().coerceAtLeast(1)

    val textPaint =
        scratch.textPaint.apply {
            this.typeface = typeface
            this.textSize = textSizePx
            this.color = AnnotationRenderSpec.textColorArgb(item.bgStyle, item.colorArgb)
            if (item.bgStyle == TextBgStyle.OUTLINE_SHADOW) {
                setShadowLayer(
                    textSizePx * AnnotationRenderSpec.OUTLINE_SHADOW_RADIUS_FACTOR,
                    AnnotationRenderSpec.OUTLINE_SHADOW_DX_DP * scaleFactor,
                    AnnotationRenderSpec.OUTLINE_SHADOW_DY_DP * scaleFactor,
                    AnnotationRenderSpec.OUTLINE_SHADOW_COLOR_ARGB,
                )
            } else {
                clearShadowLayer()
            }
        }

    val staticLayout =
        StaticLayout.Builder
            .obtain(cleanText, 0, cleanText.length, textPaint, maxTextBoxWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(0f, AnnotationRenderSpec.TEXT_LINE_SPACING_MULTIPLIER)
            .setIncludePad(false)
            .build()

    var maxLineWidth = 0f
    for (line in 0 until staticLayout.lineCount) {
        maxLineWidth = max(maxLineWidth, staticLayout.getLineWidth(line))
    }
    val blockWidth = maxLineWidth.coerceAtLeast(textSizePx * 0.5f)
    val blockHeight = staticLayout.height.toFloat()

    val centerX =
        item.normalizedX.coerceIn(
            AnnotationRenderSpec.MIN_NORMALIZED_COORD,
            AnnotationRenderSpec.MAX_NORMALIZED_COORD,
        ) * widthPx
    val centerY =
        item.normalizedY.coerceIn(
            AnnotationRenderSpec.MIN_NORMALIZED_COORD,
            AnnotationRenderSpec.MAX_NORMALIZED_COORD,
        ) * heightPx

    val padH = AnnotationRenderSpec.TEXT_PAD_H_DP * scaleFactor
    val padV = AnnotationRenderSpec.TEXT_PAD_V_DP * scaleFactor
    val bgRect =
        scratch.rectF.apply {
            set(
                centerX - blockWidth / 2f - padH,
                centerY - blockHeight / 2f - padV,
                centerX + blockWidth / 2f + padH,
                centerY + blockHeight / 2f + padV,
            )
        }

    return ComputedTextLayout(
        staticLayout = staticLayout,
        centerX = centerX,
        centerY = centerY,
        blockHeight = blockHeight,
        bgRect = bgRect,
    )
}

internal fun drawRenderedTimestamp(
    canvas: Canvas,
    scratch: RenderScratch,
    fontProvider: FontProvider,
    stampText: String,
    widthPx: Float,
    heightPx: Float,
    scaleFactor: Float,
) {
    val stampTextSize = (AnnotationRenderSpec.TIMESTAMP_TEXT_SIZE_SP * scaleFactor).coerceAtLeast(1f)
    val stampPaint =
        scratch.stampPaint.apply {
            typeface = fontProvider.typeface(TextFontOption.MONO_CODE)
            textSize = stampTextSize
            color = AnnotationRenderSpec.TIMESTAMP_TEXT_COLOR_ARGB
            setShadowLayer(
                AnnotationRenderSpec.TIMESTAMP_SHADOW_RADIUS_DP * scaleFactor,
                0f,
                AnnotationRenderSpec.TIMESTAMP_SHADOW_DY_DP * scaleFactor,
                Color.BLACK,
            )
        }

    val textBounds = scratch.textBounds
    stampPaint.getTextBounds(stampText, 0, stampText.length, textBounds)
    val textWidth = stampPaint.measureText(stampText)
    val padH = AnnotationRenderSpec.TIMESTAMP_PAD_H_DP * scaleFactor
    val padV = AnnotationRenderSpec.TIMESTAMP_PAD_V_DP * scaleFactor
    val margin = AnnotationRenderSpec.TIMESTAMP_MARGIN_DP * scaleFactor
    val boxWidth = textWidth + padH * 2f
    val boxHeight = textBounds.height().toFloat().coerceAtLeast(stampTextSize) + padV * 2f
    val boxRight = widthPx - margin
    val boxBottom = heightPx - margin
    val boxRect =
        scratch.rectF.apply {
            set(
                boxRight - boxWidth,
                boxBottom - boxHeight,
                boxRight,
                boxBottom,
            )
        }

    val stampBgPaint =
        scratch.fillPaint.apply {
            color = AnnotationRenderSpec.TIMESTAMP_BG_COLOR_ARGB
        }
    val radius = AnnotationRenderSpec.TIMESTAMP_CORNER_RADIUS_DP * scaleFactor
    canvas.drawRoundRect(boxRect, radius, radius, stampBgPaint)
    canvas.drawText(
        stampText,
        boxRect.centerX(),
        boxRect.centerY() - textBounds.exactCenterY(),
        stampPaint,
    )
}
