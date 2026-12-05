package me.azraftaohid.snapnote.core.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SnapNoteDatabaseTest {
    private lateinit var database: SnapNoteDatabase
    private lateinit var snapDao: SnapDao
    private lateinit var draftDao: DraftDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database =
            Room
                .inMemoryDatabaseBuilder(context, SnapNoteDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        snapDao = database.snapDao()
        draftDao = database.draftDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun observeActiveSnaps_ordersByCreatedAtDesc_andExcludesPendingDeletes() =
        runTest {
            val oldest = sampleSnapEntity(id = "snap-1", createdAt = 1_000L)
            val middle = sampleSnapEntity(id = "snap-2", createdAt = 2_000L)
            val newest = sampleSnapEntity(id = "snap-3", createdAt = 3_000L)

            snapDao.upsertSnap(oldest)
            snapDao.upsertSnap(newest)
            snapDao.upsertSnap(middle)

            val initial = snapDao.observeActiveSnaps().first()
            assertEquals(listOf("snap-3", "snap-2", "snap-1"), initial.map { it.snap.id })

            snapDao.markPendingDelete("snap-2", deletedAtMillis = 4_000L)
            val afterPendingDelete = snapDao.observeActiveSnaps().first()
            assertEquals(listOf("snap-3", "snap-1"), afterPendingDelete.map { it.snap.id })

            snapDao.clearPendingDelete("snap-2")
            val afterUndo = snapDao.observeActiveSnaps().first()
            assertEquals(listOf("snap-3", "snap-2", "snap-1"), afterUndo.map { it.snap.id })
        }

    @Test
    fun deleteSnap_cascadesTextOverlaysAndStrokes() =
        runTest {
            val snap = sampleSnapEntity(id = "snap-cascade", createdAt = 1_000L)
            snapDao.upsertSnapWithAnnotations(
                snap = snap,
                overlays =
                    listOf(
                        TextOverlayEntity(
                            id = "ov-1",
                            snapId = snap.id,
                            orderIndex = 0,
                            text = "Hello",
                            normalizedX = 0.5f,
                            normalizedY = 0.5f,
                            colorArgb = 0xFFFFFFFF.toInt(),
                            fontSizeSp = 24f,
                            bgStyle = "TRANSLUCENT_PILL",
                            fontOption = "DISPLAY_GROTESK",
                        ),
                    ),
                strokes =
                    listOf(
                        StrokeEntity(
                            id = "st-1",
                            snapId = snap.id,
                            orderIndex = 0,
                            pointsBlob = byteArrayOf(0, 0, 0, 0, 0, 0, 0, 0),
                            colorArgb = 0xFFFF8A2B.toInt(),
                            strokeWidthDp = 6f,
                            brushType = "INK_PEN",
                        ),
                    ),
            )

            assertEquals(1, snapDao.countTextOverlays(snap.id))
            assertEquals(1, snapDao.countStrokes(snap.id))

            snapDao.deleteSnapById(snap.id)

            assertNull(snapDao.getSnapWithAnnotations(snap.id))
            assertEquals(0, snapDao.countTextOverlays(snap.id))
            assertEquals(0, snapDao.countStrokes(snap.id))
        }

    @Test
    fun deleteDraft_cascadesDraftOverlaysAndStrokes() =
        runTest {
            val draft =
                DraftEntity(
                    id = "draft-1",
                    snapId = null,
                    baseFile = "draft-base.jpg",
                    createdAtMillis = 1_000L,
                    updatedAtMillis = 2_000L,
                    width = 1080,
                    height = 1440,
                )
            draftDao.upsertDraftWithAnnotations(
                draft = draft,
                overlays =
                    listOf(
                        DraftTextOverlayEntity(
                            id = "dov-1",
                            draftId = draft.id,
                            orderIndex = 0,
                            text = "Draft note",
                            normalizedX = 0.4f,
                            normalizedY = 0.6f,
                            colorArgb = 0xFFFFFFFF.toInt(),
                            fontSizeSp = 22f,
                            bgStyle = "SOLID_BANNER",
                            fontOption = "MONO_CODE",
                        ),
                    ),
                strokes =
                    listOf(
                        DraftStrokeEntity(
                            id = "dst-1",
                            draftId = draft.id,
                            orderIndex = 0,
                            pointsBlob = byteArrayOf(0, 0, 0, 0, 0, 0, 0, 0),
                            colorArgb = 0xFFFF8A2B.toInt(),
                            strokeWidthDp = 4f,
                            brushType = "HIGHLIGHTER",
                        ),
                    ),
            )

            assertNotNull(draftDao.getDraftWithAnnotations(draft.id))
            assertEquals(1, draftDao.countDraftTextOverlays(draft.id))
            assertEquals(1, draftDao.countDraftStrokes(draft.id))

            draftDao.deleteDraftById(draft.id)

            assertNull(draftDao.getDraftWithAnnotations(draft.id))
            assertEquals(0, draftDao.countDraftTextOverlays(draft.id))
            assertEquals(0, draftDao.countDraftStrokes(draft.id))
        }

    @Test
    fun draftsOlderThan_filtersStrictlyByCutoff() =
        runTest {
            draftDao.upsertDraft(
                DraftEntity(
                    id = "old",
                    snapId = null,
                    baseFile = "old.jpg",
                    createdAtMillis = 100L,
                    updatedAtMillis = 999L,
                    width = 400,
                    height = 500,
                ),
            )
            draftDao.upsertDraft(
                DraftEntity(
                    id = "boundary",
                    snapId = null,
                    baseFile = "boundary.jpg",
                    createdAtMillis = 100L,
                    updatedAtMillis = 1_000L,
                    width = 400,
                    height = 500,
                ),
            )
            draftDao.upsertDraft(
                DraftEntity(
                    id = "recent",
                    snapId = null,
                    baseFile = "recent.jpg",
                    createdAtMillis = 100L,
                    updatedAtMillis = 5_000L,
                    width = 400,
                    height = 500,
                ),
            )

            val expired = draftDao.getDraftsOlderThan(cutoffMillis = 1_000L)
            assertEquals(listOf("old"), expired.map { it.id })
        }

    private fun sampleSnapEntity(
        id: String,
        createdAt: Long,
    ): SnapEntity =
        SnapEntity(
            id = id,
            baseFile = "$id-base.jpg",
            renderFile = "$id-render.jpg",
            createdAtMillis = createdAt,
            updatedAtMillis = createdAt,
            galleryUri = null,
            width = 1080,
            height = 1440,
            caption = "Caption $id",
            pendingDeleteAtMillis = null,
        )
}
