package me.azraftaohid.snapnote.core.rendering

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import me.azraftaohid.snapnote.core.model.AnnotationDoc
import me.azraftaohid.snapnote.core.model.NormalizedPoint
import me.azraftaohid.snapnote.core.model.SketchStroke
import me.azraftaohid.snapnote.core.model.TextOverlayItem
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Single Android [Canvas] renderer used for both live Studio previews and exported JPEGs.
 */
@Singleton
class AnnotationRenderer
    @Inject
    constructor(
        private val fontProvider: FontProvider,
    ) {
        private val scratchThreadLocal: ThreadLocal<RenderScratch> =
            ThreadLocal.withInitial { RenderScratch() }

        private fun scratch(): RenderScratch = scratchThreadLocal.get() ?: RenderScratch()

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
            val scratch = scratch()

            for (stroke in doc.strokes) {
                drawSketchStroke(canvas, scratch, stroke, widthPx, heightPx, scaleFactor)
            }
            if (liveStroke != null) {
                drawSketchStroke(canvas, scratch, liveStroke, widthPx, heightPx, scaleFactor)
            }

            for (item in doc.textOverlays) {
                if (item.id in hiddenTextIds) continue
                val isDraggedOverTrash = item.id == draggingTextId && isDraggingOverTrash
                drawRenderedTextOverlay(
                    canvas = canvas,
                    scratch = scratch,
                    fontProvider = fontProvider,
                    item = item,
                    widthPx = widthPx,
                    heightPx = heightPx,
                    scaleFactor = scaleFactor,
                    scaleOverride = if (isDraggedOverTrash) AnnotationRenderSpec.DRAG_OVER_TRASH_SCALE else 1f,
                    alphaOverride = if (isDraggedOverTrash) AnnotationRenderSpec.DRAG_OVER_TRASH_ALPHA else 1f,
                )
            }

            if (!stamp.isNullOrBlank()) {
                drawRenderedTimestamp(
                    canvas = canvas,
                    scratch = scratch,
                    fontProvider = fontProvider,
                    stampText = stamp,
                    widthPx = widthPx,
                    heightPx = heightPx,
                    scaleFactor = scaleFactor,
                )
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
            return computeTextOverlayLayout(
                scratch = scratch(),
                fontProvider = fontProvider,
                item = item,
                widthPx = widthPx,
                heightPx = heightPx,
                scaleFactor = scaleFactor,
            )?.let { RectF(it.bgRect) }
        }

        fun isArrowLongEnough(
            points: List<NormalizedPoint>,
            widthPx: Float,
            heightPx: Float,
        ): Boolean = isArrowCalloutLongEnough(points, widthPx, heightPx)
    }
