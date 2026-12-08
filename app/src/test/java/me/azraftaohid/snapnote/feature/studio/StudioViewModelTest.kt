package me.azraftaohid.snapnote.feature.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import me.azraftaohid.snapnote.core.common.AppResult
import me.azraftaohid.snapnote.core.data.DraftRepository
import me.azraftaohid.snapnote.core.data.SettingsRepository
import me.azraftaohid.snapnote.core.data.SnapRepository
import me.azraftaohid.snapnote.core.media.BoundedBitmapDecoder
import me.azraftaohid.snapnote.core.media.DecodedBitmapResult
import me.azraftaohid.snapnote.core.media.MediaStoreClient
import me.azraftaohid.snapnote.core.media.MediaStoreExporter
import me.azraftaohid.snapnote.core.model.ActiveAnnotationTool
import me.azraftaohid.snapnote.core.model.AnnotationDoc
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.CameraAspectRatio
import me.azraftaohid.snapnote.core.model.Draft
import me.azraftaohid.snapnote.core.model.NormalizedPoint
import me.azraftaohid.snapnote.core.model.PostCaptureBehavior
import me.azraftaohid.snapnote.core.model.SettingsPatch
import me.azraftaohid.snapnote.core.model.Snap
import me.azraftaohid.snapnote.core.model.SnapNoteSettings
import me.azraftaohid.snapnote.core.model.TextBgStyle
import me.azraftaohid.snapnote.core.model.TextFontOption
import me.azraftaohid.snapnote.core.model.toPatch
import me.azraftaohid.snapnote.core.rendering.AnnotationRenderer
import me.azraftaohid.snapnote.core.rendering.FontProvider
import me.azraftaohid.snapnote.core.rendering.SnapCaptionFormatter
import me.azraftaohid.snapnote.core.rendering.TimestampFormatter
import me.azraftaohid.snapnote.core.storage.DefaultSnapFileStore
import me.azraftaohid.snapnote.navigation.StudioKey
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StudioViewModelTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var appScope: CoroutineScope
    private lateinit var draftRepository: FakeStudioDraftRepository
    private lateinit var snapRepository: FakeStudioSnapRepository
    private lateinit var settingsRepository: FakeStudioSettingsRepository
    private lateinit var fileStore: DefaultSnapFileStore
    private lateinit var decoder: FakeStudioBitmapDecoder
    private lateinit var mediaStoreClient: FakeStudioMediaStoreClient
    private lateinit var mediaStoreExporter: MediaStoreExporter
    private lateinit var renderer: AnnotationRenderer
    private lateinit var timestampFormatter: TimestampFormatter
    private lateinit var snapCaptionFormatter: SnapCaptionFormatter

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        appScope = CoroutineScope(SupervisorJob() + testDispatcher)
        draftRepository = FakeStudioDraftRepository()
        settingsRepository = FakeStudioSettingsRepository()
        fileStore = DefaultSnapFileStore(tempFolder.root, File(tempFolder.root, "cache"))
        decoder = FakeStudioBitmapDecoder()
        mediaStoreClient = FakeStudioMediaStoreClient()
        mediaStoreExporter = MediaStoreExporter(mediaStoreClient, testDispatcher)
        val context = ApplicationProvider.getApplicationContext<Context>()
        renderer = AnnotationRenderer(FontProvider(context))
        timestampFormatter = TimestampFormatter(Locale.US, is24HourFormat = true, timeZone = TimeZone.getTimeZone("UTC"))
        snapCaptionFormatter = SnapCaptionFormatter(context)
        snapRepository = FakeStudioSnapRepository(fileStore)
    }

    @After
    fun tearDown() {
        appScope.cancel()
        Dispatchers.resetMain()
    }

    private fun seedDraft(
        draftId: String = "draft-${UUID.randomUUID()}",
        snapId: String? = null,
        createdAtMillis: Long = 1_700_000_000_000L,
        annotations: AnnotationDoc = AnnotationDoc(),
    ): Draft {
        val baseFile = "$draftId.jpg"
        fileStore.writeDraftFile(baseFile) { out ->
            val bmp = Bitmap.createBitmap(200, 250, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(Color.DKGRAY)
            bmp.compress(Bitmap.CompressFormat.JPEG, 90, out)
            bmp.recycle()
        }
        val draft =
            Draft(
                id = draftId,
                snapId = snapId,
                baseFile = baseFile,
                createdAtMillis = createdAtMillis,
                updatedAtMillis = createdAtMillis,
                width = 200,
                height = 250,
                annotations = annotations,
            )
        draftRepository.drafts[draftId] = draft
        return draft
    }

    private fun createViewModel(
        key: StudioKey,
        savedStateHandle: SavedStateHandle = SavedStateHandle(),
    ): StudioViewModel =
        StudioViewModel(
            key = key,
            savedStateHandle = savedStateHandle,
            draftRepository = draftRepository,
            snapRepository = snapRepository,
            settingsRepository = settingsRepository,
            snapFileStore = fileStore,
            boundedBitmapDecoder = decoder,
            mediaStoreExporter = mediaStoreExporter,
            annotationRenderer = renderer,
            timestampFormatter = timestampFormatter,
            snapCaptionFormatter = snapCaptionFormatter,
            ioDispatcher = testDispatcher,
            appScope = appScope,
        )

    @Test
    fun saveThenRetake_save1NeverMutatesCapture2_andSingleFlightBlocksReentry() =
        runTest(testDispatcher) {
            val draft1 = seedDraft(draftId = "draft-1")
            val draft2 = seedDraft(draftId = "draft-2")

            val vm1 = createViewModel(StudioKey(draftId = draft1.id))
            advanceUntilIdle()
            vm1.onUpdateActiveText("Capture One Note")
            vm1.onFinishTextEditing()

            val saveGate = CompletableDeferred<Unit>()
            snapRepository.saveGate = saveGate

            vm1.onSaveSnap()
            runCurrent()
            assertTrue(vm1.uiState.value.isSaving)

            // Re-entrant save, share, back, and retake must all be blocked while saving
            vm1.onSaveSnap()
            vm1.onShareSnap()
            vm1.onBackPressed()
            vm1.onRetakeClicked()
            runCurrent()
            assertNull(vm1.uiState.value.pendingNavigation)
            assertFalse(vm1.uiState.value.showDiscardDialog)
            assertEquals(1, snapRepository.saveInvocations)

            // Complete save #1
            saveGate.complete(Unit)
            advanceUntilIdle()
            assertFalse(vm1.uiState.value.isSaving)
            assertFalse(vm1.uiState.value.isDirty)
            assertTrue(vm1.uiState.value.savedBannerVisible)
            val snap1Id = vm1.uiState.value.savedSnapId
            assertNotNull(snap1Id)
            assertTrue("Draft 1 should be deleted after successful save", draft1.id !in draftRepository.drafts)

            // Retake pops cleanly to Camera, then capture #2 starts fresh Studio session
            vm1.onRetakeClicked()
            assertEquals(StudioNavigationEvent.POP_TO_CAMERA, vm1.uiState.value.pendingNavigation)

            val vm2 = createViewModel(StudioKey(draftId = draft2.id))
            advanceUntilIdle()
            assertNull(vm2.uiState.value.savedSnapId)
            val vm2Doc = vm2.uiState.value.doc
            assertTrue(vm2Doc.strokes.isEmpty())
            assertTrue(vm2Doc.textOverlays.all { it.text.isBlank() })

            vm2.onUpdateActiveText("Capture Two Note")
            vm2.onFinishTextEditing()
            vm2.onSaveSnap()
            advanceUntilIdle()

            val snap2Id = vm2.uiState.value.savedSnapId
            assertNotNull(snap2Id)
            assertNotEquals(snap1Id, snap2Id)
            assertEquals("Capture One Note", snapRepository.snapsById[snap1Id]?.caption)
            assertEquals("Capture Two Note", snapRepository.snapsById[snap2Id]?.caption)
        }

    @Test
    fun onStop_flushesPendingDebouncedDraftImmediately_andNewVmRestoresImageAndAnnotations() =
        runTest(testDispatcher) {
            val draft = seedDraft(draftId = "draft-restore")
            val sharedHandle = SavedStateHandle()

            val vm1 = createViewModel(StudioKey(draftId = draft.id), savedStateHandle = sharedHandle)
            advanceUntilIdle()

            vm1.onUpdateActiveText("Before Process Kill")
            vm1.onFinishTextEditing()
            vm1.onSelectTool(ActiveAnnotationTool.SKETCH)
            vm1.onAddSketchStroke(
                points = listOf(NormalizedPoint(0.2f, 0.2f), NormalizedPoint(0.8f, 0.8f)),
                canvasWidthPx = 400f,
                canvasHeightPx = 500f,
            )

            // Debounce window (400ms) has not elapsed yet -> 0 autosaves written so far
            runCurrent()
            assertEquals(0, draftRepository.autosaveCalls)

            // Rapid backgrounding (ON_STOP) flushes immediately without waiting for debounce
            vm1.onStop()
            runCurrent()
            assertEquals(1, draftRepository.autosaveCalls)
            val savedDraftAnnotations = draftRepository.drafts[draft.id]?.annotations
            assertEquals(1, savedDraftAnnotations?.textOverlays?.size)
            assertEquals(1, savedDraftAnnotations?.strokes?.size)

            // Advancing past debounce does not duplicate the already-flushed write
            advanceTimeBy(StudioViewModel.AUTOSAVE_DEBOUNCE_MS + 100L)
            runCurrent()
            assertEquals(1, draftRepository.autosaveCalls)

            // Simulate process death: brand-new ViewModel with the same SavedStateHandle
            val vm2 = createViewModel(StudioKey(draftId = draft.id), savedStateHandle = sharedHandle)
            advanceUntilIdle()

            val restoredState = vm2.uiState.value
            assertFalse(restoredState.isLoading)
            assertNotNull(restoredState.baseBitmap)
            assertEquals(ActiveAnnotationTool.SKETCH, restoredState.activeTool)
            val restoredTextOverlays = restoredState.doc.textOverlays
            assertEquals(1, restoredTextOverlays.size)
            assertEquals("Before Process Kill", restoredTextOverlays.first().text)
            assertEquals(1, restoredState.doc.strokes.size)
            assertTrue("Restored unsaved edits must remain dirty", restoredState.isDirty)
        }

    @Test
    fun unifiedUndoRedo_coversAllEdits_andCapsHistoryAt50() =
        runTest(testDispatcher) {
            val draft = seedDraft(draftId = "draft-undo")
            val vm = createViewModel(StudioKey(draftId = draft.id))
            advanceUntilIdle()

            // 1. Text commit pushes 1 snapshot
            vm.onUpdateActiveText("Alpha")
            vm.onFinishTextEditing()
            assertEquals(1, vm.uiState.value.undoStack.size)
            val committedOverlays = vm.uiState.value.doc.textOverlays
            val overlayId = committedOverlays.first().id

            // 2. Continuous drag move pushes only 1 snapshot at start
            vm.onBeginTextTransform(overlayId)
            vm.onMoveTextOverlay(overlayId, 0.05f, 0.05f)
            vm.onMoveTextOverlay(overlayId, 0.05f, 0.05f)
            vm.onMoveTextOverlay(overlayId, 0.05f, 0.05f)
            vm.onCompleteTextDrag(overlayId)
            assertEquals(2, vm.uiState.value.undoStack.size)

            // 3. Continuous pinch scale pushes only 1 snapshot at start
            vm.onBeginTextTransform(overlayId)
            vm.onScaleTextOverlay(overlayId, 1.1f)
            vm.onScaleTextOverlay(overlayId, 1.1f)
            vm.onCompleteTextDrag(overlayId)
            assertEquals(3, vm.uiState.value.undoStack.size)

            // 4. Undo reverts scale -> move -> text
            vm.onUndo()
            val afterScaleUndo = vm.uiState.value.doc.textOverlays
            assertEquals(24f, afterScaleUndo.first().fontSizeSp, 0.01f)
            vm.onUndo()
            val afterMoveUndo = vm.uiState.value.doc.textOverlays
            assertEquals(0.5f, afterMoveUndo.first().normalizedX, 0.01f)
            vm.onUndo()
            val overlaysAfterUndoAll = vm.uiState.value.doc.textOverlays
            assertTrue(overlaysAfterUndoAll.isEmpty())

            // 5. Redo restores text -> move
            vm.onRedo()
            val afterTextRedo = vm.uiState.value.doc.textOverlays
            assertEquals("Alpha", afterTextRedo.first().text)
            vm.onRedo()
            val afterMoveRedo = vm.uiState.value.doc.textOverlays
            assertTrue(afterMoveRedo.first().normalizedX > 0.6f)

            // 6. Push 65 strokes -> undo stack is strictly capped at 50
            vm.onSelectTool(ActiveAnnotationTool.SKETCH)
            repeat(65) { i ->
                val y = 0.1f + (i % 8) * 0.1f
                vm.onAddSketchStroke(
                    points = listOf(NormalizedPoint(0.1f, y), NormalizedPoint(0.9f, y)),
                    canvasWidthPx = 400f,
                    canvasHeightPx = 500f,
                )
            }
            assertEquals(StudioViewModel.MAX_UNDO_HISTORY, vm.uiState.value.undoStack.size)
            assertEquals(50, vm.uiState.value.undoStack.size)
        }

    @Test
    fun styleControlsWithoutActiveEditingText_updatePendingStyleOnly_neverMutatingLastOverlay() =
        runTest(testDispatcher) {
            val draft = seedDraft(draftId = "draft-style")
            val vm = createViewModel(StudioKey(draftId = draft.id))
            advanceUntilIdle()

            vm.onUpdateActiveText("Committed Badge")
            vm.onFinishTextEditing()
            assertNull(vm.uiState.value.activeEditingTextId)

            val initialStyleOverlays = vm.uiState.value.doc.textOverlays
            val originalBadge = initialStyleOverlays.single()

            // Change every style control while NO text overlay is in edit mode
            vm.onSelectTextColor(0xFFFF4D6D.toInt())
            vm.onSelectTextBgStyle(TextBgStyle.SOLID_BANNER)
            vm.onSelectTextFont(TextFontOption.MARKER_HAND)
            vm.onChangeTextSize(36f)
            vm.onTextSizeChangeFinished()

            // Existing committed badge MUST remain completely untouched
            val overlaysAfterStyle = vm.uiState.value.doc.textOverlays
            val afterStyleChanges = overlaysAfterStyle.single()
            assertEquals(originalBadge, afterStyleChanges)

            // Pending styles reflect the new choices and apply to the next newly added text badge
            assertEquals(0xFFFF4D6D.toInt(), vm.uiState.value.pendingTextColorArgb)
            assertEquals(TextBgStyle.SOLID_BANNER, vm.uiState.value.pendingTextBgStyle)
            assertEquals(TextFontOption.MARKER_HAND, vm.uiState.value.pendingTextFont)
            assertEquals(36f, vm.uiState.value.pendingTextSizeSp, 0.01f)

            vm.onAddNewTextAt(0.5f, 0.7f)
            val overlaysAfterAdd = vm.uiState.value.doc.textOverlays
            val newBadge = overlaysAfterAdd.last()
            assertEquals(0xFFFF4D6D.toInt(), newBadge.colorArgb)
            assertEquals(TextBgStyle.SOLID_BANNER, newBadge.bgStyle)
            assertEquals(TextFontOption.MARKER_HAND, newBadge.fontOption)
            assertEquals(36f, newBadge.fontSizeSp, 0.01f)
        }

    @Test
    fun sketchGestures_tapDrawsDot_shortArrowDropped_andBadgesIgnoreInputInSketch() =
        runTest(testDispatcher) {
            val draft = seedDraft(draftId = "draft-gestures")
            val vm = createViewModel(StudioKey(draftId = draft.id))
            advanceUntilIdle()

            vm.onUpdateActiveText("Badge")
            vm.onFinishTextEditing()
            val initialOverlays = vm.uiState.value.doc.textOverlays
            val badgeId = initialOverlays.single().id

            vm.onSelectTool(ActiveAnnotationTool.SKETCH)

            // Badges ignore focus, move, and scale while SKETCH tool is active
            vm.onFocusTextOverlay(badgeId)
            assertNull(vm.uiState.value.activeEditingTextId)
            vm.onMoveTextOverlay(badgeId, 0.2f, 0.2f)
            vm.onScaleTextOverlay(badgeId, 1.5f)
            val overlaysAfterIgnored = vm.uiState.value.doc.textOverlays
            val badgeAfterIgnored = overlaysAfterIgnored.single()
            assertEquals(0.5f, badgeAfterIgnored.normalizedX, 0.001f)
            assertEquals(24f, badgeAfterIgnored.fontSizeSp, 0.001f)

            // Single-point tap with INK_PEN adds a dot stroke
            vm.onSelectBrushType(BrushType.INK_PEN)
            vm.onAddSketchStroke(listOf(NormalizedPoint(0.5f, 0.5f)), 400f, 500f)
            val strokesAfterDot = vm.uiState.value.doc.strokes
            assertEquals(1, strokesAfterDot.size)
            assertEquals(1, strokesAfterDot.first().points.size)

            // Short arrow below minArrowLengthPx is dropped
            vm.onSelectBrushType(BrushType.ARROW_CALLOUT)
            vm.onAddSketchStroke(
                listOf(NormalizedPoint(0.5f, 0.5f), NormalizedPoint(0.505f, 0.505f)),
                400f,
                500f,
            )
            assertEquals(1, vm.uiState.value.doc.strokes.size)

            // Valid long arrow is accepted
            vm.onAddSketchStroke(
                listOf(NormalizedPoint(0.2f, 0.5f), NormalizedPoint(0.8f, 0.5f)),
                400f,
                500f,
            )
            assertEquals(2, vm.uiState.value.doc.strokes.size)
        }

    @Test
    fun backAndDiscardGuard_andSaveErrorHandling_andShareMakesZeroDbWrites() =
        runTest(testDispatcher) {
            val draft = seedDraft(draftId = "draft-back")
            val vm = createViewModel(StudioKey(draftId = draft.id))
            advanceUntilIdle()

            // Active text edit -> Back closes edit first without dialog or pop
            vm.onUpdateActiveText("Unsaved Caption")
            vm.onBackPressed()
            assertNull(vm.uiState.value.activeEditingTextId)
            assertFalse(vm.uiState.value.showDiscardDialog)
            assertNull(vm.uiState.value.pendingNavigation)

            // Share while dirty writes shared file in cacheDir/shared and makes 0 SnapRepository saves
            vm.onShareSnap()
            advanceUntilIdle()
            assertNotNull(vm.uiState.value.pendingShareRequest)
            assertEquals(0, snapRepository.saveInvocations)
            vm.onShareHandled()

            // Save failure maps to snackbar without crashing and clears isSaving
            snapRepository.shouldFailNextSave = true
            vm.onSaveSnap()
            advanceUntilIdle()
            assertFalse(vm.uiState.value.isSaving)
            assertEquals(StudioSnackbarEvent.SAVE_FAILED, vm.uiState.value.snackbarEvent)
            assertTrue(vm.uiState.value.isDirty)
            vm.onSnackbarHandled()

            // Back while dirty -> shows Discard dialog
            vm.onBackPressed()
            assertTrue(vm.uiState.value.showDiscardDialog)
            vm.onKeepEditing()
            assertFalse(vm.uiState.value.showDiscardDialog)
            assertNull(vm.uiState.value.pendingNavigation)

            // Confirm Discard deletes draft and emits POP_BACK
            vm.onBackPressed()
            vm.onConfirmDiscard()
            advanceUntilIdle()
            assertEquals(StudioNavigationEvent.POP_BACK, vm.uiState.value.pendingNavigation)
            assertTrue("Draft must be deleted on Discard", draft.id !in draftRepository.drafts)
        }

    @Test
    fun save_distinguishesGalleryExportSuccessFromInAppOnlySuccess() =
        runTest(testDispatcher) {
            val draft = seedDraft(draftId = "draft-export")
            val vm = createViewModel(StudioKey(draftId = draft.id))
            advanceUntilIdle()

            // 1. Export succeeds -> SAVED_TO_GALLERY and galleryUri recorded in Room
            vm.onUpdateActiveText("Gallery Success")
            vm.onFinishTextEditing()
            vm.onSaveSnap()
            advanceUntilIdle()

            assertTrue(vm.uiState.value.savedBannerVisible)
            assertEquals(StudioSaveConfirmation.SAVED_TO_GALLERY, vm.uiState.value.saveConfirmation)
            assertEquals(1, mediaStoreClient.insertCalls)
            val savedId = vm.uiState.value.savedSnapId!!
            assertNotNull(snapRepository.snapsById[savedId]?.galleryUri)

            // 2. Re-save when gallery export fails -> still saved in app, distinct SAVED_IN_APP_ONLY copy
            mediaStoreClient.shouldFailAllExports = true
            vm.onAddNewTextAt(0.5f, 0.7f)
            vm.onUpdateActiveText("Second Edit")
            vm.onFinishTextEditing()
            vm.onSaveSnap()
            advanceUntilIdle()

            assertTrue(vm.uiState.value.savedBannerVisible)
            assertEquals(StudioSaveConfirmation.SAVED_IN_APP_ONLY, vm.uiState.value.saveConfirmation)
            assertEquals(2, snapRepository.saveInvocations)
            assertNull(vm.uiState.value.snackbarEvent)
        }

    @Test
    fun share_makesZeroExporterCallsAndZeroRoomWrites() =
        runTest(testDispatcher) {
            val draft = seedDraft(draftId = "draft-share")
            val vm = createViewModel(StudioKey(draftId = draft.id))
            advanceUntilIdle()

            vm.onUpdateActiveText("Dirty Share Note")
            vm.onFinishTextEditing()
            advanceUntilIdle()
            val autosaveCallsBeforeShare = draftRepository.autosaveCalls

            vm.onShareSnap()
            advanceUntilIdle()

            assertEquals(0, mediaStoreClient.insertCalls)
            assertEquals(0, mediaStoreClient.openOutputStreamCalls)
            assertEquals(0, snapRepository.saveInvocations)
            assertEquals(0, snapRepository.updateGalleryUriCalls)
            assertEquals(autosaveCallsBeforeShare, draftRepository.autosaveCalls)
            val shareReq = vm.uiState.value.pendingShareRequest
            assertNotNull(shareReq)
            assertTrue(File(shareReq!!.filePath).isFile)
        }

    @Test
    fun postSaveEdit_synchronouslyAssignsNewDraftIdInSavedStateHandle_andSurvivesOnStopAndProcessDeath() =
        runTest(testDispatcher) {
            val draft = seedDraft(draftId = "draft-initial")
            val sharedHandle = SavedStateHandle()

            val vm1 = createViewModel(StudioKey(draftId = draft.id), savedStateHandle = sharedHandle)
            advanceUntilIdle()

            // Initial save deletes original draft
            vm1.onUpdateActiveText("Saved Baseline")
            vm1.onFinishTextEditing()
            vm1.onSaveSnap()
            advanceUntilIdle()
            assertTrue(draft.id !in draftRepository.drafts)
            val savedSnapId = vm1.uiState.value.savedSnapId
            assertNotNull(savedSnapId)

            // First post-save edit MUST synchronously assign & persist a new KEY_DRAFT_ID before ON_STOP
            vm1.onSelectTool(ActiveAnnotationTool.SKETCH)
            vm1.onAddSketchStroke(
                points = listOf(NormalizedPoint(0.2f, 0.2f), NormalizedPoint(0.8f, 0.8f)),
                canvasWidthPx = 400f,
                canvasHeightPx = 500f,
            )
            val newDraftId = sharedHandle.get<String>(StudioViewModel.KEY_DRAFT_ID)
            assertNotNull(newDraftId)
            assertNotEquals("New draft ID must be assigned synchronously on first post-save edit", draft.id, newDraftId)

            // Immediate ON_STOP flushes post-save edits into the newly reserved draft ID
            vm1.onStop()
            advanceUntilIdle()
            val persistedPostSaveDraft = draftRepository.drafts[newDraftId]
            assertNotNull(persistedPostSaveDraft)
            assertEquals(1, persistedPostSaveDraft!!.annotations.strokes.size)

            // Process death: brand-new ViewModel with the same SavedStateHandle restores post-save edits
            val vm2 = createViewModel(StudioKey(draftId = draft.id), savedStateHandle = sharedHandle)
            advanceUntilIdle()
            assertEquals(newDraftId, vm2.uiState.value.draftId)
            assertEquals(1, vm2.uiState.value.doc.textOverlays.size)
            assertEquals(1, vm2.uiState.value.doc.strokes.size)
            assertTrue(vm2.uiState.value.isDirty)
        }

    @Test
    fun share_reusesSavedRenderWhenTimestampUnchanged_andRerendersWhenTimestampSettingToggles() =
        runTest(testDispatcher) {
            val draft = seedDraft(draftId = "draft-stamp-share")
            val vm = createViewModel(StudioKey(draftId = draft.id))
            advanceUntilIdle()

            // Save with autoStampTimestamp = true (default)
            vm.onUpdateActiveText("Timestamped Note")
            vm.onFinishTextEditing()
            vm.onSaveSnap()
            advanceUntilIdle()
            val savedSnap = snapRepository.snapsById[vm.uiState.value.savedSnapId!!]!!
            val savedRenderPath = fileStore.resolveSnapFile(savedSnap.renderFile).path

            // Clean share with same timestamp setting reuses saved render file
            vm.onShareSnap()
            advanceUntilIdle()
            val cleanShareReq = vm.uiState.value.pendingShareRequest
            assertEquals(savedRenderPath, cleanShareReq?.filePath)
            vm.onShareHandled()

            // Toggle autoStampTimestamp -> clean share MUST render a fresh file in cacheDir/shared
            settingsRepository.updateAutoStampTimestamp(false)
            advanceUntilIdle()
            vm.onShareSnap()
            advanceUntilIdle()
            val toggledShareReq = vm.uiState.value.pendingShareRequest
            val toggledSharePath = toggledShareReq?.filePath
            assertNotNull(toggledSharePath)
            assertNotEquals("Stale saved render must not be reused after timestamp toggle", savedRenderPath, toggledSharePath)
            assertTrue(File(toggledSharePath!!).isFile)
        }

    @Test
    fun savedBanner_isClearedImmediatelyOnAnyEdit_andCleanBackDeletesUnusedDraft() =
        runTest(testDispatcher) {
            val draft = seedDraft(draftId = "draft-banner-clear")
            val vm = createViewModel(StudioKey(draftId = draft.id))
            advanceUntilIdle()

            vm.onUpdateActiveText("Saved Note")
            vm.onFinishTextEditing()
            vm.onSaveSnap()
            advanceUntilIdle()
            assertTrue(vm.uiState.value.savedBannerVisible)

            // Any subsequent edit clears savedBannerVisible immediately
            vm.onSelectTool(ActiveAnnotationTool.SKETCH)
            vm.onAddSketchStroke(
                points = listOf(NormalizedPoint(0.3f, 0.3f)),
                canvasWidthPx = 400f,
                canvasHeightPx = 500f,
            )
            assertFalse(vm.uiState.value.savedBannerVisible)

            // Clean Back on a fresh unedited draft deletes the draft and emits POP_BACK
            val unusedDraft = seedDraft(draftId = "draft-clean-back")
            val vmClean = createViewModel(StudioKey(draftId = unusedDraft.id))
            advanceUntilIdle()
            // Close initial empty text edit first, then press Back cleanly
            vmClean.onBackPressed()
            vmClean.onBackPressed()
            advanceUntilIdle()
            assertEquals(StudioNavigationEvent.POP_BACK, vmClean.uiState.value.pendingNavigation)
            assertTrue("Unused draft must be deleted on clean Back", unusedDraft.id !in draftRepository.drafts)
        }

    @Test
    fun isSharing_blocksBackAndRetake_andOnClearedDoesNotSynchronouslyRecycleBaseBitmap() =
        runTest(testDispatcher) {
            val draft = seedDraft(draftId = "draft-sharing-guard")
            val vm = createViewModel(StudioKey(draftId = draft.id))
            advanceUntilIdle()
            val baseBitmap = vm.uiState.value.baseBitmap
            assertNotNull(baseBitmap)

            // Launch share without advancing ioDispatcher yet -> isSharing is true
            vm.onShareSnap()
            assertTrue(vm.uiState.value.isSharing)

            vm.onBackPressed()
            vm.onRetakeClicked()
            assertNull(vm.uiState.value.pendingNavigation)
            assertFalse(vm.uiState.value.showDiscardDialog)

            // Complete share, then invoke onCleared via reflection -> baseBitmap is cleared from state
            // without synchronously calling baseBitmap.recycle()
            advanceUntilIdle()
            assertFalse(vm.uiState.value.isSharing)

            val onClearedMethod = StudioViewModel::class.java.getDeclaredMethod("onCleared")
            onClearedMethod.isAccessible = true
            onClearedMethod.invoke(vm)

            assertNull(vm.uiState.value.baseBitmap)
            assertFalse("onCleared must not synchronously recycle baseBitmap", baseBitmap!!.isRecycled)
            baseBitmap.recycle()
        }

    @Test
    fun localizedCaptions_formatSketchPluralsAndDefaultCaption() =
        runTest(testDispatcher) {
            val draft = seedDraft(draftId = "draft-captions")
            val vm = createViewModel(StudioKey(draftId = draft.id))
            advanceUntilIdle()

            // Empty doc -> default localized caption
            vm.onFinishTextEditing()
            vm.onSaveSnap()
            advanceUntilIdle()
            assertEquals("Captured frame", snapRepository.snapsById[vm.uiState.value.savedSnapId!!]?.caption)

            // Single sketch stroke -> singular plural form
            vm.onSelectTool(ActiveAnnotationTool.SKETCH)
            vm.onAddSketchStroke(listOf(NormalizedPoint(0.5f, 0.5f)), 400f, 500f)
            vm.onSaveSnap()
            advanceUntilIdle()
            assertEquals("Freehand sketch (1 stroke)", snapRepository.snapsById[vm.uiState.value.savedSnapId!!]?.caption)

            // Two sketch strokes -> plural form
            vm.onAddSketchStroke(listOf(NormalizedPoint(0.4f, 0.4f)), 400f, 500f)
            vm.onSaveSnap()
            advanceUntilIdle()
            assertEquals("Freehand sketch (2 strokes)", snapRepository.snapsById[vm.uiState.value.savedSnapId!!]?.caption)
        }

    @Test
    fun missingSnapDuringAutosave_reportsDraftSaveFailed_keepsEdits_andAllowsRecreatingOnSave() =
        runTest(testDispatcher) {
            val existingSnapId = "snap-removed-by-restore"
            val baseFile = fileStore.newSnapFileName()
            fileStore.writeSnapFile(baseFile) { it.write(byteArrayOf(1, 2, 3)) }
            val renderFile = fileStore.newSnapFileName()
            fileStore.writeSnapFile(renderFile) { it.write(byteArrayOf(4, 5, 6)) }
            snapRepository.snapsById[existingSnapId] =
                Snap(
                    id = existingSnapId,
                    baseFile = baseFile,
                    renderFile = renderFile,
                    createdAtMillis = 1_700_000_000_000L,
                    updatedAtMillis = 1_700_000_000_000L,
                    galleryUri = null,
                    width = 200,
                    height = 250,
                    caption = "Original",
                    annotations = AnnotationDoc(),
                )

            val vm = createViewModel(StudioKey(draftId = "draft-missing-snap", snapId = existingSnapId))
            advanceUntilIdle()

            // Simulate Replace All removing the underlying snap while Studio stays on the back stack.
            snapRepository.snapsById.remove(existingSnapId)

            vm.onAddNewTextAt(0.5f, 0.5f)
            vm.onUpdateActiveText("Important note")
            vm.onFinishTextEditing()
            advanceTimeBy(StudioViewModel.AUTOSAVE_DEBOUNCE_MS + 50L)
            advanceUntilIdle()

            assertEquals(StudioSnackbarEvent.DRAFT_SAVE_FAILED, vm.uiState.value.snackbarEvent)
            assertEquals(1, vm.uiState.value.doc.textOverlays.size)
            assertEquals(
                "Important note",
                vm.uiState.value.doc.textOverlays
                    .single()
                    .text,
            )

            // Saving in this state recreates the snap rather than silently dropping edits.
            vm.onSnackbarHandled()
            vm.onSaveSnap()
            advanceUntilIdle()

            assertEquals(null, vm.uiState.value.snackbarEvent)
            assertEquals(true, vm.uiState.value.savedBannerVisible)
            val recreated = snapRepository.snapsById[existingSnapId]
            assertEquals(
                "Important note",
                recreated
                    ?.annotations
                    ?.textOverlays
                    ?.singleOrNull()
                    ?.text,
            )
        }
}

