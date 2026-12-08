package me.azraftaohid.snapnote.core.data.backup

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import me.azraftaohid.snapnote.core.common.AppResult
import me.azraftaohid.snapnote.core.common.Clock
import me.azraftaohid.snapnote.core.data.DefaultSnapRepository
import me.azraftaohid.snapnote.core.data.SettingsRepository
import me.azraftaohid.snapnote.core.data.SnapStorageLock
import me.azraftaohid.snapnote.core.database.DraftEntity
import me.azraftaohid.snapnote.core.database.ImportedSnapRows
import me.azraftaohid.snapnote.core.database.SnapDao
import me.azraftaohid.snapnote.core.database.SnapEntity
import me.azraftaohid.snapnote.core.database.SnapNoteDatabase
import me.azraftaohid.snapnote.core.media.DefaultBoundedBitmapDecoder
import me.azraftaohid.snapnote.core.model.AnnotationDoc
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.CameraAspectRatio
import me.azraftaohid.snapnote.core.model.NormalizedPoint
import me.azraftaohid.snapnote.core.model.PostCaptureBehavior
import me.azraftaohid.snapnote.core.model.SettingsPatch
import me.azraftaohid.snapnote.core.model.SketchStroke
import me.azraftaohid.snapnote.core.model.SnapNoteSettings
import me.azraftaohid.snapnote.core.model.TextBgStyle
import me.azraftaohid.snapnote.core.model.TextFontOption
import me.azraftaohid.snapnote.core.model.TextOverlayItem
import me.azraftaohid.snapnote.core.model.toPatch
import me.azraftaohid.snapnote.core.storage.DefaultSnapFileStore
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.Base64
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class FullBackupRestoreTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var sourceDb: SnapNoteDatabase
    private lateinit var targetDb: SnapNoteDatabase
    private lateinit var sourceFiles: DefaultSnapFileStore
    private lateinit var targetFiles: DefaultSnapFileStore

    private val fixedClock =
        object : Clock {
            override fun nowMillis(): Long = 1_700_000_000_000L
        }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        sourceDb = Room.inMemoryDatabaseBuilder(context, SnapNoteDatabase::class.java).allowMainThreadQueries().build()
        targetDb = Room.inMemoryDatabaseBuilder(context, SnapNoteDatabase::class.java).allowMainThreadQueries().build()
        sourceFiles = DefaultSnapFileStore(tempFolder.newFolder("source_files"))
        targetFiles = DefaultSnapFileStore(tempFolder.newFolder("target_files"))
    }

    @After
    fun tearDown() {
        sourceDb.close()
        targetDb.close()
    }

    @Test
    fun fullRoundTrip_preservesSnapsImagesOrderAnnotationsTimestampsAndClearsGalleryUri() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val sourceLock = SnapStorageLock()
            val sourceSnapRepo = DefaultSnapRepository(sourceDb.snapDao(), sourceFiles, fixedClock, dispatcher, sourceLock)
            val streamProvider = InMemoryDocumentStreamProvider()

            val baseJpeg = createJpegBytes(120, 90, Color.RED)
            val renderJpeg = createJpegBytes(120, 90, Color.BLUE)
            val strokePoints =
                listOf(
                    NormalizedPoint(0.1f, 0.2f),
                    NormalizedPoint(0.4f, 0.5f),
                    NormalizedPoint(0.8f, 0.9f),
                )
            val annotations =
                AnnotationDoc(
                    textOverlays =
                        listOf(
                            TextOverlayItem(
                                id = UUID.randomUUID().toString(),
                                text = "First badge",
                                normalizedX = 0.25f,
                                normalizedY = 0.30f,
                                colorArgb = Color.YELLOW,
                                fontSizeSp = 28f,
                                bgStyle = TextBgStyle.SOLID_BANNER,
                                fontOption = TextFontOption.MONO_CODE,
                            ),
                            TextOverlayItem(
                                id = UUID.randomUUID().toString(),
                                text = "Second badge",
                                normalizedX = 0.70f,
                                normalizedY = 0.75f,
                                colorArgb = Color.WHITE,
                                fontSizeSp = 20f,
                                bgStyle = TextBgStyle.TECHNICAL_STAMP,
                                fontOption = TextFontOption.MARKER_HAND,
                            ),
                        ),
                    strokes =
                        listOf(
                            SketchStroke(
                                id = UUID.randomUUID().toString(),
                                points = strokePoints,
                                colorArgb = Color.GREEN,
                                strokeWidthDp = 9f,
                                brushType = BrushType.ARROW_CALLOUT,
                            ),
                        ),
                )

            val saved =
                (
                    sourceSnapRepo.saveSnap(
                        baseFileWriter = { it.write(baseJpeg) },
                        renderFileWriter = { it.write(renderJpeg) },
                        width = 120,
                        height = 90,
                        caption = "First badge",
                        annotations = annotations,
                        galleryUri = "content://media/external/images/media/42",
                        createdAtMillis = 1_650_000_000_000L,
                    ) as AppResult.Success
                ).value

            val sourceBackupRepo =
                createBackupRepo(
                    db = sourceDb,
                    fileStore = sourceFiles,
                    settingsRepo = FakeSettingsRepo(SnapNoteSettings(hapticFeedback = false)),
                    streamProvider = streamProvider,
                    storageLock = sourceLock,
                    dispatcher = dispatcher,
                )

            val backupUri = "content://test/full-roundtrip.zip"
            val exportResult = sourceBackupRepo.export(BackupScope.FULL, backupUri)
            assertTrue(exportResult is AppResult.Success)
            assertEquals(1, (exportResult as AppResult.Success).value.snapCount)

            val targetSettings = FakeSettingsRepo(SnapNoteSettings(hapticFeedback = true))
            val targetBackupRepo =
                createBackupRepo(
                    db = targetDb,
                    fileStore = targetFiles,
                    settingsRepo = targetSettings,
                    streamProvider = streamProvider,
                    storageLock = SnapStorageLock(),
                    dispatcher = dispatcher,
                )

            val inspectResult = targetBackupRepo.inspect(backupUri)
            assertTrue("Inspect failed: $inspectResult", inspectResult is AppResult.Success)
            val preview = (inspectResult as AppResult.Success).value
            assertEquals(BackupScope.FULL, preview.scope)
            assertEquals(1, preview.snapCount)
            assertEquals(0, preview.duplicateCount)
            assertEquals(0, preview.existingSnapCount)

            val confirmResult = targetBackupRepo.confirmImport(ImportOptions(mode = ImportMode.MERGE, restoreSettings = true))
            assertTrue(confirmResult is AppResult.Success)
            assertEquals(ImportResult.Success(1, 0, true), (confirmResult as AppResult.Success).value)

            val targetSnapRepo = DefaultSnapRepository(targetDb.snapDao(), targetFiles, fixedClock, dispatcher)
            val imported = targetSnapRepo.snaps.first().single()
            assertEquals(saved.id, imported.id)
            assertEquals(saved.caption, imported.caption)
            assertEquals(saved.createdAtMillis, imported.createdAtMillis)
            assertEquals(saved.updatedAtMillis, imported.updatedAtMillis)
            assertEquals(saved.width, imported.width)
            assertEquals(saved.height, imported.height)
            assertNull("galleryUri must never be exported/restored", imported.galleryUri)
            assertArrayEquals(baseJpeg, targetFiles.resolveSnapFile(imported.baseFile).readBytes())
            assertArrayEquals(renderJpeg, targetFiles.resolveSnapFile(imported.renderFile).readBytes())
            assertEquals(
                listOf("First badge", "Second badge"),
                imported.annotations.textOverlays.map { it.text },
            )
            assertEquals(1, imported.annotations.strokes.size)
            assertEquals(
                strokePoints,
                imported.annotations.strokes
                    .single()
                    .points,
            )
            assertEquals(
                BrushType.ARROW_CALLOUT,
                imported.annotations.strokes
                    .single()
                    .brushType,
            )
            assertEquals(false, targetSettings.current.hapticFeedback)
            assertStagingEmpty(targetFiles)
        }

    @Test
    fun inspectRejections_eachInvalidArchiveDeletesStagingAndLeavesDbAndSnapsUnchanged() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val validJpeg1 = createJpegBytes(64, 64, Color.RED)
            val validJpeg2 = createJpegBytes(64, 64, Color.BLUE)
            val snapId1 = UUID.randomUUID().toString()
            val snapId2 = UUID.randomUUID().toString()

            fun refFor(
                entry: String,
                bytes: ByteArray,
            ) = BackupImageRefDto(entry = entry, sha256 = sha256Hex(bytes), bytes = bytes.size.toLong())

            fun baseSnapDto(
                id: String = snapId1,
                base: BackupImageRefDto = refFor("images/b1.jpg", validJpeg1),
                render: BackupImageRefDto = refFor("images/r1.jpg", validJpeg2),
                overlays: List<BackupTextOverlayDto> = emptyList(),
                strokes: List<BackupStrokeDto> = emptyList(),
            ) = BackupSnapDto(
                id = id,
                createdAtMillis = 1000L,
                updatedAtMillis = 1000L,
                width = 64,
                height = 64,
                caption = "cap",
                base = base,
                render = render,
                textOverlays = overlays,
                strokes = strokes,
            )

            // 1. Duplicate snap ID
            assertInspectRejected(
                dispatcher = dispatcher,
                zip =
                    buildFullZip(
                        snapCount = 2,
                        snapsJson =
                            encodeSnaps(
                                listOf(
                                    baseSnapDto(id = snapId1),
                                    baseSnapDto(
                                        id = snapId1,
                                        base = refFor("images/b2.jpg", validJpeg1),
                                        render = refFor("images/r2.jpg", validJpeg2),
                                    ),
                                ),
                            ),
                        images =
                            mapOf(
                                "images/b1.jpg" to validJpeg1,
                                "images/r1.jpg" to validJpeg2,
                                "images/b2.jpg" to validJpeg1,
                                "images/r2.jpg" to validJpeg2,
                            ),
                    ),
            )

            // 2. Two snaps sharing one image entry
            assertInspectRejected(
                dispatcher = dispatcher,
                zip =
                    buildFullZip(
                        snapCount = 2,
                        snapsJson =
                            encodeSnaps(
                                listOf(
                                    baseSnapDto(id = snapId1),
                                    baseSnapDto(
                                        id = snapId2,
                                        base = refFor("images/b1.jpg", validJpeg1),
                                        render = refFor("images/r2.jpg", validJpeg2),
                                    ),
                                ),
                            ),
                        images =
                            mapOf(
                                "images/b1.jpg" to validJpeg1,
                                "images/r1.jpg" to validJpeg2,
                                "images/r2.jpg" to validJpeg2,
                            ),
                    ),
            )

            // 3. base == render
            assertInspectRejected(
                dispatcher = dispatcher,
                zip =
                    buildFullZip(
                        snapCount = 1,
                        snapsJson =
                            encodeSnaps(
                                listOf(
                                    baseSnapDto(
                                        base = refFor("images/b1.jpg", validJpeg1),
                                        render = refFor("images/b1.jpg", validJpeg1),
                                    ),
                                ),
                            ),
                        images = mapOf("images/b1.jpg" to validJpeg1),
                    ),
            )

            // 4. Unreferenced image entry
            assertInspectRejected(
                dispatcher = dispatcher,
                zip =
                    buildFullZip(
                        snapCount = 1,
                        snapsJson = encodeSnaps(listOf(baseSnapDto())),
                        images =
                            mapOf(
                                "images/b1.jpg" to validJpeg1,
                                "images/r1.jpg" to validJpeg2,
                                "images/orphan.jpg" to validJpeg1,
                            ),
                    ),
            )

            // 5. SHA-256 mismatch
            assertInspectRejected(
                dispatcher = dispatcher,
                zip =
                    buildFullZip(
                        snapCount = 1,
                        snapsJson =
                            encodeSnaps(
                                listOf(
                                    baseSnapDto(
                                        base = BackupImageRefDto("images/b1.jpg", "0".repeat(64), validJpeg1.size.toLong()),
                                    ),
                                ),
                            ),
                        images = mapOf("images/b1.jpg" to validJpeg1, "images/r1.jpg" to validJpeg2),
                    ),
            )

            // 6. Byte-count mismatch
            assertInspectRejected(
                dispatcher = dispatcher,
                zip =
                    buildFullZip(
                        snapCount = 1,
                        snapsJson =
                            encodeSnaps(
                                listOf(
                                    baseSnapDto(
                                        base = BackupImageRefDto("images/b1.jpg", sha256Hex(validJpeg1), validJpeg1.size.toLong() + 1L),
                                    ),
                                ),
                            ),
                        images = mapOf("images/b1.jpg" to validJpeg1, "images/r1.jpg" to validJpeg2),
                    ),
            )

            // 7. Truncated JPEG (EOI stripped)
            val truncatedJpeg = validJpeg1.copyOf(validJpeg1.size - 2)
            assertInspectRejected(
                dispatcher = dispatcher,
                zip =
                    buildFullZip(
                        snapCount = 1,
                        snapsJson = encodeSnaps(listOf(baseSnapDto(base = refFor("images/b1.jpg", truncatedJpeg)))),
                        images = mapOf("images/b1.jpg" to truncatedJpeg, "images/r1.jpg" to validJpeg2),
                    ),
            )

            // 8. PNG renamed .jpg
            val pngBytes = createPngBytes(64, 64)
            assertInspectRejected(
                dispatcher = dispatcher,
                zip =
                    buildFullZip(
                        snapCount = 1,
                        snapsJson = encodeSnaps(listOf(baseSnapDto(base = refFor("images/b1.jpg", pngBytes)))),
                        images = mapOf("images/b1.jpg" to pngBytes, "images/r1.jpg" to validJpeg2),
                    ),
            )

            // 9. Oversized JPEG (> 2048 px)
            val oversizedJpeg = createJpegBytes(2049, 32, Color.CYAN)
            assertInspectRejected(
                dispatcher = dispatcher,
                zip =
                    buildFullZip(
                        snapCount = 1,
                        snapsJson = encodeSnaps(listOf(baseSnapDto(base = refFor("images/b1.jpg", oversizedJpeg)))),
                        images = mapOf("images/b1.jpg" to oversizedJpeg, "images/r1.jpg" to validJpeg2),
                    ),
            )

            // 10. NaN overlay coordinate
            val nanOverlayJson =
                """[{"id":"$snapId1","createdAtMillis":1000,"updatedAtMillis":1000,"width":64,"height":64,"caption":"c",""" +
                    """"base":{"entry":"images/b1.jpg","sha256":"${sha256Hex(validJpeg1)}","bytes":${validJpeg1.size}},""" +
                    """"render":{"entry":"images/r1.jpg","sha256":"${sha256Hex(validJpeg2)}","bytes":${validJpeg2.size}},""" +
                    """"textOverlays":[{"id":"o1","text":"hi","normalizedX":NaN,"normalizedY":0.5,"colorArgb":-1,""" +
                    """"fontSizeSp":24.0,"bgStyle":"TRANSLUCENT_PILL","fontOption":"DISPLAY_GROTESK"}],"strokes":[]}]"""
            assertInspectRejected(
                dispatcher = dispatcher,
                zip =
                    buildFullZip(
                        snapCount = 1,
                        snapsJson = nanOverlayJson,
                        images = mapOf("images/b1.jpg" to validJpeg1, "images/r1.jpg" to validJpeg2),
                    ),
            )

            // 11. Invalid stroke base64 and invalid byte length (not multiple of 8)
            assertInspectRejected(
                dispatcher = dispatcher,
                zip =
                    buildFullZip(
                        snapCount = 1,
                        snapsJson =
                            encodeSnaps(
                                listOf(
                                    baseSnapDto(
                                        strokes =
                                            listOf(
                                                BackupStrokeDto(
                                                    points = "!!!not-base64!!!",
                                                    colorArgb = Color.RED,
                                                    strokeWidthDp = 4f,
                                                    brushType = BrushType.INK_PEN.name,
                                                ),
                                            ),
                                    ),
                                ),
                            ),
                        images = mapOf("images/b1.jpg" to validJpeg1, "images/r1.jpg" to validJpeg2),
                    ),
            )
            val fiveBytesBase64 = Base64.getEncoder().encodeToString(byteArrayOf(1, 2, 3, 4, 5))
            assertInspectRejected(
                dispatcher = dispatcher,
                zip =
                    buildFullZip(
                        snapCount = 1,
                        snapsJson =
                            encodeSnaps(
                                listOf(
                                    baseSnapDto(
                                        strokes =
                                            listOf(
                                                BackupStrokeDto(
                                                    points = fiveBytesBase64,
                                                    colorArgb = Color.RED,
                                                    strokeWidthDp = 4f,
                                                    brushType = BrushType.INK_PEN.name,
                                                ),
                                            ),
                                    ),
                                ),
                            ),
                        images = mapOf("images/b1.jpg" to validJpeg1, "images/r1.jpg" to validJpeg2),
                    ),
            )

            // 12. manifest.snapCount != snaps.size
            assertInspectRejected(
                dispatcher = dispatcher,
                zip =
                    buildFullZip(
                        snapCount = 2,
                        snapsJson = encodeSnaps(listOf(baseSnapDto())),
                        images = mapOf("images/b1.jpg" to validJpeg1, "images/r1.jpg" to validJpeg2),
                    ),
            )
        }

    @Test
    fun merge_skipsExistingWithNoOrphanFiles_andFinalizesPendingDeleteToRestore() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val streamProvider = InMemoryDocumentStreamProvider()
            val sourceLock = SnapStorageLock()
            val sourceSnapRepo = DefaultSnapRepository(sourceDb.snapDao(), sourceFiles, fixedClock, dispatcher, sourceLock)
            val jpegA = createJpegBytes(64, 64, Color.RED)
            val jpegB = createJpegBytes(64, 64, Color.GREEN)

            val snapExisting =
                (
                    sourceSnapRepo.saveSnap(
                        baseFileWriter = { it.write(jpegA) },
                        renderFileWriter = { it.write(jpegB) },
                        width = 64,
                        height = 64,
                        caption = "Existing",
                        annotations =
                            AnnotationDoc(
                                textOverlays = listOf(TextOverlayItem("o1", "Existing")),
                                strokes =
                                    listOf(
                                        SketchStroke("s1", listOf(NormalizedPoint(0.1f, 0.1f)), Color.RED, 4f, BrushType.INK_PEN),
                                    ),
                            ),
                    ) as AppResult.Success
                ).value

            val snapPendingDelete =
                (
                    sourceSnapRepo.saveSnap(
                        baseFileWriter = { it.write(jpegA) },
                        renderFileWriter = { it.write(jpegB) },
                        width = 64,
                        height = 64,
                        caption = "WasPendingDelete",
                        annotations = AnnotationDoc(),
                    ) as AppResult.Success
                ).value

            val sourceBackup =
                createBackupRepo(sourceDb, sourceFiles, FakeSettingsRepo(), streamProvider, sourceLock, dispatcher)
            val uri = "content://test/merge.zip"
            assertTrue(sourceBackup.export(BackupScope.FULL, uri) is AppResult.Success)

            // Seed target with snapExisting (active) and snapPendingDelete (soft-deleted)
            val targetLock = SnapStorageLock()
            val targetSnapRepo = DefaultSnapRepository(targetDb.snapDao(), targetFiles, fixedClock, dispatcher, targetLock)
            assertTrue(
                targetSnapRepo.saveSnap(
                    snapId = snapExisting.id,
                    baseFileWriter = { it.write(jpegA) },
                    renderFileWriter = { it.write(jpegB) },
                    width = 64,
                    height = 64,
                    caption = "Existing",
                    annotations =
                        AnnotationDoc(
                            textOverlays = listOf(TextOverlayItem("orig-o", "Original")),
                            strokes =
                                listOf(
                                    SketchStroke("orig-s", listOf(NormalizedPoint(0.2f, 0.2f)), Color.BLUE, 5f, BrushType.INK_PEN),
                                ),
                        ),
                ) is AppResult.Success,
            )
            val softDeletedTarget =
                (
                    targetSnapRepo.saveSnap(
                        snapId = snapPendingDelete.id,
                        baseFileWriter = { it.write(jpegA) },
                        renderFileWriter = { it.write(jpegB) },
                        width = 64,
                        height = 64,
                        caption = "OldSoftDeleted",
                        annotations = AnnotationDoc(),
                    ) as AppResult.Success
                ).value
            assertTrue(targetSnapRepo.markPendingDelete(softDeletedTarget.id) is AppResult.Success)

            val targetBackup =
                createBackupRepo(targetDb, targetFiles, FakeSettingsRepo(), streamProvider, targetLock, dispatcher)
            assertTrue(targetBackup.inspect(uri) is AppResult.Success)

            val confirmResult = targetBackup.confirmImport(ImportOptions(mode = ImportMode.MERGE, restoreSettings = false))
            assertTrue(confirmResult is AppResult.Success)
            assertEquals(
                ImportResult.Success(importedSnaps = 1, skippedSnaps = 1, settingsRestored = false),
                (confirmResult as AppResult.Success).value,
            )

            // Existing snap untouched (no duplicate children)
            assertEquals(1, targetDb.snapDao().countTextOverlays(snapExisting.id))
            assertEquals(1, targetDb.snapDao().countStrokes(snapExisting.id))

            // Pending-delete snap finalized and restored cleanly
            val restored = targetDb.snapDao().getSnapEntity(snapPendingDelete.id)
            assertNotNull(restored)
            assertNull(restored!!.pendingDeleteAtMillis)
            assertEquals("WasPendingDelete", restored.caption)
            assertFalse(targetFiles.resolveSnapFile(softDeletedTarget.baseFile).exists())
            assertFalse(targetFiles.resolveSnapFile(softDeletedTarget.renderFile).exists())

            // No orphan files left in snaps/ (exactly 2 snaps * 2 files = 4 files)
            assertEquals(4, targetFiles.listSnapFiles().size)
        }

    @Test
    fun merge_withMoreThan999ExistingSnapIds_succeedsWithoutSqliteParamLimitError() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val streamProvider = InMemoryDocumentStreamProvider()
            val jpeg = createJpegBytes(32, 32, Color.MAGENTA)

            // Insert 1050 existing snap rows directly via DAO (no image files needed for existing rows)
            val existingRows =
                (1..1050).map { i ->
                    SnapEntity(
                        id = UUID.randomUUID().toString(),
                        baseFile = "existing_base_$i.jpg",
                        renderFile = "existing_render_$i.jpg",
                        createdAtMillis = i.toLong(),
                        updatedAtMillis = i.toLong(),
                        galleryUri = null,
                        width = 32,
                        height = 32,
                        caption = "Snap $i",
                        pendingDeleteAtMillis = null,
                    )
                }
            targetDb.snapDao().insertSnapsAbort(existingRows)

            // Build a 1-snap backup with a brand-new ID
            val newId = UUID.randomUUID().toString()
            val backupBytes =
                buildFullZip(
                    snapCount = 1,
                    snapsJson =
                        encodeSnaps(
                            listOf(
                                BackupSnapDto(
                                    id = newId,
                                    createdAtMillis = 2000L,
                                    updatedAtMillis = 2000L,
                                    width = 32,
                                    height = 32,
                                    caption = "ImportedOver1000",
                                    base = BackupImageRefDto("images/b.jpg", sha256Hex(jpeg), jpeg.size.toLong()),
                                    render = BackupImageRefDto("images/r.jpg", sha256Hex(jpeg), jpeg.size.toLong()),
                                ),
                            ),
                        ),
                    images = mapOf("images/b.jpg" to jpeg, "images/r.jpg" to jpeg),
                )
            val uri = "content://test/merge-1050.zip"
            streamProvider.files[uri] = backupBytes

            val repo = createBackupRepo(targetDb, targetFiles, FakeSettingsRepo(), streamProvider, SnapStorageLock(), dispatcher)
            val preview = (repo.inspect(uri) as AppResult.Success).value
            assertEquals(1050, preview.existingSnapCount)
            assertEquals(0, preview.duplicateCount)

            val result = (repo.confirmImport(ImportOptions(mode = ImportMode.MERGE)) as AppResult.Success).value
            assertEquals(ImportResult.Success(1, 0, true), result)
            assertEquals(1051, targetDb.snapDao().getAllSnapIds().size)
        }

    @Test
    fun replaceAll_replacesSnapsDeletesOldFilesAndLeavesDraftsUntouched() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val streamProvider = InMemoryDocumentStreamProvider()
            val jpeg = createJpegBytes(48, 48, Color.YELLOW)

            // Seed target with an old snap and a draft
            val targetLock = SnapStorageLock()
            val targetSnapRepo = DefaultSnapRepository(targetDb.snapDao(), targetFiles, fixedClock, dispatcher, targetLock)
            val oldSnap =
                (
                    targetSnapRepo.saveSnap(
                        baseFileWriter = { it.write(jpeg) },
                        renderFileWriter = { it.write(jpeg) },
                        width = 48,
                        height = 48,
                        caption = "OldSnap",
                        annotations = AnnotationDoc(),
                    ) as AppResult.Success
                ).value
            val draftId = UUID.randomUUID().toString()
            targetDb.draftDao().upsertDraft(
                DraftEntity(
                    id = draftId,
                    snapId = null,
                    baseFile = "draft_base.jpg",
                    createdAtMillis = 500L,
                    updatedAtMillis = 500L,
                    width = 48,
                    height = 48,
                ),
            )

            // Create a 1-snap backup
            val importedId = UUID.randomUUID().toString()
            val uri = "content://test/replace.zip"
            streamProvider.files[uri] =
                buildFullZip(
                    snapCount = 1,
                    snapsJson =
                        encodeSnaps(
                            listOf(
                                BackupSnapDto(
                                    id = importedId,
                                    createdAtMillis = 2000L,
                                    updatedAtMillis = 2000L,
                                    width = 48,
                                    height = 48,
                                    caption = "Replacement",
                                    base = BackupImageRefDto("images/b.jpg", sha256Hex(jpeg), jpeg.size.toLong()),
                                    render = BackupImageRefDto("images/r.jpg", sha256Hex(jpeg), jpeg.size.toLong()),
                                ),
                            ),
                        ),
                    images = mapOf("images/b.jpg" to jpeg, "images/r.jpg" to jpeg),
                )

            val repo = createBackupRepo(targetDb, targetFiles, FakeSettingsRepo(), streamProvider, targetLock, dispatcher)
            assertTrue(repo.inspect(uri) is AppResult.Success)
            val result = (repo.confirmImport(ImportOptions(mode = ImportMode.REPLACE_ALL)) as AppResult.Success).value
            assertEquals(ImportResult.Success(1, 0, true), result)

            assertEquals(listOf(importedId), targetDb.snapDao().getAllSnapIds())
            assertFalse(targetFiles.resolveSnapFile(oldSnap.baseFile).exists())
            assertFalse(targetFiles.resolveSnapFile(oldSnap.renderFile).exists())
            assertEquals(2, targetFiles.listSnapFiles().size)
            assertNotNull("Drafts must not be touched by Replace All", targetDb.draftDao().getDraftEntity(draftId))
        }

    @Test
    fun rollback_onDaoTransactionFailure_preservesOriginalRowsAndFilesAndDeletesMovedInFiles() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val jpeg = createJpegBytes(48, 48, Color.GREEN)

            for (mode in listOf(ImportMode.MERGE, ImportMode.REPLACE_ALL)) {
                val db = Room.inMemoryDatabaseBuilder(context, SnapNoteDatabase::class.java).allowMainThreadQueries().build()
                try {
                    val files = DefaultSnapFileStore(tempFolder.newFolder("rollback_${mode.name}"))
                    val lock = SnapStorageLock()
                    val snapRepo = DefaultSnapRepository(db.snapDao(), files, fixedClock, dispatcher, lock)
                    val existing =
                        (
                            snapRepo.saveSnap(
                                baseFileWriter = { it.write(jpeg) },
                                renderFileWriter = { it.write(jpeg) },
                                width = 48,
                                height = 48,
                                caption = "KeepMe",
                                annotations = AnnotationDoc(),
                            ) as AppResult.Success
                        ).value
                    val filesBefore = files.listSnapFiles()

                    val failingDao = FailingImportSnapDao(db.snapDao())
                    val streamProvider = InMemoryDocumentStreamProvider()
                    val uri = "content://test/rollback_${mode.name}.zip"
                    streamProvider.files[uri] =
                        buildFullZip(
                            snapCount = 1,
                            snapsJson =
                                encodeSnaps(
                                    listOf(
                                        BackupSnapDto(
                                            id = UUID.randomUUID().toString(),
                                            createdAtMillis = 2000L,
                                            updatedAtMillis = 2000L,
                                            width = 48,
                                            height = 48,
                                            caption = "ShouldRollback",
                                            base = BackupImageRefDto("images/b.jpg", sha256Hex(jpeg), jpeg.size.toLong()),
                                            render = BackupImageRefDto("images/r.jpg", sha256Hex(jpeg), jpeg.size.toLong()),
                                        ),
                                    ),
                                ),
                            images = mapOf("images/b.jpg" to jpeg, "images/r.jpg" to jpeg),
                        )

                    val repo =
                        DefaultBackupRepository(
                            settingsRepository = FakeSettingsRepo(),
                            snapDao = failingDao,
                            fileStore = files,
                            bitmapDecoder = DefaultBoundedBitmapDecoder(context, dispatcher),
                            storageLock = lock,
                            documentStreamProvider = streamProvider,
                            archiveWriter = BackupArchiveWriter(),
                            archiveReader = BackupArchiveReader(),
                            clock = fixedClock,
                            ioDispatcher = dispatcher,
                        )

                    assertTrue(repo.inspect(uri) is AppResult.Success)
                    val confirmResult = repo.confirmImport(ImportOptions(mode = mode))
                    assertTrue("Expected error for $mode", confirmResult is AppResult.Error)

                    assertEquals(listOf(existing.id), db.snapDao().getAllSnapIds())
                    assertEquals(filesBefore, files.listSnapFiles())
                    assertStagingEmpty(files)
                } finally {
                    db.close()
                }
            }
        }

    @Test
    fun settingsFailureAfterCommit_returnsPartialSettingsFailedAndKeepsCommittedSnaps() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val streamProvider = InMemoryDocumentStreamProvider()
            val jpeg = createJpegBytes(48, 48, Color.RED)
            val snapId = UUID.randomUUID().toString()
            val uri = "content://test/partial-settings.zip"
            streamProvider.files[uri] =
                buildFullZip(
                    snapCount = 1,
                    snapsJson =
                        encodeSnaps(
                            listOf(
                                BackupSnapDto(
                                    id = snapId,
                                    createdAtMillis = 2000L,
                                    updatedAtMillis = 2000L,
                                    width = 48,
                                    height = 48,
                                    caption = "CommittedSnap",
                                    base = BackupImageRefDto("images/b.jpg", sha256Hex(jpeg), jpeg.size.toLong()),
                                    render = BackupImageRefDto("images/r.jpg", sha256Hex(jpeg), jpeg.size.toLong()),
                                ),
                            ),
                        ),
                    images = mapOf("images/b.jpg" to jpeg, "images/r.jpg" to jpeg),
                )

            val failingSettings = FakeSettingsRepo(failApplyPatch = true)
            val repo = createBackupRepo(targetDb, targetFiles, failingSettings, streamProvider, SnapStorageLock(), dispatcher)
            assertTrue(repo.inspect(uri) is AppResult.Success)

            val result = repo.confirmImport(ImportOptions(mode = ImportMode.MERGE, restoreSettings = true))
            assertTrue(result is AppResult.Success)
            assertEquals(
                ImportResult.PartialSettingsFailed(importedSnaps = 1, skippedSnaps = 0),
                (result as AppResult.Success).value,
            )
            assertEquals(listOf(snapId), targetDb.snapDao().getAllSnapIds())
        }

    @Test
    fun fullExport_missingRenderFile_returnsErrorAndDeletesDocument() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val sourceLock = SnapStorageLock()
            val snapRepo = DefaultSnapRepository(sourceDb.snapDao(), sourceFiles, fixedClock, dispatcher, sourceLock)
            val jpeg = createJpegBytes(48, 48, Color.BLUE)
            val saved =
                (
                    snapRepo.saveSnap(
                        baseFileWriter = { it.write(jpeg) },
                        renderFileWriter = { it.write(jpeg) },
                        width = 48,
                        height = 48,
                        caption = "MissingRender",
                        annotations = AnnotationDoc(),
                    ) as AppResult.Success
                ).value

            // Delete the render file from disk to simulate corruption/missing file
            assertTrue(sourceFiles.deleteSnapFile(saved.renderFile))

            val streamProvider = InMemoryDocumentStreamProvider()
            val backupRepo =
                createBackupRepo(sourceDb, sourceFiles, FakeSettingsRepo(), streamProvider, sourceLock, dispatcher)

            val uri = "content://test/missing-render.zip"
            val result = backupRepo.export(BackupScope.FULL, uri)
            assertTrue(result is AppResult.Error)
            assertEquals(listOf(uri), streamProvider.deletedUris)
        }

    @Test
    fun concurrency_snapRepositoryClearAllWaitsWhileBackupHoldsSnapStorageLock() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val sharedLock = SnapStorageLock()
            val gate = CompletableDeferred<Unit>()
            val gatedSettings = FakeSettingsRepo(snapshotGate = gate)
            val streamProvider = InMemoryDocumentStreamProvider()

            val snapRepo = DefaultSnapRepository(sourceDb.snapDao(), sourceFiles, fixedClock, dispatcher, sharedLock)
            val jpeg = createJpegBytes(32, 32, Color.RED)
            assertTrue(
                snapRepo.saveSnap(
                    baseFileWriter = { it.write(jpeg) },
                    renderFileWriter = { it.write(jpeg) },
                    width = 32,
                    height = 32,
                    caption = "Protected",
                    annotations = AnnotationDoc(),
                ) is AppResult.Success,
            )

            val backupRepo =
                createBackupRepo(sourceDb, sourceFiles, gatedSettings, streamProvider, sharedLock, dispatcher)

            val exportJob = async { backupRepo.export(BackupScope.FULL, "content://test/lock.zip") }
            runCurrent()

            // Launch clearAllSnaps while export holds SnapStorageLock
            val clearJob = async { snapRepo.clearAllSnaps() }
            runCurrent()

            // Clear must NOT have run yet because backup holds SnapStorageLock
            assertFalse("clearAllSnaps must wait for SnapStorageLock", clearJob.isCompleted)
            assertEquals(1, sourceDb.snapDao().getAllSnapIds().size)

            gate.complete(Unit)
            advanceUntilIdle()

            val exportResult = exportJob.await()
            assertTrue(exportResult is AppResult.Success)
            assertEquals(1, (exportResult as AppResult.Success).value.snapCount)
            assertTrue(clearJob.await() is AppResult.Success)
            assertEquals(0, sourceDb.snapDao().getAllSnapIds().size)
        }

    @Test
    fun previewCounts_excludePendingDeleteSnaps_andMergeImportsThem() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val streamProvider = InMemoryDocumentStreamProvider()
            val jpeg = createJpegBytes(48, 48, Color.RED)
            val snapId = UUID.randomUUID().toString()

            val targetLock = SnapStorageLock()
            val targetSnapRepo = DefaultSnapRepository(targetDb.snapDao(), targetFiles, fixedClock, dispatcher, targetLock)
            assertTrue(
                targetSnapRepo.saveSnap(
                    snapId = snapId,
                    baseFileWriter = { it.write(jpeg) },
                    renderFileWriter = { it.write(jpeg) },
                    width = 48,
                    height = 48,
                    caption = "SoftDeleted",
                    annotations = AnnotationDoc(),
                ) is AppResult.Success,
            )
            assertTrue(targetSnapRepo.markPendingDelete(snapId) is AppResult.Success)

            val uri = "content://test/pending-delete-preview.zip"
            streamProvider.files[uri] =
                buildFullZip(
                    snapCount = 1,
                    snapsJson =
                        encodeSnaps(
                            listOf(
                                BackupSnapDto(
                                    id = snapId,
                                    createdAtMillis = 2000L,
                                    updatedAtMillis = 2000L,
                                    width = 48,
                                    height = 48,
                                    caption = "RestoredFromBackup",
                                    base = BackupImageRefDto("images/b.jpg", sha256Hex(jpeg), jpeg.size.toLong()),
                                    render = BackupImageRefDto("images/r.jpg", sha256Hex(jpeg), jpeg.size.toLong()),
                                ),
                            ),
                        ),
                    images = mapOf("images/b.jpg" to jpeg, "images/r.jpg" to jpeg),
                )

            val repo = createBackupRepo(targetDb, targetFiles, FakeSettingsRepo(), streamProvider, targetLock, dispatcher)
            val preview = (repo.inspect(uri) as AppResult.Success).value
            assertEquals(0, preview.existingSnapCount)
            assertEquals(0, preview.duplicateCount)

            val importResult = (repo.confirmImport(ImportOptions(mode = ImportMode.MERGE)) as AppResult.Success).value
            assertEquals(ImportResult.Success(importedSnaps = 1, skippedSnaps = 0, settingsRestored = true), importResult)
            val restored = targetDb.snapDao().getSnapEntity(snapId)
            assertNotNull(restored)
            assertNull(restored!!.pendingDeleteAtMillis)
            assertEquals("RestoredFromBackup", restored.caption)
        }

    @Test
    fun cancelDuringApplyTransaction_keepsCommittedRowsAndMovedFilesConsistent() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val streamProvider = InMemoryDocumentStreamProvider()
            val jpeg = createJpegBytes(48, 48, Color.BLUE)
            val snapId = UUID.randomUUID().toString()
            val uri = "content://test/cancel-during-tx.zip"
            streamProvider.files[uri] =
                buildFullZip(
                    snapCount = 1,
                    snapsJson =
                        encodeSnaps(
                            listOf(
                                BackupSnapDto(
                                    id = snapId,
                                    createdAtMillis = 2000L,
                                    updatedAtMillis = 2000L,
                                    width = 48,
                                    height = 48,
                                    caption = "CommittedOnCancel",
                                    base = BackupImageRefDto("images/b.jpg", sha256Hex(jpeg), jpeg.size.toLong()),
                                    render = BackupImageRefDto("images/r.jpg", sha256Hex(jpeg), jpeg.size.toLong()),
                                ),
                            ),
                        ),
                    images = mapOf("images/b.jpg" to jpeg, "images/r.jpg" to jpeg),
                )

            var jobToCancel: kotlinx.coroutines.Job? = null
            val cancellingDao =
                object : SnapDao by targetDb.snapDao() {
                    override suspend fun insertImportedSnaps(rows: List<ImportedSnapRows>) {
                        targetDb.snapDao().insertImportedSnaps(rows)
                        jobToCancel?.cancel()
                    }
                }

            val repo =
                DefaultBackupRepository(
                    settingsRepository = FakeSettingsRepo(),
                    snapDao = cancellingDao,
                    fileStore = targetFiles,
                    bitmapDecoder = DefaultBoundedBitmapDecoder(context, dispatcher),
                    storageLock = SnapStorageLock(),
                    documentStreamProvider = streamProvider,
                    archiveWriter = BackupArchiveWriter(),
                    archiveReader = BackupArchiveReader(),
                    clock = fixedClock,
                    ioDispatcher = dispatcher,
                )

            assertTrue(repo.inspect(uri) is AppResult.Success)
            val confirmJob = async { repo.confirmImport(ImportOptions(mode = ImportMode.MERGE)) }
            jobToCancel = confirmJob
            advanceUntilIdle()
            runCatching { confirmJob.await() }

            val entity = targetDb.snapDao().getSnapEntity(snapId)
            assertNotNull("Committed row must remain present", entity)
            assertTrue("Base file must remain present with committed row", targetFiles.resolveSnapFile(entity!!.baseFile).isFile)
            assertTrue("Render file must remain present with committed row", targetFiles.resolveSnapFile(entity.renderFile).isFile)
        }

    private suspend fun assertInspectRejected(
        dispatcher: CoroutineDispatcher,
        zip: ByteArray,
    ) {
        val db = Room.inMemoryDatabaseBuilder(context, SnapNoteDatabase::class.java).allowMainThreadQueries().build()
        try {
            val files = DefaultSnapFileStore(tempFolder.newFolder("reject_${UUID.randomUUID()}"))
            val streamProvider = InMemoryDocumentStreamProvider()
            val uri = "content://test/invalid.zip"
            streamProvider.files[uri] = zip

            val repo = createBackupRepo(db, files, FakeSettingsRepo(), streamProvider, SnapStorageLock(), dispatcher)
            val result = repo.inspect(uri)
            assertTrue("Expected inspect rejection, got $result", result is AppResult.Error)
            assertEquals(BackupOperation.Idle, repo.operation.value)
            assertTrue("DB must remain unchanged", db.snapDao().getAllSnapIds().isEmpty())
            assertTrue("snaps/ must remain unchanged", files.listSnapFiles().isEmpty())
            assertStagingEmpty(files)
        } finally {
            db.close()
        }
    }

    private fun assertStagingEmpty(files: DefaultSnapFileStore) {
        assertEquals("Staging directory should be empty", 0, files.purgeImportStaging())
    }

    private fun createBackupRepo(
        db: SnapNoteDatabase,
        fileStore: DefaultSnapFileStore,
        settingsRepo: SettingsRepository,
        streamProvider: DocumentStreamProvider,
        storageLock: SnapStorageLock,
        dispatcher: CoroutineDispatcher,
    ): DefaultBackupRepository =
        DefaultBackupRepository(
            settingsRepository = settingsRepo,
            snapDao = db.snapDao(),
            fileStore = fileStore,
            bitmapDecoder = DefaultBoundedBitmapDecoder(context, dispatcher),
            storageLock = storageLock,
            documentStreamProvider = streamProvider,
            archiveWriter = BackupArchiveWriter(),
            archiveReader = BackupArchiveReader(),
            clock = fixedClock,
            ioDispatcher = dispatcher,
        )

    private fun encodeSnaps(snaps: List<BackupSnapDto>): String =
        BackupJson.encodeToString(kotlinx.serialization.builtins.ListSerializer(BackupSnapDto.serializer()), snaps)

    private fun buildFullZip(
        snapCount: Int,
        snapsJson: String,
        images: Map<String, ByteArray>,
    ): ByteArray =
        ByteArrayOutputStream()
            .also { out ->
                ZipOutputStream(out).use { zos ->
                    val manifest =
                        """{"formatVersion":1,"scope":"FULL","appVersionName":"0.2.0","createdAtMillis":1000,"snapCount":$snapCount}"""
                    zos.putNextEntry(ZipEntry("manifest.json"))
                    zos.write(manifest.toByteArray(Charsets.UTF_8))
                    zos.closeEntry()

                    zos.putNextEntry(ZipEntry("settings.json"))
                    zos.write("{}".toByteArray(Charsets.UTF_8))
                    zos.closeEntry()

                    zos.putNextEntry(ZipEntry("snaps.json"))
                    zos.write(snapsJson.toByteArray(Charsets.UTF_8))
                    zos.closeEntry()

                    images.forEach { (name, bytes) ->
                        zos.putNextEntry(ZipEntry(name))
                        zos.write(bytes)
                        zos.closeEntry()
                    }
                }
            }.toByteArray()

    private fun createJpegBytes(
        width: Int,
        height: Int,
        color: Int,
    ): ByteArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(color)
        return try {
            ByteArrayOutputStream()
                .also { out ->
                    assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out))
                }.toByteArray()
        } finally {
            bitmap.recycle()
        }
    }

    private fun createPngBytes(
        width: Int,
        height: Int,
    ): ByteArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.WHITE)
        return try {
            ByteArrayOutputStream()
                .also { out ->
                    assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out))
                }.toByteArray()
        } finally {
            bitmap.recycle()
        }
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private class FailingImportSnapDao(
        private val delegate: SnapDao,
    ) : SnapDao by delegate {
        override suspend fun insertImportedSnaps(rows: List<ImportedSnapRows>): Unit =
            throw IOException("Simulated transaction failure in insertImportedSnaps")

        override suspend fun replaceAllSnaps(rows: List<ImportedSnapRows>): List<String> =
            throw IOException("Simulated transaction failure in replaceAllSnaps")
    }

    private class InMemoryDocumentStreamProvider : DocumentStreamProvider {
        val files = linkedMapOf<String, ByteArray>()
        val deletedUris = mutableListOf<String>()

        override fun openOutput(uri: String): OutputStream =
            object : ByteArrayOutputStream() {
                override fun close() {
                    super.close()
                    files[uri] = toByteArray()
                }
            }

        override fun openInput(uri: String): InputStream {
            val bytes = files[uri] ?: throw IOException("Not found: $uri")
            return ByteArrayInputStream(bytes)
        }

        override fun deleteDocument(uri: String): Boolean {
            deletedUris += uri
            return files.remove(uri) != null
        }
    }

    private class FakeSettingsRepo(
        initial: SnapNoteSettings = SnapNoteSettings(),
        private val failApplyPatch: Boolean = false,
        private val snapshotGate: CompletableDeferred<Unit>? = null,
    ) : SettingsRepository {
        private val state = MutableStateFlow(initial)
        override val settings: Flow<SnapNoteSettings> = state.asStateFlow()
        val current: SnapNoteSettings
            get() = state.value

        override suspend fun updatePostCaptureBehavior(behavior: PostCaptureBehavior): AppResult<Unit> = AppResult.Success(Unit)

        override suspend fun updateAutoShowKeyboard(enabled: Boolean): AppResult<Unit> = AppResult.Success(Unit)

        override suspend fun updateDefaultTextBgStyle(style: TextBgStyle): AppResult<Unit> = AppResult.Success(Unit)

        override suspend fun updateDefaultTextFont(font: TextFontOption): AppResult<Unit> = AppResult.Success(Unit)

        override suspend fun updateDefaultTextSize(sizeSp: Float): AppResult<Unit> = AppResult.Success(Unit)

        override suspend fun updateDefaultTextColor(colorArgb: Int): AppResult<Unit> = AppResult.Success(Unit)

        override suspend fun updateDefaultBrushType(type: BrushType): AppResult<Unit> = AppResult.Success(Unit)

        override suspend fun updateDefaultBrushColor(colorArgb: Int): AppResult<Unit> = AppResult.Success(Unit)

        override suspend fun updateDefaultBrushWidth(widthDp: Float): AppResult<Unit> = AppResult.Success(Unit)

        override suspend fun updateCameraAspectRatio(ratio: CameraAspectRatio): AppResult<Unit> = AppResult.Success(Unit)

        override suspend fun updateAutoStampTimestamp(enabled: Boolean): AppResult<Unit> = AppResult.Success(Unit)

        override suspend fun updateShowCompositionGrid(enabled: Boolean): AppResult<Unit> = AppResult.Success(Unit)

        override suspend fun updateHapticFeedback(enabled: Boolean): AppResult<Unit> = AppResult.Success(Unit)

        override suspend fun updateShowWorkflowHints(enabled: Boolean): AppResult<Unit> = AppResult.Success(Unit)

        override suspend fun resetToDefaults(): AppResult<Unit> {
            state.value = SnapNoteSettings()
            return AppResult.Success(Unit)
        }

        override suspend fun applyPatch(patch: SettingsPatch): AppResult<Unit> {
            if (failApplyPatch) return AppResult.Error(IOException("Simulated DataStore write failure"))
            val cur = state.value
            state.value =
                cur.copy(
                    postCaptureBehavior = patch.postCaptureBehavior ?: cur.postCaptureBehavior,
                    autoShowKeyboardInTextMode = patch.autoShowKeyboardInTextMode ?: cur.autoShowKeyboardInTextMode,
                    defaultTextBgStyle = patch.defaultTextBgStyle ?: cur.defaultTextBgStyle,
                    defaultTextFont = patch.defaultTextFont ?: cur.defaultTextFont,
                    defaultTextSizeSp = patch.defaultTextSizeSp ?: cur.defaultTextSizeSp,
                    defaultTextColorArgb = patch.defaultTextColorArgb ?: cur.defaultTextColorArgb,
                    defaultBrushType = patch.defaultBrushType ?: cur.defaultBrushType,
                    defaultBrushColorArgb = patch.defaultBrushColorArgb ?: cur.defaultBrushColorArgb,
                    defaultBrushWidthDp = patch.defaultBrushWidthDp ?: cur.defaultBrushWidthDp,
                    cameraAspectRatio = patch.cameraAspectRatio ?: cur.cameraAspectRatio,
                    autoStampTimestamp = patch.autoStampTimestamp ?: cur.autoStampTimestamp,
                    showCompositionGrid = patch.showCompositionGrid ?: cur.showCompositionGrid,
                    hapticFeedback = patch.hapticFeedback ?: cur.hapticFeedback,
                    showWorkflowHints = patch.showWorkflowHints ?: cur.showWorkflowHints,
                )
            return AppResult.Success(Unit)
        }

        override suspend fun snapshotAsPatch(): AppResult<SettingsPatch> {
            snapshotGate?.await()
            return AppResult.Success(state.value.toPatch())
        }
    }
}
