package me.azraftaohid.snapnote.core.media

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.exifinterface.media.ExifInterface
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import me.azraftaohid.snapnote.core.common.AppResult
import me.azraftaohid.snapnote.core.common.Clock
import me.azraftaohid.snapnote.core.data.DefaultDraftRepository
import me.azraftaohid.snapnote.core.database.SnapNoteDatabase
import me.azraftaohid.snapnote.core.model.CameraAspectRatio
import me.azraftaohid.snapnote.core.storage.DefaultSnapFileStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BoundedBitmapDecoderTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var decoder: DefaultBoundedBitmapDecoder
    private lateinit var database: SnapNoteDatabase
    private lateinit var fileStore: DefaultSnapFileStore
    private lateinit var draftRepository: DefaultDraftRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        decoder = DefaultBoundedBitmapDecoder(context, Dispatchers.IO)
        database =
            Room
                .inMemoryDatabaseBuilder(context, SnapNoteDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        fileStore = DefaultSnapFileStore(tempFolder.root)
        draftRepository =
            DefaultDraftRepository(
                draftDao = database.draftDao(),
                fileStore = fileStore,
                clock =
                    object : Clock {
                        override fun nowMillis(): Long = 1_700_000_000_000L
                    },
                ioDispatcher = Dispatchers.IO,
            )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun decode4000x3000Jpeg_cropsToAllFourAspectsAndSavesBoundedDraftUnder2048px() =
        runBlocking {
            val rawJpeg = createSolidJpeg(width = 4000, height = 3000, name = "sensor_12mp.jpg")

            val cases =
                listOf(
                    Triple(CameraAspectRatio.RATIO_4_3, null, 4f / 3f),
                    Triple(CameraAspectRatio.RATIO_16_9, null, 16f / 9f),
                    Triple(CameraAspectRatio.RATIO_1_1, null, 1f),
                    Triple(CameraAspectRatio.FULL, null, 4f / 3f),
                )

            for ((aspect, viewport, expectedRatio) in cases) {
                val draftResult =
                    decoder.decodeFileAndWriteJpeg(
                        file = rawJpeg,
                        aspectRatio = aspect,
                        viewportAspectRatio = viewport,
                    ) { width, height, _, writer ->
                        draftRepository.createDraft(
                            baseFileWriter = writer,
                            width = width,
                            height = height,
                        )
                    }

                assertTrue("Expected success for $aspect, got $draftResult", draftResult is AppResult.Success)
                val draft = (draftResult as AppResult.Success).value
                assertTrue(
                    "Expected max dimension <= 2048 for $aspect, was ${draft.width}x${draft.height}",
                    maxOf(draft.width, draft.height) <= BoundedBitmapDecoder.MAX_EDIT_DIMENSION_PX,
                )
                val actualRatio = draft.width.toFloat() / draft.height.toFloat()
                assertEquals("Aspect ratio mismatch for $aspect", expectedRatio, actualRatio, 0.02f)

                // Verify the persisted file on disk is actually bounded <= 2048px (never raw 4000x3000)
                val persistedFile = fileStore.resolveDraftFile(draft.baseFile)
                assertTrue(persistedFile.isFile)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                persistedFile.inputStream().use { BitmapFactory.decodeStream(it, null, bounds) }
                assertEquals(draft.width, bounds.outWidth)
                assertEquals(draft.height, bounds.outHeight)
                assertTrue(maxOf(bounds.outWidth, bounds.outHeight) <= BoundedBitmapDecoder.MAX_EDIT_DIMENSION_PX)
            }
        }

    @Test
    fun decode4000x3000Jpeg_withPortraitViewportFullAspect_matchesViewportRatio() =
        runBlocking {
            val rawJpeg = createSolidJpeg(width = 4000, height = 3000, name = "sensor_full_portrait.jpg")
            val portraitViewportRatio = 9f / 19.5f

            val result =
                decoder.decodeFile(
                    file = rawJpeg,
                    aspectRatio = CameraAspectRatio.FULL,
                    viewportAspectRatio = portraitViewportRatio,
                )
            assertTrue(result is AppResult.Success)
            val decoded = (result as AppResult.Success).value
            try {
                assertTrue(maxOf(decoded.width, decoded.height) <= BoundedBitmapDecoder.MAX_EDIT_DIMENSION_PX)
                assertEquals(portraitViewportRatio, decoded.width.toFloat() / decoded.height.toFloat(), 0.02f)
            } finally {
                decoded.bitmap.recycle()
            }
        }

    @Test
    fun frontCaptureAlreadyMirroredAtCaptureTime_isNotMirroredAgainByDecoder() =
        runBlocking {
            // Simulate CameraX OutputFileOptions.Metadata.isReversedHorizontal = true output:
            // left half is BLUE, right half is RED, EXIF orientation is NORMAL.
            val file = tempFolder.newFile("front_mirrored.jpg")
            val bmp = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val paint = Paint()
            paint.color = Color.BLUE
            canvas.drawRect(0f, 0f, 200f, 300f, paint)
            paint.color = Color.RED
            canvas.drawRect(200f, 0f, 400f, 300f, paint)
            FileOutputStream(file).use { out ->
                assertTrue(bmp.compress(Bitmap.CompressFormat.JPEG, 100, out))
            }
            bmp.recycle()

            val result =
                decoder.decodeFile(
                    file = file,
                    aspectRatio = CameraAspectRatio.FULL,
                )
            assertTrue(result is AppResult.Success)
            val decoded = (result as AppResult.Success).value
            try {
                val leftPixel = decoded.bitmap.getPixel(50, 150)
                val rightPixel = decoded.bitmap.getPixel(350, 150)
                assertTrue("Left side should remain BLUE (not double-mirrored)", Color.blue(leftPixel) > 200)
                assertTrue("Right side should remain RED (not double-mirrored)", Color.red(rightPixel) > 200)
            } finally {
                decoded.bitmap.recycle()
            }
        }

    @Test
    fun decodeFile_extractsExifDateTimeOriginal() =
        runBlocking {
            val file = createSolidJpeg(width = 320, height = 240, name = "with_exif_date.jpg")
            ExifInterface(file).apply {
                setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, "2026:07:15 14:30:45")
                setAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL, "+02:00")
                saveAttributes()
            }

            val result = decoder.decodeFile(file = file, aspectRatio = CameraAspectRatio.FULL)
            assertTrue(result is AppResult.Success)
            val decoded = (result as AppResult.Success).value
            try {
                val expectedMillis =
                    OffsetDateTime
                        .of(2026, 7, 15, 14, 30, 45, 0, ZoneOffset.of("+02:00"))
                        .toInstant()
                        .toEpochMilli()
                assertNotNull(decoded.exifCreatedAtMillis)
                assertEquals(expectedMillis, decoded.exifCreatedAtMillis)
            } finally {
                decoded.bitmap.recycle()
            }
        }

    @Test
    fun decodeFile_missingOrCorruptFile_returnsAppResultError() =
        runBlocking {
            val missing = File(tempFolder.root, "does_not_exist.jpg")
            val missingResult = decoder.decodeFile(missing, CameraAspectRatio.RATIO_4_3)
            assertTrue(missingResult is AppResult.Error)

            val corrupt = tempFolder.newFile("corrupt.jpg")
            corrupt.writeText("not-a-valid-jpeg")
            val corruptResult = decoder.decodeFile(corrupt, CameraAspectRatio.RATIO_4_3)
            assertTrue(corruptResult is AppResult.Error)
        }

    @Test
    fun calculateInSampleSize_avoids12MpMemoryPeakAndPreserves2048pxImages() {
        assertEquals(1, DefaultBoundedBitmapDecoder.calculateInSampleSize(2048, 1536, 2048))
        assertEquals(2, DefaultBoundedBitmapDecoder.calculateInSampleSize(4032, 3024, 2048))
        assertEquals(2, DefaultBoundedBitmapDecoder.calculateInSampleSize(4000, 3000, 2048))
        assertEquals(4, DefaultBoundedBitmapDecoder.calculateInSampleSize(8000, 6000, 2048))
    }

    @Test
    fun validateJpeg_acceptsValid_andRejectsTruncatedPngAndOversized() =
        runBlocking {
            val valid = createSolidJpeg(width = 320, height = 240, name = "valid.jpg")
            assertTrue(decoder.validateJpeg(valid))

            // Truncated JPEG (cut off EOI FF D9)
            val truncated = tempFolder.newFile("truncated.jpg")
            val validBytes = valid.readBytes()
            truncated.writeBytes(validBytes.copyOf(validBytes.size - 2))
            assertTrue(!decoder.validateJpeg(truncated))

            // PNG renamed to .jpg
            val pngAsJpg = tempFolder.newFile("fake_png.jpg")
            val pngBitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
            try {
                pngAsJpg.outputStream().use { out ->
                    assertTrue(pngBitmap.compress(Bitmap.CompressFormat.PNG, 100, out))
                }
            } finally {
                pngBitmap.recycle()
            }
            assertTrue(!decoder.validateJpeg(pngAsJpg))

            // Oversized JPEG (> 2048 px)
            val oversized = createSolidJpeg(width = 2049, height = 64, name = "oversized.jpg")
            assertTrue(!decoder.validateJpeg(oversized))
        }

    @Test
    fun decodeUri_opensContentUriOnlyOnce_appliesExifAndCleansTempFile() =
        runBlocking {
            val sourceJpeg = createSolidJpeg(width = 320, height = 200, name = "single_open_source.jpg")
            ExifInterface(sourceJpeg).apply {
                setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
                setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, "2026:07:15 14:30:45")
                setAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL, "+00:00")
                saveAttributes()
            }

            val authority = "me.azraftaohid.snapnote.test.countingprovider"
            val provider =
                Robolectric
                    .buildContentProvider(CountingImageContentProvider::class.java)
                    .create(authority)
                    .get()
            provider.backingFile = sourceJpeg

            val sharedDir = File(context.cacheDir, "shared")
            val beforeFiles =
                sharedDir
                    .listFiles()
                    ?.map { it.name }
                    .orEmpty()
                    .toSet()

            val uriString = "content://$authority/photo.jpg"
            val result = decoder.decodeUri(uriString, CameraAspectRatio.FULL)
            assertTrue("Expected decodeUri success, got $result", result is AppResult.Success)
            val decoded = (result as AppResult.Success).value
            try {
                assertEquals("Content URI must be opened exactly once", 1, provider.openCount.get())
                assertEquals(200, decoded.width)
                assertEquals(320, decoded.height)
                assertNotNull(decoded.exifCreatedAtMillis)
            } finally {
                decoded.bitmap.recycle()
            }

            val afterFiles =
                sharedDir
                    .listFiles()
                    ?.map { it.name }
                    .orEmpty()
                    .toSet()
            assertEquals("Temporary import file must be deleted after decodeUri", beforeFiles, afterFiles)
        }

    private fun createSolidJpeg(
        width: Int,
        height: Int,
        name: String,
    ): File {
        val file = tempFolder.newFile(name)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            Canvas(bitmap).drawColor(Color.rgb(32, 64, 128))
            FileOutputStream(file).use { out ->
                assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 70, out))
            }
        } finally {
            bitmap.recycle()
        }
        return file
    }

    private class CountingImageContentProvider : ContentProvider() {
        var backingFile: File? = null
        val openCount = AtomicInteger(0)

        override fun onCreate(): Boolean = true

        override fun openFile(
            uri: Uri,
            mode: String,
        ): ParcelFileDescriptor {
            openCount.incrementAndGet()
            val file = requireNotNull(backingFile)
            return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        }

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?,
        ): Cursor? = null

        override fun getType(uri: Uri): String = "image/jpeg"

        override fun insert(
            uri: Uri,
            values: ContentValues?,
        ): Uri? = null

        override fun delete(
            uri: Uri,
            selection: String?,
            selectionArgs: Array<out String>?,
        ): Int = 0

        override fun update(
            uri: Uri,
            values: ContentValues?,
            selection: String?,
            selectionArgs: Array<out String>?,
        ): Int = 0
    }
}