private class FakeStudioSettingsRepository : SettingsRepository {
    private val state = MutableStateFlow(SnapNoteSettings())
    override val settings: Flow<SnapNoteSettings> = state.asStateFlow()

    override suspend fun updatePostCaptureBehavior(behavior: PostCaptureBehavior): AppResult<Unit> {
        state.update { it.copy(postCaptureBehavior = behavior) }
        return AppResult.Success(Unit)
    }

    override suspend fun updateAutoShowKeyboard(enabled: Boolean): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun updateDefaultTextBgStyle(style: TextBgStyle): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun updateDefaultTextFont(font: TextFontOption): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun updateDefaultTextSize(sizeSp: Float): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun updateDefaultTextColor(colorArgb: Int): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun updateDefaultBrushType(type: BrushType): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun updateDefaultBrushColor(colorArgb: Int): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun updateDefaultBrushWidth(widthDp: Float): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun updateCameraAspectRatio(ratio: CameraAspectRatio): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun updateAutoStampTimestamp(enabled: Boolean): AppResult<Unit> {
        state.update { it.copy(autoStampTimestamp = enabled) }
        return AppResult.Success(Unit)
    }

    override suspend fun updateShowCompositionGrid(enabled: Boolean): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun updateHapticFeedback(enabled: Boolean): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun updateShowWorkflowHints(enabled: Boolean): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun resetToDefaults(): AppResult<Unit> {
        state.value = SnapNoteSettings()
        return AppResult.Success(Unit)
    }

