package me.azraftaohid.snapnote.core.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import me.azraftaohid.snapnote.core.common.AppResult
import me.azraftaohid.snapnote.core.common.IoDispatcher
import me.azraftaohid.snapnote.core.common.runAppCatching
import me.azraftaohid.snapnote.core.model.CameraAspectRatio
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.io.RandomAccessFile
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.math.roundToInt

data class DecodedBitmapResult(
    val bitmap: Bitmap,
    val width: Int,
    val height: Int,
    val exifCreatedAtMillis: Long?,
)

interface BoundedBitmapDecoder {
    suspend fun decodeFile(
        file: File,
        aspectRatio: CameraAspectRatio,
        viewportAspectRatio: Float? = null,
        maxDimensionPx: Int = MAX_EDIT_DIMENSION_PX,
    ): AppResult<DecodedBitmapResult>

    suspend fun decodeUri(
        uriString: String,
        aspectRatio: CameraAspectRatio,
        viewportAspectRatio: Float? = null,
        maxDimensionPx: Int = MAX_EDIT_DIMENSION_PX,
    ): AppResult<DecodedBitmapResult>

    suspend fun <T> decodeFileAndWriteJpeg(
        file: File,
        aspectRatio: CameraAspectRatio,
        viewportAspectRatio: Float? = null,
        maxDimensionPx: Int = MAX_EDIT_DIMENSION_PX,
        jpegQuality: Int = DEFAULT_JPEG_QUALITY,
        persist: suspend (
            width: Int,
            height: Int,
            exifCreatedAtMillis: Long?,
            writer: (OutputStream) -> Unit,
        ) -> AppResult<T>,
    ): AppResult<T>

    suspend fun <T> decodeUriAndWriteJpeg(
        uriString: String,
        aspectRatio: CameraAspectRatio,
        viewportAspectRatio: Float? = null,
        maxDimensionPx: Int = MAX_EDIT_DIMENSION_PX,
        jpegQuality: Int = DEFAULT_JPEG_QUALITY,
        persist: suspend (
            width: Int,
            height: Int,
            exifCreatedAtMillis: Long?,
            writer: (OutputStream) -> Unit,
        ) -> AppResult<T>,
    ): AppResult<T>

    suspend fun validateJpeg(
        file: File,
        maxDimensionPx: Int = MAX_EDIT_DIMENSION_PX,
    ): Boolean

    companion object {
        const val MAX_EDIT_DIMENSION_PX: Int = 2048
        const val DEFAULT_JPEG_QUALITY: Int = 92
    }
}

