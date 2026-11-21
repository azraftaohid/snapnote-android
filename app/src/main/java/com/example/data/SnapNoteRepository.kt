package com.example.data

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
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.LruCache
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.R
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private val Context.snapNoteDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "snapnote_settings"
)

class SnapNoteRepository private constructor(private val appContext: Context) {

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val indexMutex = Mutex()

    // In-memory LRU cache for thumbnails (allocated ~16MB max)
    private val thumbnailCache = object : LruCache<String, Bitmap>(16 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return (value.allocationByteCount / 1024).coerceAtLeast(1)
        }
    }

    private object Keys {
        val POST_CAPTURE_BEHAVIOR = stringPreferencesKey("post_capture_behavior")
        val AUTO_SHOW_KEYBOARD = booleanPreferencesKey("auto_show_keyboard")
        val DEFAULT_TEXT_BG = stringPreferencesKey("default_text_bg")
        val DEFAULT_TEXT_FONT = stringPreferencesKey("default_text_font")
        val DEFAULT_TEXT_SIZE = floatPreferencesKey("default_text_size")
        val DEFAULT_TEXT_COLOR = intPreferencesKey("default_text_color")
        val DEFAULT_BRUSH_TYPE = stringPreferencesKey("default_brush_type")
        val DEFAULT_BRUSH_COLOR = intPreferencesKey("default_brush_color")
        val DEFAULT_BRUSH_WIDTH = floatPreferencesKey("default_brush_width")
        val CAMERA_ASPECT_RATIO = stringPreferencesKey("camera_aspect_ratio")
        val AUTO_STAMP_TIMESTAMP = booleanPreferencesKey("auto_stamp_timestamp")
        val SHOW_COMPOSITION_GRID = booleanPreferencesKey("show_composition_grid")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
        val SHOW_WORKFLOW_HINTS = booleanPreferencesKey("show_workflow_hints")
    }

    val settingsFlow: Flow<SnapNoteSettings> = appContext.snapNoteDataStore.data.map { prefs ->
        SnapNoteSettings(
            postCaptureBehavior = prefs[Keys.POST_CAPTURE_BEHAVIOR]?.let {
                runCatching { PostCaptureBehavior.valueOf(it) }.getOrNull()
            } ?: PostCaptureBehavior.INSTANT_TEXT,
            autoShowKeyboardInTextMode = prefs[Keys.AUTO_SHOW_KEYBOARD] ?: true,
            defaultTextBgStyle = prefs[Keys.DEFAULT_TEXT_BG]?.let {
                runCatching { TextBgStyle.valueOf(it) }.getOrNull()
            } ?: TextBgStyle.TRANSLUCENT_PILL,
            defaultTextFont = prefs[Keys.DEFAULT_TEXT_FONT]?.let {
                runCatching { TextFontOption.valueOf(it) }.getOrNull()
            } ?: TextFontOption.DISPLAY_GROTESK,
            defaultTextSizeSp = prefs[Keys.DEFAULT_TEXT_SIZE] ?: 24f,
            defaultTextColorArgb = prefs[Keys.DEFAULT_TEXT_COLOR] ?: 0xFFFFFFFF.toInt(),
            defaultBrushType = prefs[Keys.DEFAULT_BRUSH_TYPE]?.let {
                runCatching { BrushType.valueOf(it) }.getOrNull()
            } ?: BrushType.INK_PEN,
            defaultBrushColorArgb = prefs[Keys.DEFAULT_BRUSH_COLOR] ?: 0xFFFF8A2B.toInt(),
            defaultBrushWidthDp = prefs[Keys.DEFAULT_BRUSH_WIDTH] ?: 6f,
            cameraAspectRatio = prefs[Keys.CAMERA_ASPECT_RATIO]?.let {
                runCatching { CameraAspectRatio.valueOf(it) }.getOrNull()
            } ?: CameraAspectRatio.RATIO_4_3,
            autoStampTimestamp = prefs[Keys.AUTO_STAMP_TIMESTAMP] ?: true,
            showCompositionGrid = prefs[Keys.SHOW_COMPOSITION_GRID] ?: true,
            hapticFeedback = prefs[Keys.HAPTIC_FEEDBACK] ?: true,
            showWorkflowHints = prefs[Keys.SHOW_WORKFLOW_HINTS] ?: false
        )
    }

    private val _savedSnaps = MutableStateFlow<List<SavedSnapItem>>(emptyList())
    val savedSnaps: StateFlow<List<SavedSnapItem>> = _savedSnaps.asStateFlow()

    private val _isSnapsLoaded = MutableStateFlow(false)
    val isSnapsLoaded: StateFlow<Boolean> = _isSnapsLoaded.asStateFlow()

    private val snapsDir: File
        get() = File(appContext.filesDir, "snaps").apply { if (!exists()) mkdirs() }

    private val indexFile: File
        get() = File(appContext.filesDir, "snaps_index.json")

    init {
        ioScope.launch {
            loadSavedSnapsFromDisk()
        }
    }

    suspend fun updatePostCaptureBehavior(behavior: PostCaptureBehavior) {
        appContext.snapNoteDataStore.edit { it[Keys.POST_CAPTURE_BEHAVIOR] = behavior.name }
    }

    suspend fun updateAutoShowKeyboard(enabled: Boolean) {
        appContext.snapNoteDataStore.edit { it[Keys.AUTO_SHOW_KEYBOARD] = enabled }
    }

    suspend fun updateDefaultTextBgStyle(style: TextBgStyle) {
        appContext.snapNoteDataStore.edit { it[Keys.DEFAULT_TEXT_BG] = style.name }
    }

    suspend fun updateDefaultTextFont(font: TextFontOption) {
        appContext.snapNoteDataStore.edit { it[Keys.DEFAULT_TEXT_FONT] = font.name }
    }

    suspend fun updateDefaultTextSize(sizeSp: Float) {
        appContext.snapNoteDataStore.edit { it[Keys.DEFAULT_TEXT_SIZE] = sizeSp.coerceIn(14f, 48f) }
    }

    suspend fun updateDefaultTextColor(colorArgb: Int) {
        appContext.snapNoteDataStore.edit { it[Keys.DEFAULT_TEXT_COLOR] = colorArgb }
    }

    suspend fun updateDefaultBrushType(type: BrushType) {
        appContext.snapNoteDataStore.edit { it[Keys.DEFAULT_BRUSH_TYPE] = type.name }
    }

    suspend fun updateDefaultBrushColor(colorArgb: Int) {
        appContext.snapNoteDataStore.edit { it[Keys.DEFAULT_BRUSH_COLOR] = colorArgb }
    }

    suspend fun updateDefaultBrushWidth(widthDp: Float) {
        appContext.snapNoteDataStore.edit { it[Keys.DEFAULT_BRUSH_WIDTH] = widthDp.coerceIn(2f, 24f) }
    }

    suspend fun updateCameraAspectRatio(ratio: CameraAspectRatio) {
        appContext.snapNoteDataStore.edit { it[Keys.CAMERA_ASPECT_RATIO] = ratio.name }
    }

    suspend fun updateAutoStampTimestamp(enabled: Boolean) {
        appContext.snapNoteDataStore.edit { it[Keys.AUTO_STAMP_TIMESTAMP] = enabled }
    }

    suspend fun updateShowCompositionGrid(enabled: Boolean) {
        appContext.snapNoteDataStore.edit { it[Keys.SHOW_COMPOSITION_GRID] = enabled }
    }

    suspend fun updateHapticFeedback(enabled: Boolean) {
        appContext.snapNoteDataStore.edit { it[Keys.HAPTIC_FEEDBACK] = enabled }
    }

    suspend fun updateShowWorkflowHints(enabled: Boolean) {
        appContext.snapNoteDataStore.edit { it[Keys.SHOW_WORKFLOW_HINTS] = enabled }
    }

    suspend fun resetSettingsToDefaults() {
        appContext.snapNoteDataStore.edit { it.clear() }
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
     * Loads the clean unannotated base bitmap for non-destructive re-editing, falling back
     * to the rendered file path if a legacy snap has no separate base file.
     */
    suspend fun loadBaseBitmapForSnap(item: SavedSnapItem): Bitmap? = withContext(Dispatchers.IO) {
        val candidatePath = if (item.baseFilePath.isNotBlank() && File(item.baseFilePath).exists()) {
            item.baseFilePath
        } else {
            item.filePath
        }
        runCatching {
            val opts = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeFile(candidatePath, opts)
        }.getOrNull()
    }

    suspend fun renderAndSaveSnap(
        baseBitmap: Bitmap,
        strokes: List<SketchStroke>,
        textOverlays: List<TextOverlayItem>,
        stampTimestamp: Boolean,
        existingSnapId: String? = null
    ): SavedSnapItem = withContext(Dispatchers.IO) {
        val rendered = renderAnnotatedBitmap(
            baseBitmap = baseBitmap,
            strokes = strokes,
            textOverlays = textOverlays,
            stampTimestamp = stampTimestamp
        )

        val now = System.currentTimeMillis()
        val snapId = existingSnapId ?: UUID.randomUUID().toString()

        // 1. Save rendered composite JPEG
        val renderedFileName = "snapnote_${now}.jpg"
        val destFile = File(snapsDir, renderedFileName)
        FileOutputStream(destFile).use { out ->
            rendered.compress(Bitmap.CompressFormat.JPEG, 94, out)
        }

        // 2. Save clean unannotated base frame for non-destructive re-editing
        val existingItem = existingSnapId?.let { id -> _savedSnaps.value.find { it.id == id } }
        val baseDestFile = if (existingItem != null &&
            existingItem.baseFilePath.isNotBlank() &&
            File(existingItem.baseFilePath).exists()
        ) {
            File(existingItem.baseFilePath)
        } else {
            val baseFileName = "snapnote_base_${now}.jpg"
            File(snapsDir, baseFileName).also { file ->
                FileOutputStream(file).use { out ->
                    baseBitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
                }
            }
        }

        // Remove outdated rendered file if updating an existing snap
        if (existingItem != null && existingItem.filePath != destFile.absolutePath) {
            synchronized(thumbnailCache) {
                thumbnailCache.remove(existingItem.filePath)
            }
            runCatching { File(existingItem.filePath).delete() }
        }

        // Export a copy to MediaStore Pictures/SnapNote so it is accessible in device gallery
        runCatching {
            saveToMediaStore(rendered, renderedFileName)
        }

        val nonEmptyTexts = textOverlays.filter { it.text.isNotBlank() }
        val summary = when {
            nonEmptyTexts.isNotEmpty() -> nonEmptyTexts.joinToString(" • ") { it.text.trim() }
            strokes.isNotEmpty() -> "Freehand sketch (${strokes.size} stroke${if (strokes.size == 1) "" else "s"})"
            else -> "Captured frame"
        }

        val item = SavedSnapItem(
            id = snapId,
            filePath = destFile.absolutePath,
            baseFilePath = baseDestFile.absolutePath,
            createdAtMillis = now,
            primaryCaption = summary,
            textLayerCount = nonEmptyTexts.size,
            strokeCount = strokes.size,
            width = rendered.width,
            height = rendered.height,
            textOverlays = nonEmptyTexts,
            strokes = strokes
        )

        val filtered = _savedSnaps.value.filterNot { it.id == snapId }
        val updated = listOf(item) + filtered
        _savedSnaps.value = updated
        persistSnapsIndex(updated)
        item
    }

    fun deleteSavedSnap(snapId: String) {
        val target = _savedSnaps.value.find { it.id == snapId } ?: return
        val updated = _savedSnaps.value.filterNot { it.id == snapId }
        _savedSnaps.value = updated
        ioScope.launch {
            synchronized(thumbnailCache) {
                thumbnailCache.remove(target.filePath)
            }
            runCatching { File(target.filePath).delete() }
            if (target.baseFilePath.isNotBlank()) {
                runCatching { File(target.baseFilePath).delete() }
            }
            persistSnapsIndex(updated)
        }
    }

    suspend fun clearAllSavedSnaps() = withContext(Dispatchers.IO) {
        val existing = _savedSnaps.value
        _savedSnaps.value = emptyList()
        synchronized(thumbnailCache) {
            thumbnailCache.evictAll()
        }
        existing.forEach { item ->
            runCatching { File(item.filePath).delete() }
            if (item.baseFilePath.isNotBlank()) {
                runCatching { File(item.baseFilePath).delete() }
            }
        }
        persistSnapsIndex(emptyList())
        _isSnapsLoaded.value = true
    }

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
        val fontRes = when (option) {
            TextFontOption.DISPLAY_GROTESK -> R.font.space_grotesk
            TextFontOption.CLEAN_SANS -> R.font.plus_jakarta_sans
            TextFontOption.MARKER_HAND -> R.font.permanent_marker
            TextFontOption.MONO_CODE -> R.font.jetbrains_mono
        }
        return runCatching {
            ResourcesCompat.getFont(appContext, fontRes)
        }.getOrNull() ?: Typeface.DEFAULT_BOLD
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
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/SnapNote")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues) ?: return
        resolver.openOutputStream(uri)?.use { stream ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 94, stream)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            contentValues.clear()
            contentValues.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, contentValues, null, null)
        }
    }

    private suspend fun loadSavedSnapsFromDisk() = withContext(Dispatchers.IO) {
        indexMutex.withLock {
            try {
                if (!indexFile.exists()) {
                    _savedSnaps.value = emptyList()
                    return@withLock
                }
                runCatching {
                    val raw = indexFile.readText()
                    val arr = JSONArray(raw)
                    val loaded = mutableListOf<SavedSnapItem>()
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        val path = obj.getString("filePath")
                        if (File(path).exists()) {
                            val texts = parseTextOverlaysJson(obj.optJSONArray("textOverlays"))
                            val strokes = parseStrokesJson(obj.optJSONArray("strokes"))
                            loaded.add(
                                SavedSnapItem(
                                    id = obj.getString("id"),
                                    filePath = path,
                                    baseFilePath = obj.optString("baseFilePath", ""),
                                    createdAtMillis = obj.getLong("createdAtMillis"),
                                    primaryCaption = obj.getString("primaryCaption"),
                                    textLayerCount = obj.optInt("textLayerCount", texts.size),
                                    strokeCount = obj.optInt("strokeCount", strokes.size),
                                    width = obj.optInt("width", 1080),
                                    height = obj.optInt("height", 1440),
                                    textOverlays = texts,
                                    strokes = strokes
                                )
                            )
                        }
                    }
                    _savedSnaps.value = loaded
                }
            } finally {
                _isSnapsLoaded.value = true
            }
        }
    }

    private suspend fun persistSnapsIndex(items: List<SavedSnapItem>) = withContext(Dispatchers.IO) {
        indexMutex.withLock {
            runCatching {
                val arr = JSONArray()
                for (item in items) {
                    val textsArr = JSONArray()
                    for (t in item.textOverlays) {
                        textsArr.put(
                            JSONObject().apply {
                                put("id", t.id)
                                put("text", t.text)
                                put("normalizedX", t.normalizedX.toDouble())
                                put("normalizedY", t.normalizedY.toDouble())
                                put("colorArgb", t.colorArgb)
                                put("fontSizeSp", t.fontSizeSp.toDouble())
                                put("bgStyle", t.bgStyle.name)
                                put("fontOption", t.fontOption.name)
                            }
                        )
                    }
                    val strokesArr = JSONArray()
                    for (s in item.strokes) {
                        val ptsArr = JSONArray()
                        for (pt in s.points) {
                            ptsArr.put(
                                JSONObject().apply {
                                    put("x", pt.x.toDouble())
                                    put("y", pt.y.toDouble())
                                }
                            )
                        }
                        strokesArr.put(
                            JSONObject().apply {
                                put("id", s.id)
                                put("colorArgb", s.colorArgb)
                                put("strokeWidthDp", s.strokeWidthDp.toDouble())
                                put("brushType", s.brushType.name)
                                put("points", ptsArr)
                            }
                        )
                    }

                    val obj = JSONObject().apply {
                        put("id", item.id)
                        put("filePath", item.filePath)
                        put("baseFilePath", item.baseFilePath)
                        put("createdAtMillis", item.createdAtMillis)
                        put("primaryCaption", item.primaryCaption)
                        put("textLayerCount", item.textLayerCount)
                        put("strokeCount", item.strokeCount)
                        put("width", item.width)
                        put("height", item.height)
                        put("textOverlays", textsArr)
                        put("strokes", strokesArr)
                    }
                    arr.put(obj)
                }
                indexFile.writeText(arr.toString())
            }
        }
    }

    private fun parseTextOverlaysJson(arr: JSONArray?): List<TextOverlayItem> {
        if (arr == null) return emptyList()
        val result = mutableListOf<TextOverlayItem>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            result.add(
                TextOverlayItem(
                    id = obj.optString("id", UUID.randomUUID().toString()),
                    text = obj.optString("text", ""),
                    normalizedX = obj.optDouble("normalizedX", 0.5).toFloat(),
                    normalizedY = obj.optDouble("normalizedY", 0.42).toFloat(),
                    colorArgb = obj.optInt("colorArgb", 0xFFFFFFFF.toInt()),
                    fontSizeSp = obj.optDouble("fontSizeSp", 24.0).toFloat(),
                    bgStyle = runCatching {
                        TextBgStyle.valueOf(obj.optString("bgStyle"))
                    }.getOrDefault(TextBgStyle.TRANSLUCENT_PILL),
                    fontOption = runCatching {
                        TextFontOption.valueOf(obj.optString("fontOption"))
                    }.getOrDefault(TextFontOption.DISPLAY_GROTESK)
                )
            )
        }
        return result
    }

    private fun parseStrokesJson(arr: JSONArray?): List<SketchStroke> {
        if (arr == null) return emptyList()
        val result = mutableListOf<SketchStroke>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val ptsArr = obj.optJSONArray("points") ?: continue
            val pts = mutableListOf<NormalizedPoint>()
            for (j in 0 until ptsArr.length()) {
                val ptObj = ptsArr.optJSONObject(j) ?: continue
                pts.add(
                    NormalizedPoint(
                        x = ptObj.optDouble("x", 0.0).toFloat(),
                        y = ptObj.optDouble("y", 0.0).toFloat()
                    )
                )
            }
            if (pts.isNotEmpty()) {
                result.add(
                    SketchStroke(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        points = pts,
                        colorArgb = obj.optInt("colorArgb", 0xFFFF8A2B.toInt()),
                        strokeWidthDp = obj.optDouble("strokeWidthDp", 6.0).toFloat(),
                        brushType = runCatching {
                            BrushType.valueOf(obj.optString("brushType"))
                        }.getOrDefault(BrushType.INK_PEN)
                    )
                )
            }
        }
        return result
    }

    companion object {
        @Volatile
        private var INSTANCE: SnapNoteRepository? = null

        fun getInstance(context: Context): SnapNoteRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: SnapNoteRepository(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