    override suspend fun applyPatch(patch: SettingsPatch): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun snapshotAsPatch(): AppResult<SettingsPatch> = AppResult.Success(state.value.toPatch())
}

private class FakeStudioDraftRepository : DraftRepository {
    val drafts = linkedMapOf<String, Draft>()
    var autosaveCalls: Int = 0

    override suspend fun createDraft(
        baseFileWriter: (OutputStream) -> Unit,
        width: Int,
        height: Int,
        createdAtMillis: Long?,
        snapId: String?,
        initialAnnotations: AnnotationDoc,
    ): AppResult<Draft> {
        val id = UUID.randomUUID().toString()
        val now = createdAtMillis ?: 1_700_000_000_000L
        val draft = Draft(id, snapId, "$id.jpg", now, now, width, height, initialAnnotations)
        drafts[id] = draft
        return AppResult.Success(draft)
    }

    override suspend fun createDraftFromSnap(
        snap: Snap,
        draftId: String?,
        initialAnnotations: AnnotationDoc,
    ): AppResult<Draft> {
        val id = draftId?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
        val draft = Draft(id, snap.id, "$id.jpg", snap.createdAtMillis, snap.updatedAtMillis, snap.width, snap.height, initialAnnotations)
        drafts[id] = draft
        return AppResult.Success(draft)
    }

