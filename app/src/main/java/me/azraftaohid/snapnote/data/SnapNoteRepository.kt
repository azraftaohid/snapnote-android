package me.azraftaohid.snapnote.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Environment
import android.provider.MediaStore
import android.util.LruCache
import androidx.core.content.FileProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import me.azraftaohid.snapnote.core.common.AppResult
import me.azraftaohid.snapnote.core.common.ApplicationScope
import me.azraftaohid.snapnote.core.common.Clock
import me.azraftaohid.snapnote.core.common.IoDispatcher
import me.azraftaohid.snapnote.core.data.SettingsRepository
import me.azraftaohid.snapnote.core.data.SnapRepository
import me.azraftaohid.snapnote.core.model.AnnotationDoc
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.CameraAspectRatio
import me.azraftaohid.snapnote.core.model.PostCaptureBehavior
import me.azraftaohid.snapnote.core.model.SavedSnapItem
import me.azraftaohid.snapnote.core.model.SketchStroke
import me.azraftaohid.snapnote.core.model.Snap
import me.azraftaohid.snapnote.core.model.SnapNoteSettings
import me.azraftaohid.snapnote.core.model.TextBgStyle
import me.azraftaohid.snapnote.core.model.TextFontOption
import me.azraftaohid.snapnote.core.model.TextOverlayItem
import me.azraftaohid.snapnote.core.rendering.AnnotationRenderer
import me.azraftaohid.snapnote.core.rendering.TimestampFormatter
import me.azraftaohid.snapnote.core.storage.SnapFileStore
import java.io.File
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
    private val annotationRenderer: AnnotationRenderer,
    private val timestampFormatter: TimestampFormatter,
    private val clock: Clock,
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
        val previousItem = existingSnapId?.let { id -> _savedSnaps.value.find { it.id == id } }
        val createdAtMillis = previousItem?.createdAtMillis ?: clock.nowMillis()
        val rendered = annotationRenderer.renderToBitmap(
            baseBitmap = baseBitmap,
            doc = AnnotationDoc(textOverlays = textOverlays, strokes = strokes),
            stamp = if (stampTimestamp) timestampFormatter.format(createdAtMillis) else null,
        )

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
