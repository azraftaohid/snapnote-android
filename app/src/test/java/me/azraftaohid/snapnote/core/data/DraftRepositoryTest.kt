package me.azraftaohid.snapnote.core.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import me.azraftaohid.snapnote.core.common.AppResult
import me.azraftaohid.snapnote.core.common.Clock
import me.azraftaohid.snapnote.core.database.SnapNoteDatabase
import me.azraftaohid.snapnote.core.model.AnnotationDoc
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.NormalizedPoint
import me.azraftaohid.snapnote.core.model.SketchStroke
import me.azraftaohid.snapnote.core.model.Snap
import me.azraftaohid.snapnote.core.model.TextOverlayItem
import me.azraftaohid.snapnote.core.storage.DefaultSnapFileStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class DraftRepositoryTest {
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
    fun createAutosaveLoadAndDeleteDraft_roundTripsAnnotationsAndCleansFile() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val repo = DefaultDraftRepository(database.draftDao(), fileStore, fakeClock, dispatcher)

            currentTimeMillis = 1_000L
            val created =
                (
                    repo.createDraft(
                        baseFileWriter = { it.write("bounded-draft-jpeg".encodeToByteArray()) },
                        width = 1200,
                        height = 1600,
                    ) as AppResult.Success
                ).value

            assertTrue(fileStore.resolveDraftFile(created.baseFile).isFile)

            currentTimeMillis = 2_000L
            val updatedDoc =
                AnnotationDoc(
                    textOverlays = listOf(TextOverlayItem(id = "t1", text = "Autosaved")),
                    strokes =
                        listOf(
                            SketchStroke(
                                id = "s1",
                                points = listOf(NormalizedPoint(0.2f, 0.3f), NormalizedPoint(0.7f, 0.8f)),
                                colorArgb = 0xFFFF8A2B.toInt(),
                                strokeWidthDp = 5f,
                                brushType = BrushType.INK_PEN,
                            ),
                        ),
                )
            assertTrue(repo.autosaveAnnotations(created.id, updatedDoc) is AppResult.Success)

            val loaded = (repo.getDraft(created.id) as AppResult.Success).value
            assertNotNull(loaded)
            val nonNullLoaded = requireNotNull(loaded)
            val loadedOverlays = nonNullLoaded.annotations.textOverlays
            assertEquals(1_000L, nonNullLoaded.createdAtMillis)
            assertEquals(2_000L, nonNullLoaded.updatedAtMillis)
            assertEquals("Autosaved", loadedOverlays.single().text)
            assertEquals(1, nonNullLoaded.annotations.strokes.size)

            assertTrue(repo.deleteDraft(created.id) is AppResult.Success)
            assertNull((repo.getDraft(created.id) as AppResult.Success).value)
            assertFalse(fileStore.resolveDraftFile(created.baseFile).exists())
        }

    @Test
    fun sweepAbandonedDrafts_deletesOnlyOlderThan7Days_andLeavesRecentDraftsIntact() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val repo = DefaultDraftRepository(database.draftDao(), fileStore, fakeClock, dispatcher)

            val dayMillis = 24L * 60L * 60L * 1000L
            val now = 20L * dayMillis

            // 1. Draft updated 8 days ago -> MUST be deleted
            currentTimeMillis = now - 8L * dayMillis
            val abandoned =
                (
                    repo.createDraft(
                        baseFileWriter = { it.write("old-draft".encodeToByteArray()) },
                        width = 800,
                        height = 600,
                    ) as AppResult.Success
                ).value

            // 2. Draft updated 6 days ago -> MUST survive (never races with StudioKey restore)
            currentTimeMillis = now - 6L * dayMillis
            val recent =
                (
                    repo.createDraft(
                        baseFileWriter = { it.write("recent-draft".encodeToByteArray()) },
                        width = 800,
                        height = 600,
                    ) as AppResult.Success
                ).value

            // 3. Draft updated just now -> MUST survive
            currentTimeMillis = now
            val active =
                (
                    repo.createDraft(
                        baseFileWriter = { it.write("active-draft".encodeToByteArray()) },
                        width = 800,
                        height = 600,
                    ) as AppResult.Success
                ).value

            val deletedCount = (repo.sweepAbandonedDrafts() as AppResult.Success).value
            assertEquals(1, deletedCount)

            assertNull((repo.getDraft(abandoned.id) as AppResult.Success).value)
            assertFalse(fileStore.resolveDraftFile(abandoned.baseFile).exists())

            assertNotNull((repo.getDraft(recent.id) as AppResult.Success).value)
            assertTrue(fileStore.resolveDraftFile(recent.baseFile).isFile)

            assertNotNull((repo.getDraft(active.id) as AppResult.Success).value)
            assertTrue(fileStore.resolveDraftFile(active.baseFile).isFile)
        }

    @Test
    fun createDraftFromSnap_twiceForSameSnap_doesNotCollideOrStealChildRows() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val repo = DefaultDraftRepository(database.draftDao(), fileStore, fakeClock, dispatcher)

            val snapBaseFile = fileStore.newSnapFileName()
            fileStore.writeSnapFile(snapBaseFile) { it.write("snap-base".encodeToByteArray()) }
            val snap =
                Snap(
                    id = "snap-shared",
                    baseFile = snapBaseFile,
                    renderFile = fileStore.newSnapFileName(),
                    createdAtMillis = 1_000L,
                    updatedAtMillis = 1_000L,
                    width = 800,
                    height = 600,
                    caption = "Shared Snap",
                    annotations =
                        AnnotationDoc(
                            textOverlays = listOf(TextOverlayItem(id = "overlay-1", text = "Keep Both")),
                            strokes =
                                listOf(
                                    SketchStroke(
                                        id = "stroke-1",
                                        points = listOf(NormalizedPoint(0.1f, 0.2f), NormalizedPoint(0.8f, 0.9f)),
                                        colorArgb = 0xFFFF8A2B.toInt(),
                                        strokeWidthDp = 6f,
                                        brushType = BrushType.INK_PEN,
                                    ),
                                ),
                        ),
                )

            val draft1 = (repo.createDraftFromSnap(snap) as AppResult.Success).value
            val draft2 = (repo.createDraftFromSnap(snap) as AppResult.Success).value

            assertEquals(1, database.draftDao().countDraftTextOverlays(draft1.id))
            assertEquals(1, database.draftDao().countDraftStrokes(draft1.id))
            assertEquals(1, database.draftDao().countDraftTextOverlays(draft2.id))
            assertEquals(1, database.draftDao().countDraftStrokes(draft2.id))

            val loaded1 = requireNotNull((repo.getDraft(draft1.id) as AppResult.Success).value)
            val loaded2 = requireNotNull((repo.getDraft(draft2.id) as AppResult.Success).value)
            assertEquals(snap.annotations, loaded1.annotations)
            assertEquals(snap.annotations, loaded2.annotations)
        }

    @Test
    fun cancellationException_isRethrownFromCreateDraft() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val repo = DefaultDraftRepository(database.draftDao(), fileStore, fakeClock, dispatcher)

            try {
                repo.createDraft(
                    baseFileWriter = { throw CancellationException("cancelled") },
                    width = 400,
                    height = 500,
                )
                fail("Expected CancellationException to be rethrown")
            } catch (_: CancellationException) {
                // Expected
            }
        }
}