    override suspend fun getDraft(draftId: String): AppResult<Draft?> = AppResult.Success(drafts[draftId])

    override suspend fun autosaveAnnotations(
        draftId: String,
        annotations: AnnotationDoc,
    ): AppResult<Unit> {
        autosaveCalls++
        val existing = drafts[draftId] ?: return AppResult.Success(Unit)
        drafts[draftId] = existing.copy(annotations = annotations)
        return AppResult.Success(Unit)
    }

    override suspend fun deleteDraft(draftId: String): AppResult<Unit> {
        drafts.remove(draftId)
        return AppResult.Success(Unit)
    }

    override suspend fun sweepAbandonedDrafts(maxAgeMillis: Long): AppResult<Int> = AppResult.Success(0)
}

private class FakeStudioSnapRepository(
    private val fileStore: DefaultSnapFileStore,
) : SnapRepository {
    val snapsById = linkedMapOf<String, Snap>()
    private val snapsFlow = MutableStateFlow<List<Snap>>(emptyList())
    override val snaps: Flow<List<Snap>> = snapsFlow.asStateFlow()

    var saveInvocations: Int = 0
    var updateGalleryUriCalls: Int = 0
    var saveGate: CompletableDeferred<Unit>? = null
    var shouldFailNextSave: Boolean = false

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
        saveInvocations++
        saveGate?.await()
        if (shouldFailNextSave) {
            shouldFailNextSave = false
            return AppResult.Error(IOException("Simulated disk full"))
        }
        val resolvedId = snapId ?: "snap-${UUID.randomUUID()}"
        val now = createdAtMillis ?: 1_700_000_000_000L
        val renderFileName = fileStore.newSnapFileName()
        fileStore.writeSnapFile(renderFileName, renderFileWriter)
        val snap =
            Snap(
                id = resolvedId,
                baseFile = existingBaseFile ?: "$resolvedId-base.jpg",
                renderFile = renderFileName,
                createdAtMillis = snapsById[resolvedId]?.createdAtMillis ?: now,
                updatedAtMillis = now,
                galleryUri = galleryUri ?: snapsById[resolvedId]?.galleryUri,
                width = width,
                height = height,
                caption = caption,
                annotations = annotations,
            )
        snapsById[resolvedId] = snap
        snapsFlow.value = snapsById.values.toList()
        return AppResult.Success(snap)
    }

    override suspend fun updateGalleryUri(
        snapId: String,
        galleryUri: String,
    ): AppResult<Unit> {
        updateGalleryUriCalls++
        val existing = snapsById[snapId] ?: return AppResult.Success(Unit)
        snapsById[snapId] = existing.copy(galleryUri = galleryUri)
        snapsFlow.value = snapsById.values.toList()
        return AppResult.Success(Unit)
    }

    override suspend fun markPendingDelete(snapId: String): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun undoPendingDelete(snapId: String): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun finalizePendingDelete(snapId: String): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun deleteSnapImmediately(snapId: String): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun clearAllSnaps(): AppResult<Unit> {
        snapsById.clear()
        snapsFlow.value = emptyList()
        return AppResult.Success(Unit)
    }

    override suspend fun runStartupMaintenance(): AppResult<Unit> = AppResult.Success(Unit)
}

