package me.azraftaohid.snapnote.core.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import me.azraftaohid.snapnote.core.common.AppResult
import me.azraftaohid.snapnote.core.common.Clock
import me.azraftaohid.snapnote.core.database.SnapNoteDatabase
import me.azraftaohid.snapnote.core.model.AnnotationDoc
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.NormalizedPoint
import me.azraftaohid.snapnote.core.model.SketchStroke
import me.azraftaohid.snapnote.core.model.TextOverlayItem
import me.azraftaohid.snapnote.core.storage.DefaultSnapFileStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SnapRepositoryTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var database: SnapNoteDatabase
    private lateinit var fileStore: DefaultSnapFileStore
    private var currentTimeMillis: Long = 10_000L
    private val fakeClock =
        object : Clock {
            override fun nowMillis(): Long = currentTimeMillis
        }

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database =
            Room
                .inMemoryDatabaseBuilder(context, SnapNoteDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        fileStore = DefaultSnapFileStore(tempFolder.root)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun resave_preservesCreatedAtMillis_listPosition_andDeletesSupersededRenderFile() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val repo = DefaultSnapRepository(database.snapDao(), fileStore, fakeClock, dispatcher)

            currentTimeMillis = 1_000L
            val firstResult =
                repo.saveSnap(
                    baseFileWriter = { it.write("base-1".encodeToByteArray()) },
                    renderFileWriter = { it.write("render-1a".encodeToByteArray()) },
                    width = 800,
                    height = 600,
                    caption = "First",
                    annotations = AnnotationDoc(),
                )
            val first = (firstResult as AppResult.Success).value

            currentTimeMillis = 2_000L
            val secondResult =
                repo.saveSnap(
                    baseFileWriter = { it.write("base-2".encodeToByteArray()) },
                    renderFileWriter = { it.write("render-2".encodeToByteArray()) },
                    width = 800,
                    height = 600,
                    caption = "Second",
                    annotations = AnnotationDoc(),
                )
            val second = (secondResult as AppResult.Success).value

            // Re-edit the older snap at a later timestamp
            currentTimeMillis = 5_000L
            val resavedResult =
                repo.saveSnap(
                    snapId = first.id,
                    renderFileWriter = { it.write("render-1b".encodeToByteArray()) },
                    width = 800,
                    height = 600,
                    caption = "First Edited",
                    annotations =
                        AnnotationDoc(
                            textOverlays =
                                listOf(
                                    TextOverlayItem(id = "t1", text = "Edited"),
                                ),
                        ),
                )
            val resaved = (resavedResult as AppResult.Success).value

            assertEquals(1_000L, resaved.createdAtMillis)
            assertEquals(5_000L, resaved.updatedAtMillis)
            assertEquals(first.baseFile, resaved.baseFile)
            assertNotEquals(first.renderFile, resaved.renderFile)
            assertFalse(
                "Superseded render file must be deleted",
                fileStore.resolveSnapFile(first.renderFile).exists(),
            )
            assertTrue(fileStore.resolveSnapFile(resaved.renderFile).isFile)

            // List order must remain newest createdAtMillis first (second before first)
            val list = repo.snaps.first()
            assertEquals(listOf(second.id, first.id), list.map { it.id })
        }

    @Test
    fun saveNewSnap_withoutBaseFile_failsWithError() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val repo = DefaultSnapRepository(database.snapDao(), fileStore, fakeClock, dispatcher)

            val result =
                repo.saveSnap(
                    baseFileWriter = null,
                    existingBaseFile = null,
                    renderFileWriter = { it.write("render-only".encodeToByteArray()) },
                    width = 400,
                    height = 500,
                    caption = "Invalid",
                    annotations = AnnotationDoc(),
                )

            assertTrue(result is AppResult.Error)
            assertTrue(fileStore.listSnapFiles().isEmpty())
        }

    @Test
    fun pendingDelete_acrossRestart_neverResurrectsSnap() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val repoBeforeRestart = DefaultSnapRepository(database.snapDao(), fileStore, fakeClock, dispatcher)

            val saved =
                (
                    repoBeforeRestart.saveSnap(
                        baseFileWriter = { it.write("base".encodeToByteArray()) },
                        renderFileWriter = { it.write("render".encodeToByteArray()) },
                        width = 400,
                        height = 500,
                        caption = "To delete",
                        annotations = AnnotationDoc(),
                    ) as AppResult.Success
                ).value

            assertTrue(repoBeforeRestart.markPendingDelete(saved.id) is AppResult.Success)
            assertTrue(repoBeforeRestart.snaps.first().isEmpty())

            // Simulate process death & restart with a fresh repository instance on the same DB + files
            val repoAfterRestart = DefaultSnapRepository(database.snapDao(), fileStore, fakeClock, dispatcher)
            assertTrue(repoAfterRestart.snaps.first().isEmpty())

            assertTrue(repoAfterRestart.runStartupMaintenance() is AppResult.Success)
            assertNull((repoAfterRestart.getSnap(saved.id) as AppResult.Success).value)
            assertFalse(fileStore.resolveSnapFile(saved.baseFile).exists())
            assertFalse(fileStore.resolveSnapFile(saved.renderFile).exists())
        }

    @Test
    fun startupMaintenance_sweepsUnreferencedSnapFiles() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val repo = DefaultSnapRepository(database.snapDao(), fileStore, fakeClock, dispatcher)

            val saved =
                (
                    repo.saveSnap(
                        baseFileWriter = { it.write("base".encodeToByteArray()) },
                        renderFileWriter = { it.write("render".encodeToByteArray()) },
                        width = 400,
                        height = 500,
                        caption = "Keep me",
                        annotations = AnnotationDoc(),
                    ) as AppResult.Success
                ).value

            val orphanName = fileStore.newSnapFileName()
            fileStore.writeSnapFile(orphanName) { it.write("orphan".encodeToByteArray()) }

            assertTrue(repo.runStartupMaintenance() is AppResult.Success)

            assertFalse(fileStore.resolveSnapFile(orphanName).exists())
            assertTrue(fileStore.resolveSnapFile(saved.baseFile).isFile)
            assertTrue(fileStore.resolveSnapFile(saved.renderFile).isFile)
        }

    @Test
    fun concurrentSaveAndDelete_endsWithConsistentDbAndFileSet() =
        runTest {
            val repo = DefaultSnapRepository(database.snapDao(), fileStore, fakeClock, Dispatchers.IO)

            val created =
                (1..6)
                    .map { idx ->
                        async(Dispatchers.Default) {
                            currentTimeMillis = 1_000L + idx
                            (
                                repo.saveSnap(
                                    baseFileWriter = { it.write("base-$idx".encodeToByteArray()) },
                                    renderFileWriter = { it.write("render-$idx".encodeToByteArray()) },
                                    width = 400,
                                    height = 500,
                                    caption = "Snap $idx",
                                    annotations =
                                        AnnotationDoc(
                                            strokes =
                                                listOf(
                                                    SketchStroke(
                                                        id = "s-$idx",
                                                        points =
                                                            listOf(
                                                                NormalizedPoint(0.1f, 0.1f),
                                                                NormalizedPoint(0.9f, 0.9f),
                                                            ),
                                                        colorArgb = 0xFFFF8A2B.toInt(),
                                                        strokeWidthDp = 6f,
                                                        brushType = BrushType.INK_PEN,
                                                    ),
                                                ),
                                        ),
                                ) as AppResult.Success
                            ).value
                        }
                    }.awaitAll()

            // Concurrently re-save even snaps and delete odd snaps
            val ops =
                created.mapIndexed { idx, snap ->
                    async(Dispatchers.Default) {
                        if (idx % 2 == 0) {
                            repo.saveSnap(
                                snapId = snap.id,
                                renderFileWriter = { it.write("render-v2-$idx".encodeToByteArray()) },
                                width = 400,
                                height = 500,
                                caption = "Updated $idx",
                                annotations = AnnotationDoc(),
                            )
                        } else {
                            repo.deleteSnapImmediately(snap.id)
                        }
                    }
                }
            ops.awaitAll()

            val remainingSnaps = repo.snaps.first()
            assertEquals(3, remainingSnaps.size)

            val expectedFiles = remainingSnaps.flatMap { listOf(it.baseFile, it.renderFile) }.toSet()
            val actualFiles = fileStore.listSnapFiles().toSet()
            assertEquals(expectedFiles, actualFiles)
            expectedFiles.forEach { fileName ->
                assertNotNull(fileStore.resolveSnapFile(fileName))
                assertTrue(fileStore.resolveSnapFile(fileName).isFile)
            }
        }

    @Test
    fun finalizePendingDelete_requiresPendingDeleteAtMillisToBeNonNull() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val repo = DefaultSnapRepository(database.snapDao(), fileStore, fakeClock, dispatcher)

            val saved =
                (
                    repo.saveSnap(
                        baseFileWriter = { it.write("base".encodeToByteArray()) },
                        renderFileWriter = { it.write("render".encodeToByteArray()) },
                        width = 400,
                        height = 500,
                        caption = "Protected Snap",
                        annotations = AnnotationDoc(),
                    ) as AppResult.Success
                ).value

            // Never marked pending -> finalize must be a no-op
            assertTrue(repo.finalizePendingDelete(saved.id) is AppResult.Success)
            assertNotNull((repo.getSnap(saved.id) as AppResult.Success).value)
            assertTrue(fileStore.resolveSnapFile(saved.baseFile).isFile)
            assertTrue(fileStore.resolveSnapFile(saved.renderFile).isFile)

            // Marked pending then undone -> finalize must STILL be a no-op
            assertTrue(repo.markPendingDelete(saved.id) is AppResult.Success)
            assertTrue(repo.undoPendingDelete(saved.id) is AppResult.Success)
            assertTrue(repo.finalizePendingDelete(saved.id) is AppResult.Success)
            assertNotNull((repo.getSnap(saved.id) as AppResult.Success).value)
            assertTrue(fileStore.resolveSnapFile(saved.baseFile).isFile)
            assertTrue(fileStore.resolveSnapFile(saved.renderFile).isFile)

            // Marked pending and NOT undone -> finalize deletes row and files
            assertTrue(repo.markPendingDelete(saved.id) is AppResult.Success)
            assertTrue(repo.finalizePendingDelete(saved.id) is AppResult.Success)
            assertNull((repo.getSnap(saved.id) as AppResult.Success).value)
            assertFalse(fileStore.resolveSnapFile(saved.baseFile).exists())
            assertFalse(fileStore.resolveSnapFile(saved.renderFile).exists())
        }

    @Test
    fun startupMaintenance_sweepsAgedTempFilesAcrossStorageDirs() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val repo = DefaultSnapRepository(database.snapDao(), fileStore, fakeClock, dispatcher)

            val now = 10_000_000L
            currentTimeMillis = now
            val agedCaptureTmp = fileStore.createTempCaptureFile().apply { writeText("stale-capture") }
            assertTrue(agedCaptureTmp.setLastModified(now - 2L * 60L * 60L * 1000L))
            val freshCaptureTmp = fileStore.createTempCaptureFile().apply { writeText("in-flight-capture") }
            assertTrue(freshCaptureTmp.setLastModified(now - 5_000L))

            assertTrue(repo.runStartupMaintenance() is AppResult.Success)

            assertFalse("Aged .tmp_capture_* file must be swept", agedCaptureTmp.exists())
            assertTrue("Fresh in-flight .tmp_capture_* file must remain", freshCaptureTmp.exists())
        }

    @Test
    fun clearAllSnaps_deletesAllRowsAndFiles() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val repo = DefaultSnapRepository(database.snapDao(), fileStore, fakeClock, dispatcher)

            repo.saveSnap(
                baseFileWriter = { it.write("b".encodeToByteArray()) },
                renderFileWriter = { it.write("r".encodeToByteArray()) },
                width = 400,
                height = 500,
                caption = "One",
                annotations = AnnotationDoc(),
            )
            assertEquals(1, repo.snaps.first().size)

            assertTrue(repo.clearAllSnaps() is AppResult.Success)
            assertTrue(repo.snaps.first().isEmpty())
            assertTrue(fileStore.listSnapFiles().isEmpty())
        }

    @Test
    fun cancellationException_isRethrownFromSaveSnap() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val repo = DefaultSnapRepository(database.snapDao(), fileStore, fakeClock, dispatcher)

            try {
                repo.saveSnap(
                    baseFileWriter = { throw CancellationException("cancelled") },
                    renderFileWriter = { it.write("r".encodeToByteArray()) },
                    width = 400,
                    height = 500,
                    caption = "Cancelled",
                    annotations = AnnotationDoc(),
                )
                fail("Expected CancellationException to be rethrown")
            } catch (_: CancellationException) {
                // Expected
            }
        }
}
