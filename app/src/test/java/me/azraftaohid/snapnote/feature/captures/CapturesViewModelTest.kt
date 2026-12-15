package me.azraftaohid.snapnote.feature.captures

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import me.azraftaohid.snapnote.core.common.AppResult
import me.azraftaohid.snapnote.core.data.DraftRepository
import me.azraftaohid.snapnote.core.data.SnapRepository
import me.azraftaohid.snapnote.core.model.AnnotationDoc
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.Draft
import me.azraftaohid.snapnote.core.model.NormalizedPoint
import me.azraftaohid.snapnote.core.model.SketchStroke
import me.azraftaohid.snapnote.core.model.Snap
import me.azraftaohid.snapnote.core.model.TextOverlayItem
import me.azraftaohid.snapnote.core.rendering.TimestampFormatter
import me.azraftaohid.snapnote.core.storage.DefaultSnapFileStore
import org.junit.After
import org.junit.Assert.assertEquals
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
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.CoroutineContext

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CapturesViewModelTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var appScope: CoroutineScope
    private lateinit var fileStore: DefaultSnapFileStore
    private lateinit var snapRepository: FakeCapturesSnapRepository
    private lateinit var draftRepository: FakeCapturesDraftRepository
    private lateinit var timestampFormatter: TimestampFormatter

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        appScope = CoroutineScope(SupervisorJob() + testDispatcher)
        fileStore = DefaultSnapFileStore(tempFolder.root, File(tempFolder.root, "cache"))
        snapRepository = FakeCapturesSnapRepository()
        draftRepository = FakeCapturesDraftRepository()
        timestampFormatter = TimestampFormatter(Locale.US, is24HourFormat = true, timeZone = TimeZone.getTimeZone("UTC"))
    }

    @After
    fun tearDown() {
        appScope.cancel()
        Dispatchers.resetMain()
    }

    private fun createViewModel(savedStateHandle: SavedStateHandle = SavedStateHandle()): CapturesViewModel =
        CapturesViewModel(
            snapRepository = snapRepository,
            draftRepository = draftRepository,
            snapFileStore = fileStore,
            timestampFormatter = timestampFormatter,
            ioDispatcher = testDispatcher,
            appScope = appScope,
            savedStateHandle = savedStateHandle,
        )

    private fun seedSnap(
        id: String = "snap-${UUID.randomUUID()}",
        caption: String = "Test Shot",
        writeRenderFile: Boolean = true,
        hasText: Boolean = true,
        hasSketch: Boolean = true,
    ): Snap {
        val renderName = "$id-render.jpg"
        if (writeRenderFile) {
            fileStore.writeSnapFile(renderName) { it.write(byteArrayOf(1, 2, 3)) }
        }
        val snap =
            Snap(
                id = id,
                baseFile = "$id-base.jpg",
                renderFile = renderName,
                createdAtMillis = 1_700_000_000_000L,
                updatedAtMillis = 1_700_000_000_000L,
                width = 400,
                height = 500,
                caption = caption,
                annotations =
                    AnnotationDoc(
                        textOverlays = if (hasText) listOf(TextOverlayItem(id = "t1", text = caption)) else emptyList(),
                        strokes =
                            if (!hasSketch) {
                                emptyList()
                            } else {
                                listOf(
                                    SketchStroke(
                                        id = "s1",
                                        points = listOf(NormalizedPoint(0.1f, 0.1f), NormalizedPoint(0.5f, 0.5f)),
                                        colorArgb = 0xFFFFFFFF.toInt(),
                                        strokeWidthDp = 4f,
                                        brushType = BrushType.INK_PEN,
                                    ),
                                )
                            },
                    ),
            )
        snapRepository.addSnap(snap)
        return snap
    }

    @Test
    fun selectFilter_filtersVisibleSnaps_keepsTotalCount_andPersistsToSavedState() =
        runTest(testDispatcher) {
            val both = seedSnap(id = "snap-both", hasText = true, hasSketch = true)
            val textOnly = seedSnap(id = "snap-text", hasText = true, hasSketch = false)
            val sketchOnly = seedSnap(id = "snap-sketch", hasText = false, hasSketch = true)
            val plain = seedSnap(id = "snap-plain", hasText = false, hasSketch = false)
            val handle = SavedStateHandle()
            val vm = createViewModel(handle)
            advanceUntilIdle()

            assertEquals(CapturesFilter.ALL, vm.uiState.value.selectedFilter)
            assertEquals(4, vm.uiState.value.totalVisibleCount)
            assertEquals(
                setOf(both.id, textOnly.id, sketchOnly.id, plain.id),
                vm.uiState.value.visibleSnaps
                    .map { it.id }
                    .toSet(),
            )

            vm.onSelectFilter(CapturesFilter.TEXT)
            assertEquals(CapturesFilter.TEXT, vm.uiState.value.selectedFilter)
            assertEquals("TEXT", handle.get<String>("captures_selected_filter"))
            assertEquals(
                setOf(both.id, textOnly.id),
                vm.uiState.value.visibleSnaps
                    .map { it.id }
                    .toSet(),
            )
            assertEquals(4, vm.uiState.value.totalVisibleCount)

            vm.onSelectFilter(CapturesFilter.SKETCH)
            assertEquals("SKETCH", handle.get<String>("captures_selected_filter"))
            assertEquals(
                setOf(both.id, sketchOnly.id),
                vm.uiState.value.visibleSnaps
                    .map { it.id }
                    .toSet(),
            )

            // Pending delete is excluded from both the filtered list and the total count.
            vm.onRequestDeleteSnap(sketchOnly.id)
            assertEquals(
                listOf(both.id),
                vm.uiState.value.visibleSnaps
                    .map { it.id },
            )
            assertEquals(3, vm.uiState.value.totalVisibleCount)
            vm.onUndoDelete()
            advanceUntilIdle()

            vm.onSelectFilter(CapturesFilter.ALL)
            assertEquals("ALL", handle.get<String>("captures_selected_filter"))
            assertEquals(4, vm.uiState.value.visibleSnaps.size)
        }

    @Test
    fun toggleViewMode_flipsGridAndList_andPersistsToSavedState() =
        runTest(testDispatcher) {
            val handle = SavedStateHandle()
            val vm = createViewModel(handle)
            advanceUntilIdle()

            assertEquals(CapturesViewMode.GRID, vm.uiState.value.viewMode)
            vm.onToggleViewMode()
            assertEquals(CapturesViewMode.LIST, vm.uiState.value.viewMode)
            assertEquals("LIST", handle.get<String>("captures_view_mode"))
            vm.onToggleViewMode()
            assertEquals(CapturesViewMode.GRID, vm.uiState.value.viewMode)
            assertEquals("GRID", handle.get<String>("captures_view_mode"))
        }

    @Test
    fun filterAndViewMode_restoreFromSavedState_andFallBackOnUnknownNames() =
        runTest(testDispatcher) {
            seedSnap(id = "snap-text", hasText = true, hasSketch = false)
            seedSnap(id = "snap-sketch", hasText = false, hasSketch = true)
            val restored =
                createViewModel(
                    SavedStateHandle(
                        mapOf(
                            "captures_selected_filter" to "SKETCH",
                            "captures_view_mode" to "LIST",
                        ),
                    ),
                )
            advanceUntilIdle()
            assertEquals(CapturesFilter.SKETCH, restored.uiState.value.selectedFilter)
            assertEquals(CapturesViewMode.LIST, restored.uiState.value.viewMode)
            assertEquals(
                listOf("snap-sketch"),
                restored.uiState.value.visibleSnaps
                    .map { it.id },
            )
            assertEquals(2, restored.uiState.value.totalVisibleCount)

            val corrupted =
                createViewModel(
                    SavedStateHandle(
                        mapOf(
                            "captures_selected_filter" to "BOGUS",
                            "captures_view_mode" to "MOSAIC",
                        ),
                    ),
                )
            advanceUntilIdle()
            assertEquals(CapturesFilter.ALL, corrupted.uiState.value.selectedFilter)
            assertEquals(CapturesViewMode.GRID, corrupted.uiState.value.viewMode)
        }

    @Test
    fun shareSnap_emitsShareRequestWithZeroRoomWrites_andHandlesMissingFile() =
        runTest(testDispatcher) {
            val snap = seedSnap(id = "snap-share", caption = "Golden Hour", writeRenderFile = true)
            val missingFileSnap = seedSnap(id = "snap-missing", caption = "Missing File", writeRenderFile = false)
            val vm = createViewModel()
            advanceUntilIdle()

            vm.onShareSnap(snap.id)
            advanceUntilIdle()

            val request = vm.uiState.value.pendingShareRequest
            assertNotNull(request)
            assertEquals("Golden Hour", request!!.caption)
            assertEquals(fileStore.resolveSnapFile(snap.renderFile).path, request.filePath)
            assertEquals(0, snapRepository.writeCount)
            assertEquals(0, draftRepository.writeCount)

            vm.onShareHandled()
            assertNull(vm.uiState.value.pendingShareRequest)

            vm.onShareSnap(missingFileSnap.id)
            advanceUntilIdle()
            assertEquals(CapturesSnackbarEvent.SHARE_FAILED, vm.uiState.value.snackbarEvent)
        }

    @Test
    fun softDelete_undoAndCommit_serializesPendingDeleteLifecycle() =
        runTest(testDispatcher) {
            val snap1 = seedSnap(id = "snap-1", caption = "First")
            val snap2 = seedSnap(id = "snap-2", caption = "Second")
            val vm = createViewModel()
            advanceUntilIdle()

            assertEquals(2, vm.uiState.value.visibleSnaps.size)

            // Request delete on snap1 -> hidden immediately & markPendingDelete invoked
            vm.onRequestDeleteSnap(snap1.id)
            advanceUntilIdle()
            assertEquals(listOf(snap1.id), snapRepository.markedPendingDeletes)
            assertEquals(
                listOf(snap2.id),
                vm.uiState.value.visibleSnaps
                    .map { it.id },
            )

            // Undo restores snap1
            vm.onUndoDelete()
            advanceUntilIdle()
            assertEquals(listOf(snap1.id), snapRepository.undonePendingDeletes)
            assertEquals(2, vm.uiState.value.visibleSnaps.size)

            // Request delete on snap1, then immediately request delete on snap2 -> snap1 finalizes first
            vm.onRequestDeleteSnap(snap1.id)
            vm.onRequestDeleteSnap(snap2.id)
            advanceUntilIdle()
            assertEquals(listOf(snap1.id), snapRepository.finalizedDeletes)
            assertTrue(
                vm.uiState.value.visibleSnaps
                    .isEmpty(),
            )

            // Closing screen commits snap2's pending delete
            vm.onScreenClosed()
            advanceUntilIdle()
            assertEquals(listOf(snap1.id, snap2.id), snapRepository.finalizedDeletes)
        }

    @Test
    fun openSnap_createsDraftAndDropsResultIfDeletedMidFlight() =
        runTest(testDispatcher) {
            val snap = seedSnap(id = "snap-open", caption = "Open Me")
            val vm = createViewModel()
            advanceUntilIdle()

            // Race: user deletes while open is in-flight -> draft cleaned up and Studio never opens
            val gate = CompletableDeferred<Unit>()
            draftRepository.createDraftGate = gate
            vm.onOpenSnap(snap.id)
            advanceUntilIdle()
            assertEquals(snap.id, vm.uiState.value.openingSnapId)

            vm.onRequestDeleteSnap(snap.id)
            gate.complete(Unit)
            advanceUntilIdle()

            assertNull(vm.uiState.value.pendingOpenStudio)
            assertNull(vm.uiState.value.openingSnapId)

            // Late-arrival race: delete arrives after draft is created -> draft deleted & Studio never opens
            vm.onUndoDelete()
            advanceUntilIdle()
            val lateGate = CompletableDeferred<Unit>()
            draftRepository.onBeforeReturn = {
                vm.onRequestDeleteSnap(snap.id)
                lateGate.complete(Unit)
            }
            vm.onOpenSnap(snap.id)
            advanceUntilIdle()
            lateGate.await()
            assertNull(vm.uiState.value.pendingOpenStudio)
            assertEquals(1, draftRepository.deletedDraftIds.size)
            draftRepository.onBeforeReturn = null

            // Normal open succeeds after undoing delete
            vm.onUndoDelete()
            advanceUntilIdle()
            draftRepository.createDraftGate = null
            vm.onOpenSnap(snap.id)
            advanceUntilIdle()
            val openEvent = vm.uiState.value.pendingOpenStudio
            assertNotNull(openEvent)
            assertEquals(snap.id, openEvent!!.snapId)

            vm.onOpenStudioHandled()
            assertNull(vm.uiState.value.pendingOpenStudio)
        }

    @Test
    fun openSnap_missingSnap_emitsOpenFailedSnackbar() =
        runTest(testDispatcher) {
            val vm = createViewModel()
            advanceUntilIdle()

            vm.onOpenSnap("non-existent")
            advanceUntilIdle()

            assertNull(vm.uiState.value.openingSnapId)
            assertNull(vm.uiState.value.pendingOpenStudio)
            assertEquals(CapturesSnackbarEvent.OPEN_SNAP_FAILED, vm.uiState.value.snackbarEvent)
        }

    @Test
    fun rapidDeleteUndoCommitSequence_executesInStrictFifoOrder() =
        runTest(testDispatcher) {
            val snap1 = seedSnap(id = "fifo-1", caption = "One")
            val snap2 = seedSnap(id = "fifo-2", caption = "Two")
            val vm = createViewModel()
            advanceUntilIdle()

            // Enqueue multiple commands synchronously before IO executes any of them
            vm.onRequestDeleteSnap(snap1.id)
            vm.onUndoDelete()
            vm.onRequestDeleteSnap(snap1.id)
            vm.onRequestDeleteSnap(snap2.id)
            vm.onCommitDelete()
            advanceUntilIdle()

            assertEquals(
                listOf(
                    "mark:fifo-1",
                    "undo:fifo-1",
                    "mark:fifo-1",
                    "finalize:fifo-1",
                    "mark:fifo-2",
                    "finalize:fifo-2",
                ),
                snapRepository.deleteOpLog,
            )
        }

    @Test
    fun snapsCollection_mapsFilesAndTimestampsOnIoDispatcher() =
        runTest(testDispatcher) {
            seedSnap(id = "io-map-1", caption = "Mapped Off Main")
            val ioDispatches = AtomicInteger(0)
            val trackingIoDispatcher =
                object : CoroutineDispatcher() {
                    override fun dispatch(
                        context: CoroutineContext,
                        block: Runnable,
                    ) {
                        ioDispatches.incrementAndGet()
                        testDispatcher.dispatch(context, block)
                    }
                }
            val vm =
                CapturesViewModel(
                    snapRepository = snapRepository,
                    draftRepository = draftRepository,
                    snapFileStore = fileStore,
                    timestampFormatter = timestampFormatter,
                    ioDispatcher = trackingIoDispatcher,
                    appScope = appScope,
                    savedStateHandle = SavedStateHandle(),
                )
            advanceUntilIdle()

            assertEquals(1, vm.uiState.value.snaps.size)
            assertTrue("Expected card mapping to run on ioDispatcher", ioDispatches.get() > 0)
        }

    @Test
    fun openSnap_cancelledByScreenCloseAfterDraftCreated_deletesOrphanDraft() =
        runTest(testDispatcher) {
            val snap = seedSnap(id = "snap-cancel-close", caption = "Cancel Close")
            val vm = createViewModel()
            advanceUntilIdle()

            draftRepository.onBeforeReturn = {
                vm.onScreenClosed()
            }
            vm.onOpenSnap(snap.id)
            advanceUntilIdle()
            draftRepository.onBeforeReturn = null

            assertNull(vm.uiState.value.pendingOpenStudio)
            assertNull(vm.uiState.value.openingSnapId)
            assertEquals(1, draftRepository.deletedDraftIds.size)
        }

    private class FakeCapturesSnapRepository : SnapRepository {
        private val snapsById = linkedMapOf<String, Snap>()
        private val pendingDeletedIds = mutableSetOf<String>()
        private val _snaps = MutableStateFlow<List<Snap>>(emptyList())
        override val snaps: Flow<List<Snap>> = _snaps.asStateFlow()

        var writeCount: Int = 0
        val markedPendingDeletes = mutableListOf<String>()
        val undonePendingDeletes = mutableListOf<String>()
        val finalizedDeletes = mutableListOf<String>()
        val deleteOpLog = mutableListOf<String>()

        fun addSnap(snap: Snap) {
            snapsById[snap.id] = snap
            emitActive()
        }

        private fun emitActive() {
            _snaps.value = snapsById.values.filterNot { it.id in pendingDeletedIds }
        }

        override suspend fun getSnap(snapId: String): AppResult<Snap?> = AppResult.Success(snapsById[snapId])

        override suspend fun saveSnap(
            snapId: String?,
            baseFileWriter: ((OutputStream) -> Unit)?,
            existingBaseFile: String?,
            renderFileWriter: (OutputStream) -> Unit,
            width: Int,
            height: Int,
            caption: String,
            annotations: AnnotationDoc,
            galleryUri: String?,
            createdAtMillis: Long?,
        ): AppResult<Snap> {
            writeCount++
            return AppResult.Error(IOException("Not expected in captures"))
        }

        override suspend fun updateGalleryUri(
            snapId: String,
            galleryUri: String,
        ): AppResult<Unit> {
            writeCount++
            return AppResult.Success(Unit)
        }

        override suspend fun markPendingDelete(snapId: String): AppResult<Unit> {
            deleteOpLog += "mark:$snapId"
            markedPendingDeletes += snapId
            pendingDeletedIds += snapId
            emitActive()
            return AppResult.Success(Unit)
        }

        override suspend fun undoPendingDelete(snapId: String): AppResult<Unit> {
            deleteOpLog += "undo:$snapId"
            undonePendingDeletes += snapId
            pendingDeletedIds -= snapId
            emitActive()
            return AppResult.Success(Unit)
        }

        override suspend fun finalizePendingDelete(snapId: String): AppResult<Unit> {
            deleteOpLog += "finalize:$snapId"
            finalizedDeletes += snapId
            pendingDeletedIds -= snapId
            snapsById.remove(snapId)
            emitActive()
            return AppResult.Success(Unit)
        }

        override suspend fun deleteSnapImmediately(snapId: String): AppResult<Unit> {
            snapsById.remove(snapId)
            emitActive()
            return AppResult.Success(Unit)
        }

        override suspend fun clearAllSnaps(): AppResult<Unit> {
            snapsById.clear()
            emitActive()
            return AppResult.Success(Unit)
        }

        override suspend fun runStartupMaintenance(): AppResult<Unit> = AppResult.Success(Unit)
    }

    private class FakeCapturesDraftRepository : DraftRepository {
        var writeCount: Int = 0
        var createDraftGate: CompletableDeferred<Unit>? = null
        var onBeforeReturn: (() -> Unit)? = null
        val deletedDraftIds = mutableListOf<String>()

        override suspend fun createDraft(
            baseFileWriter: (OutputStream) -> Unit,
            width: Int,
            height: Int,
            createdAtMillis: Long?,
            snapId: String?,
            initialAnnotations: AnnotationDoc,
        ): AppResult<Draft> {
            writeCount++
            return AppResult.Error(UnsupportedOperationException())
        }

        override suspend fun createDraftFromSnap(
            snap: Snap,
            draftId: String?,
            initialAnnotations: AnnotationDoc,
        ): AppResult<Draft> {
            createDraftGate?.await()
            onBeforeReturn?.invoke()
            val draft =
                Draft(
                    id = draftId ?: "draft-${UUID.randomUUID()}",
                    snapId = snap.id,
                    baseFile = snap.baseFile,
                    createdAtMillis = snap.createdAtMillis,
                    updatedAtMillis = snap.updatedAtMillis,
                    width = snap.width,
                    height = snap.height,
                    annotations = initialAnnotations,
                )
            return AppResult.Success(draft)
        }

        override suspend fun getDraft(draftId: String): AppResult<Draft?> = AppResult.Success(null)

        override suspend fun autosaveAnnotations(
            draftId: String,
            annotations: AnnotationDoc,
        ): AppResult<Unit> {
            writeCount++
            return AppResult.Success(Unit)
        }

        override suspend fun deleteDraft(draftId: String): AppResult<Unit> {
            deletedDraftIds += draftId
            return AppResult.Success(Unit)
        }

        override suspend fun sweepAbandonedDrafts(maxAgeMillis: Long): AppResult<Int> = AppResult.Success(0)
    }
}
