package me.azraftaohid.snapnote.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.media.ExifInterface
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.LruCache
import androidx.core.content.FileProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import me.azraftaohid.snapnote.R
import me.azraftaohid.snapnote.core.common.AppResult
import me.azraftaohid.snapnote.core.common.ApplicationScope
import me.azraftaohid.snapnote.core.common.IoDispatcher
import me.azraftaohid.snapnote.core.data.SettingsRepository
import me.azraftaohid.snapnote.core.data.SnapRepository
import me.azraftaohid.snapnote.core.model.AnnotationDoc
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.CameraAspectRatio
import me.azraftaohid.snapnote.core.model.NormalizedPoint
import me.azraftaohid.snapnote.core.model.PostCaptureBehavior
import me.azraftaohid.snapnote.core.model.SavedSnapItem
import me.azraftaohid.snapnote.core.model.SketchStroke
import me.azraftaohid.snapnote.core.model.Snap
import me.azraftaohid.snapnote.core.model.SnapNoteSettings
import me.azraftaohid.snapnote.core.model.TextBgStyle
import me.azraftaohid.snapnote.core.model.TextFontOption
import me.azraftaohid.snapnote.core.model.TextOverlayItem
import me.azraftaohid.snapnote.core.rendering.FontProvider
import me.azraftaohid.snapnote.core.storage.SnapFileStore
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Singleton
class SnapNoteRepository @Inject constructor(
    @param:ApplicationContext private val appContext: Context,
    private val settingsRepository: SettingsRepository,
    private val snapRepository: SnapRepository,
    private val snapFileStore: SnapFileStore,
    private val fontProvider: FontProvider,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    @param:ApplicationScope private val appScope: CoroutineScope,
) {

    // In-memory LRU cache for thumbnails (allocated ~16MB max)
    private val thumbnailCache = object : LruCache<String, Bitmap>(16 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return (value.allocationByteCount / 1024).coerceAtLeast(1)
        }
    }

    val settingsFlow: Flow<SnapNoteSettings> = settingsRepository.settings

    private val _savedSnaps = MutableStateFlow<List<SavedSnapItem>>(emptyList())
    val savedSnaps: StateFlow<List<SavedSnapItem>> = _savedSnaps.asStateFlow()

    private val _isSnapsLoaded = MutableStateFlow(false)
    val isSnapsLoaded: StateFlow<Boolean> = _isSnapsLoaded.asStateFlow()

    init {
        appScope.launch(ioDispatcher) {
            snapRepository.snaps.collect { snaps ->
                _savedSnaps.value = snaps.map { it.toSavedSnapItem() }
                _isSnapsLoaded.value = true
            }
        }
    }

    suspend fun updatePostCaptureBehavior(behavior: PostCaptureBehavior) {
        settingsRepository.updatePostCaptureBehavior(behavior)
    }

    suspend fun updateAutoShowKeyboard(enabled: Boolean) {
        settingsRepository.updateAutoShowKeyboard(enabled)
    }

    suspend fun updateDefaultTextBgStyle(style: TextBgStyle) {
        settingsRepository.updateDefaultTextBgStyle(style)
    }

    suspend fun updateDefaultTextFont(font: TextFontOption) {
        settingsRepository.updateDefaultTextFont(font)
    }

    suspend fun updateDefaultTextSize(sizeSp: Float) {
        settingsRepository.updateDefaultTextSize(sizeSp)
    }

    suspend fun updateDefaultTextColor(colorArgb: Int) {
        settingsRepository.updateDefaultTextColor(colorArgb)
    }

    suspend fun updateDefaultBrushType(type: BrushType) {
        settingsRepository.updateDefaultBrushType(type)
    }

    suspend fun updateDefaultBrushColor(colorArgb: Int) {
        settingsRepository.updateDefaultBrushColor(colorArgb)
    }

    suspend fun updateDefaultBrushWidth(widthDp: Float) {
        settingsRepository.updateDefaultBrushWidth(widthDp)
    }

    suspend fun updateCameraAspectRatio(ratio: CameraAspectRatio) {
        settingsRepository.updateCameraAspectRatio(ratio)
    }

    suspend fun updateAutoStampTimestamp(enabled: Boolean) {
        settingsRepository.updateAutoStampTimestamp(enabled)
    }

    suspend fun updateShowCompositionGrid(enabled: Boolean) {
        settingsRepository.updateShowCompositionGrid(enabled)
    }

    suspend fun updateHapticFeedback(enabled: Boolean) {
        settingsRepository.updateHapticFeedback(enabled)
    }

    suspend fun updateShowWorkflowHints(enabled: Boolean) {
        settingsRepository.updateShowWorkflowHints(enabled)
    }

    suspend fun resetSettingsToDefaults() {
        settingsRepository.resetToDefaults()
    }

    fun loadStudioSampleBitmap(): Bitmap {
        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeResource(
            appContext.resources,
            R.drawable.img_sample_capture_1794580775339,
            opts
        )
        if (decoded != null) {
            return decoded
        }
        val fallback = Bitmap.createBitmap(1080, 1440, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(fallback)
        canvas.drawColor(Color.parseColor("#1B202B"))
        return fallback
    }

    /**
     * Decodes a gallery image URI safely on Dispatchers.IO using two-pass inSampleSize bounds
     * and applies EXIF orientation rotation/flip matrices.
     */
    suspend fun decodeUriWithExifAndSampling(
        uri: Uri,
        maxDimension: Int = 2048
    ): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = appContext.contentResolver

            // Pass 1: Read image bounds only
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            val rawW = boundsOpts.outWidth
            val rawH = boundsOpts.outHeight
            if (rawW <= 0 || rawH <= 0) return@runCatching null

            var sampleSize = 1
            while ((rawW / sampleSize) > maxDimension || (rawH / sampleSize) > maxDimension) {
                sampleSize *= 2
            }

            // Pass 2: Decode with calculated inSampleSize
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@runCatching null

            // Pass 3: Read EXIF orientation and transform if needed
            val orientation = resolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL

            applyExifOrientation(decoded, orientation)
        }.getOrNull()
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.preScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.preScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return runCatching {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }.getOrDefault(bitmap)
    }

    /**
     * Synchronous cache lookup for frame-0 thumbnail display without placeholder flicker.
     */
    fun getCachedThumbnail(filePath: String): Bitmap? {
        if (filePath.isBlank()) return null
        return synchronized(thumbnailCache) {
            thumbnailCache.get(filePath)
        }
    }

    /**
     * Loads a downsampled thumbnail from the LruCache or decodes it on Dispatchers.IO.
     */
    suspend fun getThumbnailBitmap(
        filePath: String,
        maxDimension: Int = 256
    ): Bitmap? = withContext(Dispatchers.IO) {
        if (filePath.isBlank()) return@withContext null
        getCachedThumbnail(filePath)?.let { return@withContext it }
        val file = File(filePath)
        if (!file.exists()) return@withContext null

        runCatching {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(filePath, boundsOpts)
            var sampleSize = 1
            while ((boundsOpts.outWidth / sampleSize) > maxDimension ||
                (boundsOpts.outHeight / sampleSize) > maxDimension
            ) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize.coerceAtLeast(1)
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeFile(filePath, decodeOpts)?.also { bmp ->
                synchronized(thumbnailCache) {
                    thumbnailCache.put(filePath, bmp)
                }
            }
        }.getOrNull()
    }

    /**
     * Loads the clean unannotated base bitmap for non-destructive re-editing.
     */
    suspend fun loadBaseBitmapForSnap(item: SavedSnapItem): Bitmap? = withContext(ioDispatcher) {
        if (item.baseFilePath.isBlank() || !File(item.baseFilePath).exists()) {
            return@withContext null
        }
        runCatching {
            val opts = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeFile(item.baseFilePath, opts)
        }.getOrNull()
    }

    suspend fun renderAndSaveSnap(
        baseBitmap: Bitmap,
        strokes: List<SketchStroke>,
        textOverlays: List<TextOverlayItem>,
        stampTimestamp: Boolean,
        existingSnapId: String? = null
    ): SavedSnapItem = withContext(ioDispatcher) {
        val rendered = renderAnnotatedBitmap(
            baseBitmap = baseBitmap,
            strokes = strokes,
            textOverlays = textOverlays,
            stampTimestamp = stampTimestamp
        )

        val previousItem = existingSnapId?.let { id -> _savedSnaps.value.find { it.id == id } }
        val nonEmptyTexts = textOverlays.filter { it.text.isNotBlank() }
        val summary = when {
            nonEmptyTexts.isNotEmpty() -> nonEmptyTexts.joinToString(" • ") { it.text.trim() }
            strokes.isNotEmpty() -> "Freehand sketch (${strokes.size} stroke${if (strokes.size == 1) "" else "s"})"
            else -> "Captured frame"
        }

        val saveResult = snapRepository.saveSnap(
            snapId = existingSnapId,
            baseFileWriter = { out ->
                baseBitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
            },
            renderFileWriter = { out ->
                rendered.compress(Bitmap.CompressFormat.JPEG, 94, out)
            },
            width = rendered.width,
            height = rendered.height,
            caption = summary,
            annotations = AnnotationDoc(
                textOverlays = nonEmptyTexts,
                strokes = strokes
            )
        )
        val savedSnap = when (saveResult) {
            is AppResult.Success -> saveResult.value
            is AppResult.Error -> throw saveResult.cause
        }

        if (previousItem != null) {
            synchronized(thumbnailCache) {
                thumbnailCache.remove(previousItem.filePath)
            }
        }

        // Export a copy to MediaStore Pictures/SnapNote so it is accessible in device gallery
        runCatching {
            saveToMediaStore(rendered, savedSnap.renderFile)
        }

        val item = savedSnap.toSavedSnapItem()
        _savedSnaps.value = snapRepository.snaps.first().map { it.toSavedSnapItem() }
        _isSnapsLoaded.value = true
        item
    }

    fun deleteSavedSnap(snapId: String) {
        val target = _savedSnaps.value.find { it.id == snapId } ?: return
        _savedSnaps.value = _savedSnaps.value.filterNot { it.id == snapId }
        appScope.launch(ioDispatcher) {
            synchronized(thumbnailCache) {
                thumbnailCache.remove(target.filePath)
            }
            snapRepository.deleteSnapImmediately(snapId)
        }
    }

    suspend fun clearAllSavedSnaps() = withContext(ioDispatcher) {
        snapRepository.clearAllSnaps()
        _savedSnaps.value = emptyList()
        synchronized(thumbnailCache) {
            thumbnailCache.evictAll()
        }
        _isSnapsLoaded.value = true
    }

    private fun Snap.toSavedSnapItem(): SavedSnapItem =
        SavedSnapItem(
            id = id,
            filePath = snapFileStore.resolveSnapFile(renderFile).path,
            baseFilePath = snapFileStore.resolveSnapFile(baseFile).path,
            createdAtMillis = createdAtMillis,
            primaryCaption = caption,
            textLayerCount = annotations.textOverlays.size,
            strokeCount = annotations.strokes.size,
            width = width,
            height = height,
            textOverlays = annotations.textOverlays,
            strokes = annotations.strokes
        )

    fun createShareIntent(snapItem: SavedSnapItem): Intent? {
        val file = File(snapItem.filePath)
        if (!file.exists()) return null
        val uri = FileProvider.getUriForFile(
            appContext,
            "${appContext.packageName}.fileprovider",
            file
        )
        return Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, snapItem.primaryCaption)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun renderAnnotatedBitmap(
        baseBitmap: Bitmap,
        strokes: List<SketchStroke>,
        textOverlays: List<TextOverlayItem>,
        stampTimestamp: Boolean
    ): Bitmap {
        val width = baseBitmap.width.coerceAtLeast(1)
        val height = baseBitmap.height.coerceAtLeast(1)
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawBitmap(baseBitmap, 0f, 0f, null)

        val scaleFactor = min(width, height) / 390f

        // 1. Render Freehand Sketch Strokes
        for (stroke in strokes) {
            if (stroke.points.isEmpty()) continue
            val strokePx = (stroke.strokeWidthDp * scaleFactor).coerceAtLeast(2f)
            when (stroke.brushType) {
                BrushType.INK_PEN -> {
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = stroke.colorArgb
                        style = Paint.Style.STROKE
                        strokeWidth = strokePx
                        strokeCap = Paint.Cap.ROUND
                        strokeJoin = Paint.Join.ROUND
                    }
                    drawSmoothStrokePath(canvas, stroke.points, width, height, paint)
                }
                BrushType.HIGHLIGHTER -> {
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = (stroke.colorArgb and 0x00FFFFFF) or (0x78 shl 24)
                        style = Paint.Style.STROKE
                        strokeWidth = strokePx * 2.4f
                        strokeCap = Paint.Cap.SQUARE
                        strokeJoin = Paint.Join.BEVEL
                    }
                    drawSmoothStrokePath(canvas, stroke.points, width, height, paint)
                }
                BrushType.NEON_GLOW -> {
                    val outerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = (stroke.colorArgb and 0x00FFFFFF) or (0x88 shl 24)
                        style = Paint.Style.STROKE
                        strokeWidth = strokePx * 2.3f
                        strokeCap = Paint.Cap.ROUND
                        strokeJoin = Paint.Join.ROUND
                        maskFilter = BlurMaskFilter(strokePx * 1.4f, BlurMaskFilter.Blur.NORMAL)
                    }
                    val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.WHITE
                        style = Paint.Style.STROKE
                        strokeWidth = strokePx * 0.65f
                        strokeCap = Paint.Cap.ROUND
                        strokeJoin = Paint.Join.ROUND
                    }
                    drawSmoothStrokePath(canvas, stroke.points, width, height, outerPaint)
                    drawSmoothStrokePath(canvas, stroke.points, width, height, corePaint)
                }
                BrushType.ARROW_CALLOUT -> {
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = stroke.colorArgb
                        style = Paint.Style.STROKE
                        strokeWidth = strokePx * 1.2f
                        strokeCap = Paint.Cap.ROUND
                        strokeJoin = Paint.Join.ROUND
                    }
                    val first = stroke.points.first()
                    val last = stroke.points.last()
                    val startX = first.x * width
                    val startY = first.y * height
                    val endX = last.x * width
                    val endY = last.y * height
                    canvas.drawLine(startX, startY, endX, endY, paint)

                    val angle = atan2((endY - startY).toDouble(), (endX - startX).toDouble())
                    val headLen = strokePx * 4.5f
                    val wingAngle = Math.toRadians(28.0)
                    val x1 = endX - (headLen * cos(angle - wingAngle)).toFloat()
                    val y1 = endY - (headLen * sin(angle - wingAngle)).toFloat()
                    val x2 = endX - (headLen * cos(angle + wingAngle)).toFloat()
                    val y2 = endY - (headLen * sin(angle + wingAngle)).toFloat()
                    val headPath = Path().apply {
                        moveTo(endX, endY)
                        lineTo(x1, y1)
                        moveTo(endX, endY)
                        lineTo(x2, y2)
                    }
                    canvas.drawPath(headPath, paint)
                }
            }
        }

        // 2. Render Text Overlays
        for (item in textOverlays) {
            val cleanText = item.text.trim()
            if (cleanText.isEmpty()) continue

            val typeface = resolveAndroidTypeface(item.fontOption)
            val textSizePx = (item.fontSizeSp * scaleFactor).coerceAtLeast(12f)
            val maxTextBoxWidth = (width * 0.78f).toInt().coerceAtLeast(100)

            val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                this.typeface = typeface
                this.textSize = textSizePx
                this.isFakeBoldText = true
                this.color = when (item.bgStyle) {
                    TextBgStyle.SOLID_BANNER -> {
                        if (isColorLight(item.colorArgb)) Color.parseColor("#111318") else Color.WHITE
                    }
                    else -> item.colorArgb
                }
                if (item.bgStyle == TextBgStyle.OUTLINE_SHADOW) {
                    setShadowLayer(textSizePx * 0.25f, 2f * scaleFactor, 3f * scaleFactor, Color.argb(220, 0, 0, 0))
                }
            }

            val staticLayout = StaticLayout.Builder
                .obtain(cleanText, 0, cleanText.length, textPaint, maxTextBoxWidth)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setLineSpacing(0f, 1.05f)
                .setIncludePad(false)
                .build()

            var maxLineWidth = 0f
            for (line in 0 until staticLayout.lineCount) {
                maxLineWidth = max(maxLineWidth, staticLayout.getLineWidth(line))
            }
            val blockWidth = maxLineWidth.coerceAtLeast(textSizePx * 0.5f)
            val blockHeight = staticLayout.height.toFloat()

            val centerX = (item.normalizedX.coerceIn(0.02f, 0.98f)) * width
            val centerY = (item.normalizedY.coerceIn(0.02f, 0.98f)) * height

            val padH = 14f * scaleFactor
            val padV = 8f * scaleFactor
            val bgRect = RectF(
                centerX - blockWidth / 2f - padH,
                centerY - blockHeight / 2f - padV,
                centerX + blockWidth / 2f + padH,
                centerY + blockHeight / 2f + padV
            )

            when (item.bgStyle) {
                TextBgStyle.TRANSLUCENT_PILL -> {
                    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.argb(191, 14, 17, 24)
                        style = Paint.Style.FILL
                    }
                    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = (item.colorArgb and 0x00FFFFFF) or (0x8C shl 24)
                        style = Paint.Style.STROKE
                        strokeWidth = max(1.5f, scaleFactor * 1f)
                    }
                    val radius = 18f * scaleFactor
                    canvas.drawRoundRect(bgRect, radius, radius, bgPaint)
                    canvas.drawRoundRect(bgRect, radius, radius, borderPaint)
                }
                TextBgStyle.SOLID_BANNER -> {
                    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = item.colorArgb
                        style = Paint.Style.FILL
                    }
                    val radius = 12f * scaleFactor
                    canvas.drawRoundRect(bgRect, radius, radius, bgPaint)
                }
                TextBgStyle.TECHNICAL_STAMP -> {
                    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.argb(153, 10, 12, 18)
                        style = Paint.Style.FILL
                    }
                    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = item.colorArgb
                        style = Paint.Style.STROKE
                        strokeWidth = max(2f, scaleFactor * 2f)
                    }
                    val radius = 4f * scaleFactor
                    canvas.drawRoundRect(bgRect, radius, radius, bgPaint)
                    canvas.drawRoundRect(bgRect, radius, radius, borderPaint)
                }
                TextBgStyle.OUTLINE_SHADOW -> {
                    // Shadow is already applied on textPaint
                }
            }

            canvas.save()
            canvas.translate(centerX - staticLayout.width / 2f, centerY - blockHeight / 2f)
            staticLayout.draw(canvas)
            canvas.restore()
        }

        // 3. Optional Timestamp Footer Stamp
        if (stampTimestamp) {
            val stampFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
            val stampStr = stampFormat.format(Date())
            val stampTextSize = (11.5f * scaleFactor).coerceAtLeast(14f)
            val monoTypeface = resolveAndroidTypeface(TextFontOption.MONO_CODE)
            val stampPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = monoTypeface
                textSize = stampTextSize
                color = Color.parseColor("#FF9E44")
                textAlign = Paint.Align.CENTER
                setShadowLayer(4f, 0f, 2f, Color.BLACK)
            }
            val textBounds = android.graphics.Rect()
            stampPaint.getTextBounds(stampStr, 0, stampStr.length, textBounds)
            val textWidth = stampPaint.measureText(stampStr)
            val padH = 10f * scaleFactor
            val padV = 7f * scaleFactor
            val margin = 12f * scaleFactor
            val boxWidth = textWidth + padH * 2f
            val boxHeight = textBounds.height().toFloat().coerceAtLeast(stampTextSize) + padV * 2f
            val boxRight = width - margin
            val boxBottom = height - margin
            val boxRect = RectF(
                boxRight - boxWidth,
                boxBottom - boxHeight,
                boxRight,
                boxBottom
            )
            val stampBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(165, 12, 14, 20)
                style = Paint.Style.FILL
            }
            canvas.drawRoundRect(boxRect, 6f * scaleFactor, 6f * scaleFactor, stampBgPaint)
            canvas.drawText(
                stampStr,
                boxRect.centerX(),
                boxRect.centerY() - textBounds.exactCenterY(),
                stampPaint
            )
        }

        return output
    }

    private fun drawSmoothStrokePath(
        canvas: Canvas,
        points: List<NormalizedPoint>,
        width: Int,
        height: Int,
        paint: Paint
    ) {
        if (points.size == 1) {
            val pt = points.first()
            canvas.drawPoint(pt.x * width, pt.y * height, paint)
            return
        }
        val path = Path()
        val first = points.first()
        path.moveTo(first.x * width, first.y * height)
        for (i in 1 until points.size) {
            val prev = points[i - 1]
            val curr = points[i]
            val midX = ((prev.x + curr.x) / 2f) * width
            val midY = ((prev.y + curr.y) / 2f) * height
            path.quadTo(prev.x * width, prev.y * height, midX, midY)
        }
        val last = points.last()
        path.lineTo(last.x * width, last.y * height)
        canvas.drawPath(path, paint)
    }

    private fun resolveAndroidTypeface(option: TextFontOption): Typeface {
        return fontProvider.typeface(option)
    }

    private fun isColorLight(colorArgb: Int): Boolean {
        val r = Color.red(colorArgb)
        val g = Color.green(colorArgb)
        val b = Color.blue(colorArgb)
        val luminance = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
        return luminance > 0.62
    }

    private fun saveToMediaStore(bitmap: Bitmap, fileName: String) {
        val resolver = appContext.contentResolver
        val contentValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/SnapNote")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues) ?: return
        resolver.openOutputStream(uri)?.use { stream ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 94, stream)
        }
        contentValues.clear()
        contentValues.put(MediaStore.MediaColumns.IS_PENDING, 0)
        resolver.update(uri, contentValues, null, null)
    }
}
