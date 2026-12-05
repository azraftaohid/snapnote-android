package me.azraftaohid.snapnote.core.rendering

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import me.azraftaohid.snapnote.core.model.AnnotationDoc
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.NormalizedPoint
import me.azraftaohid.snapnote.core.model.SketchStroke
import me.azraftaohid.snapnote.core.model.TextBgStyle
import me.azraftaohid.snapnote.core.model.TextFontOption
import me.azraftaohid.snapnote.core.model.TextOverlayItem
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Single Android [Canvas] renderer used for both live Studio previews and exported JPEGs.
 */
@Singleton
class AnnotationRenderer
    @Inject
    constructor(
        private val fontProvider: FontProvider,
    ) {
        fun draw(
            canvas: Canvas,
            doc: AnnotationDoc,
            widthPx: Float,
            heightPx: Float,
            stamp: String? = null,
        ) {
            drawPreview(
                canvas = canvas,
                doc = doc,
                widthPx = widthPx,
                heightPx = heightPx,
                stamp = stamp,
            )
        }

        fun drawPreview(
            canvas: Canvas,
            doc: AnnotationDoc,
            widthPx: Float,
            heightPx: Float,
            stamp: String? = null,
            liveStroke: SketchStroke? = null,
            hiddenTextIds: Set<String> = emptySet(),
            draggingTextId: String? = null,
            isDraggingOverTrash: Boolean = false,
        ) {
            if (widthPx <= 0f || heightPx <= 0f) return
            val scaleFactor = AnnotationRenderSpec.scaleFactor(widthPx, heightPx)

            for (stroke in doc.strokes) {
                drawStroke(canvas, stroke, widthPx, heightPx, scaleFactor)
            }
            if (liveStroke != null) {
                drawStroke(canvas, liveStroke, widthPx, heightPx, scaleFactor)
            }

            for (item in doc.textOverlays) {
                if (item.id in hiddenTextIds) continue
                val isDraggedOverTrash = item.id == draggingTextId && isDraggingOverTrash
                drawTextOverlay(
                    canvas = canvas,
                    item = item,
                    widthPx = widthPx,
                    heightPx = heightPx,
                    scaleFactor = scaleFactor,
                    scaleOverride = if (isDraggedOverTrash) AnnotationRenderSpec.DRAG_OVER_TRASH_SCALE else 1f,
                    alphaOverride = if (isDraggedOverTrash) AnnotationRenderSpec.DRAG_OVER_TRASH_ALPHA else 1f,
                )
            }

            if (!stamp.isNullOrBlank()) {
                drawTimestamp(canvas, stamp, widthPx, heightPx, scaleFactor)
            }
        }

        fun renderToBitmap(
            baseBitmap: Bitmap,
            doc: AnnotationDoc,
            stamp: String? = null,
        ): Bitmap {
            val width = baseBitmap.width.coerceAtLeast(1)
            val height = baseBitmap.height.coerceAtLeast(1)
            val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(output)
            canvas.drawBitmap(baseBitmap, 0f, 0f, null)
            draw(
                canvas = canvas,
                doc = doc,
                widthPx = width.toFloat(),
                heightPx = height.toFloat(),
                stamp = stamp,
            )
            return output
        }

        fun measureTextOverlayBounds(
            item: TextOverlayItem,
            widthPx: Float,
            heightPx: Float,
        ): RectF? {
            if (widthPx <= 0f || heightPx <= 0f) return null
            val scaleFactor = AnnotationRenderSpec.scaleFactor(widthPx, heightPx)
            return computeTextLayout(item, widthPx, heightPx, scaleFactor)?.bgRect
        }

        fun isArrowLongEnough(
            points: List<NormalizedPoint>,
            widthPx: Float,
            heightPx: Float,
        ): Boolean {
            if (points.size < 2 || widthPx <= 0f || heightPx <= 0f) return false
            val first = points.first()
            val last = points.last()
            val distancePx = hypot((last.x - first.x) * widthPx, (last.y - first.y) * heightPx)
            val scaleFactor = AnnotationRenderSpec.scaleFactor(widthPx, heightPx)
            return distancePx >= AnnotationRenderSpec.minArrowLengthPx(scaleFactor)
        }

        private fun drawStroke(
            canvas: Canvas,
            stroke: SketchStroke,
            widthPx: Float,
            heightPx: Float,
            scaleFactor: Float,
        ) {
            if (stroke.points.isEmpty()) return
            val strokePx = (stroke.strokeWidthDp * scaleFactor).coerceAtLeast(1f)

            when (stroke.brushType) {
                BrushType.INK_PEN -> {
                    drawFreehandStroke(
                        canvas = canvas,
                        points = stroke.points,
                        widthPx = widthPx,
                        heightPx = heightPx,
                        colorArgb = stroke.colorArgb,
                        strokeWidthPx = strokePx,
                        cap = Paint.Cap.ROUND,
                        join = Paint.Join.ROUND,
                    )
                }

                BrushType.HIGHLIGHTER -> {
                    drawFreehandStroke(
                        canvas = canvas,
                        points = stroke.points,
                        widthPx = widthPx,
                        heightPx = heightPx,
                        colorArgb =
                            AnnotationRenderSpec.withAlpha(
                                stroke.colorArgb,
                                AnnotationRenderSpec.HIGHLIGHTER_ALPHA,
                            ),
                        strokeWidthPx = strokePx * AnnotationRenderSpec.HIGHLIGHTER_WIDTH_MULTIPLIER,
                        cap = Paint.Cap.SQUARE,
                        join = Paint.Join.BEVEL,
                    )
                }

                BrushType.NEON_GLOW -> {
                    for (layer in AnnotationRenderSpec.NEON_GLOW_LAYERS) {
                        val layerColor =
                            if (layer.useWhiteCore) {
                                Color.WHITE
                            } else {
                                AnnotationRenderSpec.withAlpha(stroke.colorArgb, layer.alpha)
                            }
                        drawFreehandStroke(
                            canvas = canvas,
                            points = stroke.points,
                            widthPx = widthPx,
                            heightPx = heightPx,
                            colorArgb = layerColor,
                            strokeWidthPx = strokePx * layer.widthMultiplier,
                            cap = Paint.Cap.ROUND,
                            join = Paint.Join.ROUND,
                        )
                    }
                }

                BrushType.ARROW_CALLOUT -> {
                    if (!isArrowLongEnough(stroke.points, widthPx, heightPx)) return
                    val first = stroke.points.first()
                    val last = stroke.points.last()
                    val startX = first.x * widthPx
                    val startY = first.y * heightPx
                    val endX = last.x * widthPx
                    val endY = last.y * heightPx

                    val paint =
                        Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = stroke.colorArgb
                            style = Paint.Style.STROKE
                            strokeWidth = strokePx * AnnotationRenderSpec.ARROW_WIDTH_MULTIPLIER
                            strokeCap = Paint.Cap.ROUND
                            strokeJoin = Paint.Join.ROUND
                        }
                    canvas.drawLine(startX, startY, endX, endY, paint)

                    val angle = atan2((endY - startY).toDouble(), (endX - startX).toDouble())
                    val headLen = strokePx * AnnotationRenderSpec.ARROW_HEAD_LENGTH_MULTIPLIER
                    val wingAngle = Math.toRadians(AnnotationRenderSpec.ARROW_WING_ANGLE_DEGREES)
                    val x1 = endX - (headLen * cos(angle - wingAngle)).toFloat()
                    val y1 = endY - (headLen * sin(angle - wingAngle)).toFloat()
                    val x2 = endX - (headLen * cos(angle + wingAngle)).toFloat()
                    val y2 = endY - (headLen * sin(angle + wingAngle)).toFloat()

                    val headPath =
                        Path().apply {
                            moveTo(endX, endY)
                            lineTo(x1, y1)
                            moveTo(endX, endY)
                            lineTo(x2, y2)
                        }
                    canvas.drawPath(headPath, paint)
                }
            }
        }

        private fun drawFreehandStroke(
            canvas: Canvas,
            points: List<NormalizedPoint>,
            widthPx: Float,
            heightPx: Float,
            colorArgb: Int,
            strokeWidthPx: Float,
            cap: Paint.Cap,
            join: Paint.Join,
        ) {
            val isZeroLengthDot =
                points.size == 1 ||
                    points.all { it.x == points.first().x && it.y == points.first().y }

            if (isZeroLengthDot) {
                val pt = points.first()
                val cx = pt.x * widthPx
                val cy = pt.y * heightPx
                val half = strokeWidthPx / 2f
                val dotPaint =
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = colorArgb
                        style = Paint.Style.FILL
                    }
                if (cap == Paint.Cap.SQUARE) {
                    canvas.drawRect(cx - half, cy - half, cx + half, cy + half, dotPaint)
                } else {
                    canvas.drawCircle(cx, cy, half, dotPaint)
                }
                return
            }

            val path = Path()
            val first = points.first()
            path.moveTo(first.x * widthPx, first.y * heightPx)
            for (i in 1 until points.size) {
                val prev = points[i - 1]
                val curr = points[i]
                val midX = ((prev.x + curr.x) / 2f) * widthPx
                val midY = ((prev.y + curr.y) / 2f) * heightPx
                path.quadTo(prev.x * widthPx, prev.y * heightPx, midX, midY)
            }
            val last = points.last()
            path.lineTo(last.x * widthPx, last.y * heightPx)

            val strokePaint =
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = colorArgb
                    style = Paint.Style.STROKE
                    strokeWidth = strokeWidthPx
                    strokeCap = cap
                    strokeJoin = join
                }
            canvas.drawPath(path, strokePaint)
        }

        private fun drawTextOverlay(
            canvas: Canvas,
            item: TextOverlayItem,
            widthPx: Float,
            heightPx: Float,
            scaleFactor: Float,
            scaleOverride: Float,
            alphaOverride: Float,
        ) {
            val layout = computeTextLayout(item, widthPx, heightPx, scaleFactor) ?: return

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
                            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                color = AnnotationRenderSpec.TRANSLUCENT_PILL_BG_ARGB
                                style = Paint.Style.FILL
                            }
                        val borderPaint =
                            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                color =
                                    AnnotationRenderSpec.withAlpha(
                                        item.colorArgb,
                                        AnnotationRenderSpec.TRANSLUCENT_PILL_BORDER_ALPHA,
                                    )
                                style = Paint.Style.STROKE
                                strokeWidth = AnnotationRenderSpec.TRANSLUCENT_PILL_BORDER_WIDTH_DP * scaleFactor
                            }
                        val radius = AnnotationRenderSpec.TRANSLUCENT_PILL_RADIUS_DP * scaleFactor
                        canvas.drawRoundRect(layout.bgRect, radius, radius, bgPaint)
                        canvas.drawRoundRect(layout.bgRect, radius, radius, borderPaint)
                    }

                    TextBgStyle.SOLID_BANNER -> {
                        val bgPaint =
                            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                color = item.colorArgb
                                style = Paint.Style.FILL
                            }
                        val radius = AnnotationRenderSpec.SOLID_BANNER_RADIUS_DP * scaleFactor
                        canvas.drawRoundRect(layout.bgRect, radius, radius, bgPaint)
                    }

                    TextBgStyle.TECHNICAL_STAMP -> {
                        val bgPaint =
                            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                color = AnnotationRenderSpec.TECHNICAL_STAMP_BG_ARGB
                                style = Paint.Style.FILL
                            }
                        val borderPaint =
                            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                color = item.colorArgb
                                style = Paint.Style.STROKE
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

        private fun computeTextLayout(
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
                TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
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
                RectF(
                    centerX - blockWidth / 2f - padH,
                    centerY - blockHeight / 2f - padV,
                    centerX + blockWidth / 2f + padH,
                    centerY + blockHeight / 2f + padV,
                )

            return ComputedTextLayout(
                staticLayout = staticLayout,
                centerX = centerX,
                centerY = centerY,
                blockHeight = blockHeight,
                bgRect = bgRect,
            )
        }

        private fun drawTimestamp(
            canvas: Canvas,
            stampText: String,
            widthPx: Float,
            heightPx: Float,
            scaleFactor: Float,
        ) {
            val stampTextSize = (AnnotationRenderSpec.TIMESTAMP_TEXT_SIZE_SP * scaleFactor).coerceAtLeast(1f)
            val stampPaint =
                TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = fontProvider.typeface(TextFontOption.MONO_CODE)
                    textSize = stampTextSize
                    color = AnnotationRenderSpec.TIMESTAMP_TEXT_COLOR_ARGB
                    textAlign = Paint.Align.CENTER
                    setShadowLayer(
                        AnnotationRenderSpec.TIMESTAMP_SHADOW_RADIUS_DP * scaleFactor,
                        0f,
                        AnnotationRenderSpec.TIMESTAMP_SHADOW_DY_DP * scaleFactor,
                        Color.BLACK,
                    )
                }

            val textBounds = Rect()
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
                RectF(
                    boxRight - boxWidth,
                    boxBottom - boxHeight,
                    boxRight,
                    boxBottom,
                )

            val stampBgPaint =
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = AnnotationRenderSpec.TIMESTAMP_BG_COLOR_ARGB
                    style = Paint.Style.FILL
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

        private data class ComputedTextLayout(
            val staticLayout: StaticLayout,
            val centerX: Float,
            val centerY: Float,
            val blockHeight: Float,
            val bgRect: RectF,
        )
    }