private class FakeStudioBitmapDecoder : BoundedBitmapDecoder {
    override suspend fun decodeFile(
        file: File,
        aspectRatio: CameraAspectRatio,
        viewportAspectRatio: Float?,
        maxDimensionPx: Int,
    ): AppResult<DecodedBitmapResult> {
        val bitmap = Bitmap.createBitmap(200, 250, Bitmap.Config.ARGB_8888)
        return AppResult.Success(DecodedBitmapResult(bitmap, 200, 250, null))
    }

    override suspend fun decodeUri(
        uriString: String,
        aspectRatio: CameraAspectRatio,
        viewportAspectRatio: Float?,
        maxDimensionPx: Int,
    ): AppResult<DecodedBitmapResult> {
        val bitmap = Bitmap.createBitmap(200, 250, Bitmap.Config.ARGB_8888)
        return AppResult.Success(DecodedBitmapResult(bitmap, 200, 250, null))
    }

    override suspend fun <T> decodeFileAndWriteJpeg(
        file: File,
        aspectRatio: CameraAspectRatio,
        viewportAspectRatio: Float?,
        maxDimensionPx: Int,
        jpegQuality: Int,
        persist: suspend (Int, Int, Long?, (OutputStream) -> Unit) -> AppResult<T>,
    ): AppResult<T> = persist(200, 250, null) {}