@Singleton
class DefaultBoundedBitmapDecoder
    @Inject
    constructor(
        @param:ApplicationContext private val appContext: Context,
        @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) : BoundedBitmapDecoder {
        override suspend fun decodeFile(
            file: File,
            aspectRatio: CameraAspectRatio,
            viewportAspectRatio: Float?,
            maxDimensionPx: Int,
        ): AppResult<DecodedBitmapResult> =
            withContext(ioDispatcher) {
                runAppCatching {
                    decodeFileInternal(
                        file = file,
                        aspectRatio = aspectRatio,
                        viewportAspectRatio = viewportAspectRatio,
                        maxDimensionPx = maxDimensionPx,
                    )
                }
            }

        override suspend fun decodeUri(
            uriString: String,
            aspectRatio: CameraAspectRatio,
            viewportAspectRatio: Float?,
            maxDimensionPx: Int,
        ): AppResult<DecodedBitmapResult> =
            withContext(ioDispatcher) {
                runAppCatching {
                    require(maxDimensionPx > 0) { "maxDimensionPx must be positive" }
                    val uri = Uri.parse(uriString)
                    val resolver = appContext.contentResolver
                    val sharedTempDir = File(appContext.cacheDir, SHARED_TEMP_DIR_NAME)
                    if (!sharedTempDir.exists() && !sharedTempDir.mkdirs() && !sharedTempDir.isDirectory) {
                        throw IOException("Unable to create cache directory for URI decode")
                    }
                    val tempFile = File(sharedTempDir, "${IMPORT_TEMP_PREFIX}${UUID.randomUUID()}.tmp")
                    try {
                        resolver.openInputStream(uri)?.use { input ->
                            tempFile.outputStream().use { output ->
                                input.copyTo(output)
                            }
                        } ?: throw IOException("Unable to open image stream")

                        decodeFileInternal(
                            file = tempFile,
                            aspectRatio = aspectRatio,
                            viewportAspectRatio = viewportAspectRatio,
                            maxDimensionPx = maxDimensionPx,
                        )
                    } finally {
                        tempFile.delete()
                    }
                }
            }

        private fun decodeFileInternal(
            file: File,
            aspectRatio: CameraAspectRatio,
            viewportAspectRatio: Float?,
            maxDimensionPx: Int,
        ): DecodedBitmapResult {
            require(maxDimensionPx > 0) { "maxDimensionPx must be positive" }
            if (!file.isFile) {
                throw IOException("Image file does not exist: ${file.name}")
            }

            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            file.inputStream().use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            val rawW = boundsOpts.outWidth
            val rawH = boundsOpts.outHeight
            if (rawW <= 0 || rawH <= 0) {
                throw IOException("Unable to read image bounds for ${file.name}")
            }

            val sampleSize = calculateInSampleSize(rawW, rawH, maxDimensionPx)
            val decodeOpts =
                BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
            val sampled =
                file.inputStream().use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOpts)
                } ?: throw IOException("Unable to decode image file: ${file.name}")

            var handedOffToFinalize = false
            return try {
                val exif = ExifInterface(file)
                val orientation =
                    exif.getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL,
                    )
                val exifCreatedAtMillis = parseExifCreatedAtMillis(exif)
                handedOffToFinalize = true
                finalizeDecodedBitmap(
                    sampled = sampled,
                    orientation = orientation,
                    exifCreatedAtMillis = exifCreatedAtMillis,
                    aspectRatio = aspectRatio,
                    viewportAspectRatio = viewportAspectRatio,
                    maxDimensionPx = maxDimensionPx,
                )
            } finally {
                if (!handedOffToFinalize && !sampled.isRecycled) {
                    sampled.recycle()
                }
            }
        }

        override suspend fun <T> decodeFileAndWriteJpeg(
            file: File,
            aspectRatio: CameraAspectRatio,
            viewportAspectRatio: Float?,
            maxDimensionPx: Int,
            jpegQuality: Int,
            persist: suspend (
                width: Int,
                height: Int,
                exifCreatedAtMillis: Long?,
                writer: (OutputStream) -> Unit,
            ) -> AppResult<T>,
        ): AppResult<T> =
            when (
                val decoded =
                    decodeFile(
                        file = file,
                        aspectRatio = aspectRatio,
                        viewportAspectRatio = viewportAspectRatio,
                        maxDimensionPx = maxDimensionPx,
                    )
            ) {
                is AppResult.Error -> decoded
                is AppResult.Success -> {
                    val result = decoded.value
                    try {
                        persist(result.width, result.height, result.exifCreatedAtMillis) { out ->
                            check(result.bitmap.compress(Bitmap.CompressFormat.JPEG, jpegQuality, out)) {
                                "Failed to encode bounded JPEG"
                            }
                        }
                    } finally {
                        if (!result.bitmap.isRecycled) {
                            result.bitmap.recycle()
                        }
                    }
                }
            }

        override suspend fun <T> decodeUriAndWriteJpeg(
            uriString: String,
            aspectRatio: CameraAspectRatio,
            viewportAspectRatio: Float?,
            maxDimensionPx: Int,
            jpegQuality: Int,
            persist: suspend (
                width: Int,
                height: Int,
                exifCreatedAtMillis: Long?,
                writer: (OutputStream) -> Unit,
            ) -> AppResult<T>,
        ): AppResult<T> =
            when (
                val decoded =
                    decodeUri(
                        uriString = uriString,
                        aspectRatio = aspectRatio,
                        viewportAspectRatio = viewportAspectRatio,
                        maxDimensionPx = maxDimensionPx,
                    )
            ) {
                is AppResult.Error -> decoded
                is AppResult.Success -> {
                    val result = decoded.value
                    try {
                        persist(result.width, result.height, result.exifCreatedAtMillis) { out ->
                            check(result.bitmap.compress(Bitmap.CompressFormat.JPEG, jpegQuality, out)) {
                                "Failed to encode bounded JPEG"
                            }
                        }
                    } finally {
                        if (!result.bitmap.isRecycled) {
                            result.bitmap.recycle()
                        }
                    }
                }
            }

        /**
         * Validates that [file] is a complete JPEG within [maxDimensionPx]:
         * 1. Starts with SOI (`FF D8`) and ends strictly with EOI (`FF D9`, no trailing zero padding).
         * 2. Bounds decode reports `image/jpeg` with width and height in `1..maxDimensionPx`.
         * 3. Downsampled decode (`inSampleSize >= 8`) succeeds and recycles the bitmap immediately.
         */
        override suspend fun validateJpeg(
            file: File,
            maxDimensionPx: Int,
        ): Boolean =
            withContext(ioDispatcher) {
                try {
                    if (maxDimensionPx <= 0 || !file.isFile) return@withContext false
                    val length = file.length()
                    if (length < 4L) return@withContext false

                    val hasValidMarkers =
                        RandomAccessFile(file, "r").use { raf ->
                            val soi0 = raf.read()
                            val soi1 = raf.read()
                            if (soi0 != 0xFF || soi1 != 0xD8) return@use false
                            raf.seek(length - 2L)
                            val eoi0 = raf.read()
                            val eoi1 = raf.read()
                            eoi0 == 0xFF && eoi1 == 0xD9
                        }
                    if (!hasValidMarkers) return@withContext false

                    val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    file.inputStream().use { stream ->
                        BitmapFactory.decodeStream(stream, null, boundsOpts)
                    }
                    if (boundsOpts.outMimeType != JPEG_MIME_TYPE) return@withContext false
                    if (boundsOpts.outWidth !in 1..maxDimensionPx || boundsOpts.outHeight !in 1..maxDimensionPx) {
                        return@withContext false
                    }

                    val decodeOpts =
                        BitmapFactory.Options().apply {
                            inSampleSize = VALIDATION_SAMPLE_SIZE
                            inPreferredConfig = Bitmap.Config.RGB_565
                        }
                    val decoded =
                        file.inputStream().use { stream ->
                            BitmapFactory.decodeStream(stream, null, decodeOpts)
                        } ?: return@withContext false
                    try {
                        true
                    } finally {
                        if (!decoded.isRecycled) {
                            decoded.recycle()
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    false
                }
            }

        private fun finalizeDecodedBitmap(
            sampled: Bitmap,
            orientation: Int,
            exifCreatedAtMillis: Long?,
            aspectRatio: CameraAspectRatio,
            viewportAspectRatio: Float?,
            maxDimensionPx: Int,
        ): DecodedBitmapResult {
            var current = sampled
            try {
                current = applyExifOrientation(current, orientation)
                current = cropToAspectRatio(current, aspectRatio, viewportAspectRatio)
                current = downscaleToBudget(current, maxDimensionPx)
                return DecodedBitmapResult(
                    bitmap = current,
                    width = current.width,
                    height = current.height,
                    exifCreatedAtMillis = exifCreatedAtMillis,
                )
            } catch (t: Throwable) {
                if (!current.isRecycled) {
                    current.recycle()
                }
                throw t
            }
        }

        internal companion object {
            private const val SHARED_TEMP_DIR_NAME = "shared"
            private const val IMPORT_TEMP_PREFIX = ".tmp_import_"
            private const val JPEG_MIME_TYPE = "image/jpeg"
            private const val VALIDATION_SAMPLE_SIZE = 8
            private val EXIF_DATE_FORMATTER: DateTimeFormatter =
                DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss")

            internal fun calculateInSampleSize(
                rawWidth: Int,
                rawHeight: Int,
                maxDimensionPx: Int,
            ): Int {
                var inSampleSize = 1
                val maxSide = maxOf(rawWidth, rawHeight).toLong()
                val maxSampledSide = maxOf(maxDimensionPx.toLong(), (maxDimensionPx.toLong() * 4L) / 3L)
                while (maxSide / inSampleSize > maxSampledSide) {
                    inSampleSize *= 2
                }
                return inSampleSize
            }

            internal fun applyExifOrientation(
                source: Bitmap,
                orientation: Int,
            ): Bitmap {
                val matrix = Matrix()
                when (orientation) {
                    ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
                    ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
                    ExifInterface.ORIENTATION_FLIP_VERTICAL -> {
                        matrix.setRotate(180f)
                        matrix.postScale(-1f, 1f)
                    }
                    ExifInterface.ORIENTATION_TRANSPOSE -> {
                        matrix.setRotate(90f)
                        matrix.postScale(-1f, 1f)
                    }
                    ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
                    ExifInterface.ORIENTATION_TRANSVERSE -> {
                        matrix.setRotate(-90f)
                        matrix.postScale(-1f, 1f)
                    }
                    ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(-90f)
                    else -> return source
                }
                val transformed =
                    Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
                if (transformed !== source) {
                    source.recycle()
                }
                return transformed
            }

            internal fun cropToAspectRatio(
                source: Bitmap,
                aspectRatio: CameraAspectRatio,
                viewportAspectRatio: Float?,
            ): Bitmap {
                val srcW = source.width
                val srcH = source.height
                if (srcW <= 2 || srcH <= 2) return source

                val targetRatio =
                    if (viewportAspectRatio != null && viewportAspectRatio > 0f) {
                        when (aspectRatio) {
                            CameraAspectRatio.FULL -> viewportAspectRatio
                            else -> aspectRatio.targetWidthOverHeight(viewportAspectRatio * 1000f, 1000f)
                        }
                    } else {
                        when (aspectRatio) {
                            CameraAspectRatio.FULL -> return source
                            else -> aspectRatio.targetWidthOverHeight(srcW.toFloat(), srcH.toFloat())
                        }
                    }

                val currentRatio = srcW.toFloat() / srcH.toFloat()
                if (abs(currentRatio - targetRatio) <= 0.01f) {
                    return source
                }

                val cropW: Int
                val cropH: Int
                if (currentRatio > targetRatio) {
                    cropH = srcH
                    cropW = (srcH * targetRatio).roundToInt().coerceIn(1, srcW)
                } else {
                    cropW = srcW
                    cropH = (srcW / targetRatio).roundToInt().coerceIn(1, srcH)
                }

                val startX = ((srcW - cropW) / 2).coerceAtLeast(0)
                val startY = ((srcH - cropH) / 2).coerceAtLeast(0)
                val cropped = Bitmap.createBitmap(source, startX, startY, cropW, cropH)
                if (cropped !== source) {
                    source.recycle()
                }
                return cropped
            }

            internal fun downscaleToBudget(
                source: Bitmap,
                maxDimensionPx: Int,
            ): Bitmap {
                val srcW = source.width
                val srcH = source.height
                val maxSide = maxOf(srcW, srcH)
                if (maxSide <= maxDimensionPx) {
                    return source
                }
                val scale = maxDimensionPx.toFloat() / maxSide.toFloat()
                val targetW = (srcW * scale).roundToInt().coerceAtLeast(1)
                val targetH = (srcH * scale).roundToInt().coerceAtLeast(1)
                val scaled = Bitmap.createScaledBitmap(source, targetW, targetH, true)
                if (scaled !== source) {
                    source.recycle()
                }
                return scaled
            }

            internal fun parseExifCreatedAtMillis(exif: ExifInterface): Long? {
                val rawDate = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)?.trim()
                if (rawDate.isNullOrEmpty()) return null
                return runCatching {
                    val localDateTime = LocalDateTime.parse(rawDate, EXIF_DATE_FORMATTER)
                    val offsetAttr = exif.getAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL)?.trim()
                    val instant =
                        if (!offsetAttr.isNullOrEmpty()) {
                            localDateTime.toInstant(ZoneOffset.of(offsetAttr))
                        } else {
                            localDateTime.atZone(ZoneId.systemDefault()).toInstant()
                        }
                    instant.toEpochMilli()
                }.getOrNull()
            }
        }
    }
