package me.azraftaohid.snapnote.core.rendering

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.text.TextPaint
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.NormalizedPoint
import me.azraftaohid.snapnote.core.model.SketchStroke
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

internal class RenderScratch {
    val strokePaint: Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
        }
    val fillPaint: Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
    val borderPaint: Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
        }
    val textPaint: TextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG)
    val stampPaint: TextPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
        }
    val path: Path = Path()
    val textBounds: Rect = Rect()
    val rectF: RectF = RectF()
}

internal fun isArrowCalloutLongEnough(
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

internal fun drawSketchStroke(
    canvas: Canvas,
    scratch: RenderScratch,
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
                scratch = scratch,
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
                scratch = scratch,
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
                    scratch = scratch,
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
            if (!isArrowCalloutLongEnough(stroke.points, widthPx, heightPx)) return
            val first = stroke.points.first()
            val last = stroke.points.last()
            val startX = first.x * widthPx
            val startY = first.y * heightPx
            val endX = last.x * widthPx
            val endY = last.y * heightPx

            val paint =
                scratch.strokePaint.apply {
                    color = stroke.colorArgb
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
                scratch.path.apply {
                    rewind()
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
    scratch: RenderScratch,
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
            scratch.fillPaint.apply {
                color = colorArgb
            }
        if (cap == Paint.Cap.SQUARE) {
            canvas.drawRect(cx - half, cy - half, cx + half, cy + half, dotPaint)
        } else {
            canvas.drawCircle(cx, cy, half, dotPaint)
        }
        return
    }

    val path = scratch.path
    path.rewind()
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
        scratch.strokePaint.apply {
            color = colorArgb
            strokeWidth = strokeWidthPx
            strokeCap = cap
            strokeJoin = join
        }
    canvas.drawPath(path, strokePaint)
}