    override suspend fun <T> decodeUriAndWriteJpeg(
        uriString: String,
        aspectRatio: CameraAspectRatio,
        viewportAspectRatio: Float?,
        maxDimensionPx: Int,
        jpegQuality: Int,
        persist: suspend (Int, Int, Long?, (OutputStream) -> Unit) -> AppResult<T>,
    ): AppResult<T> = persist(200, 250, null) {}

    override suspend fun validateJpeg(
        file: File,
        maxDimensionPx: Int,
    ): Boolean = true
}

private class FakeStudioMediaStoreClient : MediaStoreClient {
    var insertCalls: Int = 0
    var openOutputStreamCalls: Int = 0
    var shouldFailAllExports: Boolean = false
    private val uris = linkedMapOf<Uri, ByteArrayOutputStream>()

    override fun insertPendingImage(
        displayName: String,
        mimeType: String,
        relativePath: String,
    ): Uri? {
        insertCalls++
        if (shouldFailAllExports) return null
        val uri = Uri.parse("content://media/external/images/media/$insertCalls")
        uris[uri] = ByteArrayOutputStream()
        return uri
    }

    override fun openOutputStream(
        uri: Uri,
        mode: String,
    ): OutputStream? {
        openOutputStreamCalls++
        if (shouldFailAllExports) return null
        val buffer = ByteArrayOutputStream()
        uris[uri] = buffer
        return buffer
    }

    override fun markNotPending(uri: Uri): Boolean = !shouldFailAllExports && uris.containsKey(uri)

    override fun delete(uri: Uri): Int = if (uris.remove(uri) != null) 1 else 0
}
