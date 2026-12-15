package me.azraftaohid.snapnote.feature.camera

import android.view.Surface
import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.StandardTestDispatcher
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
import me.azraftaohid.snapnote.core.model.AnnotationDoc
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.CameraAspectRatio
import me.azraftaohid.snapnote.core.model.Draft
import me.azraftaohid.snapnote.core.model.PostCaptureBehavior
import me.azraftaohid.snapnote.core.model.SettingsPatch
import me.azraftaohid.snapnote.core.model.Snap
import me.azraftaohid.snapnote.core.model.SnapNoteSettings
import me.azraftaohid.snapnote.core.model.TextBgStyle
import me.azraftaohid.snapnote.core.model.TextFontOption
import me.azraftaohid.snapnote.core.model.toPatch
import me.azraftaohid.snapnote.core.storage.DefaultSnapFileStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class CameraViewModelTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var settingsRepository: FakeCameraSettingsRepository
    private lateinit var snapRepository: FakeCameraSnapRepository
    private lateinit var draftRepository: FakeCameraDraftRepository
    private lateinit var fileStore: DefaultSnapFileStore
    private lateinit var decoder: FakeBoundedBitmapDecoder
    private lateinit var cameraController: FakeCameraSessionController

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        settingsRepository = FakeCameraSettingsRepository()
        snapRepository = FakeCameraSnapRepository()
        draftRepository = FakeCameraDraftRepository()
        fileStore = DefaultSnapFileStore(tempFolder.root)
        decoder = FakeBoundedBitmapDecoder()
        cameraController = FakeCameraSessionController().apply { writeValidJpegOnCapture = false }
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(savedStateHandle: SavedStateHandle = SavedStateHandle()): CameraViewModel =
        CameraViewModel(
            savedStateHandle = savedStateHandle,
            settingsRepository = settingsRepository,
            snapRepository = snapRepository,
            draftRepository = draftRepository,
            snapFileStore = fileStore,
            boundedBitmapDecoder = decoder,
            cameraSessionController = cameraController,
            ioDispatcher = testDispatcher,
        )

    @Test
    fun onSelectPostCaptureMode_persistsDirectSelection() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()
            advanceUntilIdle()

            viewModel.onSelectPostCaptureMode(PostCaptureBehavior.ASK_EVERY_TIME)
            advanceUntilIdle()
            assertEquals(PostCaptureBehavior.ASK_EVERY_TIME, viewModel.uiState.value.settings.postCaptureBehavior)

            viewModel.onSelectPostCaptureMode(PostCaptureBehavior.FREEHAND_SKETCH)
            advanceUntilIdle()
            assertEquals(PostCaptureBehavior.FREEHAND_SKETCH, viewModel.uiState.value.settings.postCaptureBehavior)
            assertEquals(
                listOf(PostCaptureBehavior.ASK_EVERY_TIME, PostCaptureBehavior.FREEHAND_SKETCH),
                settingsRepository.postCaptureUpdates,
            )
            assertNull(viewModel.uiState.value.snackbarEvent)
        }

    @Test
    fun onSelectPostCaptureMode_failure_emitsSettingsUpdateFailedSnackbar() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()
            advanceUntilIdle()
            settingsRepository.failPostCaptureUpdates = true

            viewModel.onSelectPostCaptureMode(PostCaptureBehavior.FREEHAND_SKETCH)
            advanceUntilIdle()

            assertEquals(CameraSnackbarEvent.SETTINGS_UPDATE_FAILED, viewModel.uiState.value.snackbarEvent)
            assertEquals(PostCaptureBehavior.INSTANT_TEXT, viewModel.uiState.value.settings.postCaptureBehavior)

            viewModel.onSnackbarHandled()
            assertNull(viewModel.uiState.value.snackbarEvent)
        }

    @Test
    fun onCyclePostCaptureMode_stillCyclesTextSketchAsk() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()
            advanceUntilIdle()

            viewModel.onCyclePostCaptureMode()
            advanceUntilIdle()
            assertEquals(PostCaptureBehavior.FREEHAND_SKETCH, viewModel.uiState.value.settings.postCaptureBehavior)
            viewModel.onCyclePostCaptureMode()
            advanceUntilIdle()
            assertEquals(PostCaptureBehavior.ASK_EVERY_TIME, viewModel.uiState.value.settings.postCaptureBehavior)
            viewModel.onCyclePostCaptureMode()
            advanceUntilIdle()
            assertEquals(PostCaptureBehavior.INSTANT_TEXT, viewModel.uiState.value.settings.postCaptureBehavior)
        }

    @Test
    fun latestSnapRenderFile_tracksNewestSnapAndClearsWhenEmpty() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()
            advanceUntilIdle()
            assertNull(viewModel.uiState.value.latestSnapRenderFile)
            assertEquals(0, viewModel.uiState.value.savedSnapCount)

            val newest = testSnap(renderFile = "${UUID.randomUUID()}.jpg", createdAtMillis = 2_000L)
            val older = testSnap(renderFile = "${UUID.randomUUID()}.jpg", createdAtMillis = 1_000L)
            // Repository contract: ordered createdAtMillis DESC.
            snapRepository.emitSnaps(listOf(newest, older))
            advanceUntilIdle()

            assertEquals(2, viewModel.uiState.value.savedSnapCount)
            assertEquals(fileStore.resolveSnapFile(newest.renderFile), viewModel.uiState.value.latestSnapRenderFile)

            // A re-save writes a new UUID render file; the thumbnail model must follow it so Coil's cache busts.
            val resaved = newest.copy(renderFile = "${UUID.randomUUID()}.jpg")
            snapRepository.emitSnaps(listOf(resaved, older))
            advanceUntilIdle()
            assertEquals(fileStore.resolveSnapFile(resaved.renderFile), viewModel.uiState.value.latestSnapRenderFile)

            snapRepository.emitSnaps(emptyList())
            advanceUntilIdle()
            assertNull(viewModel.uiState.value.latestSnapRenderFile)
            assertEquals(0, viewModel.uiState.value.savedSnapCount)
        }

    @Test
    fun latestSnapRenderFile_isNullForInvalidRelativeName() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()
            snapRepository.emitSnaps(listOf(testSnap(renderFile = "../escape.jpg", createdAtMillis = 1L)))
            advanceUntilIdle()

            assertNull(viewModel.uiState.value.latestSnapRenderFile)
            assertEquals(1, viewModel.uiState.value.savedSnapCount)
        }

    private fun testSnap(
        renderFile: String,
        createdAtMillis: Long,
    ): Snap =
        Snap(
            id = UUID.randomUUID().toString(),
            baseFile = "${UUID.randomUUID()}.jpg",
            renderFile = renderFile,
            createdAtMillis = createdAtMillis,
            updatedAtMillis = createdAtMillis,
            width = 100,
            height = 100,
            caption = "",
        )

    @Test
    fun bindFailure_transitionsToError_andRetryRecoversToBound() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()
            cameraController.shouldFailNextBind = true

            viewModel.onPermissionStateEvaluated(granted = true, shouldShowRationale = false)
            viewModel.onBindCamera()
            advanceUntilIdle()

            assertTrue(
                "Expected Error state, got ${viewModel.uiState.value.bindState}",
                viewModel.uiState.value.bindState is CameraBindState.Error,
            )
            assertFalse(viewModel.uiState.value.canCapture)

            cameraController.shouldFailNextBind = false
            viewModel.onRetryBind()
            advanceUntilIdle()

            assertEquals(CameraBindState.Bound, viewModel.uiState.value.bindState)
            assertTrue(viewModel.uiState.value.canCapture)
            assertEquals(2, cameraController.bindRequests.size)
        }

    @Test
    fun bindError_isClearedOnResumeAndRebinds() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()
            cameraController.shouldFailNextBind = true

            viewModel.onPermissionStateEvaluated(granted = true, shouldShowRationale = false)
            viewModel.onBindCamera()
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.bindState is CameraBindState.Error)

            cameraController.shouldFailNextBind = false
            viewModel.onResume(hasCameraPermission = true, shouldShowRationale = false)
            advanceUntilIdle()

            assertEquals(CameraBindState.Bound, viewModel.uiState.value.bindState)
        }

    @Test
    fun shutterAndImportMutex_blocksConcurrentImportWhileCaptureIsInFlight() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()
            viewModel.onPermissionStateEvaluated(granted = true, shouldShowRationale = false)
            viewModel.onBindCamera()
            advanceUntilIdle()

            val gate = CompletableDeferred<Unit>()
            cameraController.captureGate = gate

            viewModel.onCapturePhoto(viewportAspectRatio = 0.75f, orientation = CaptureOrientation())
            runCurrent()
            assertTrue(viewModel.uiState.value.isCapturing)
            assertEquals(1, cameraController.captureInvocations.size)

            // Concurrent shutter tap and concurrent gallery import must both be blocked by mutex
            viewModel.onCapturePhoto(viewportAspectRatio = 0.75f, orientation = CaptureOrientation())
            viewModel.onImportPhotoUri("content://media/external/images/42")
            runCurrent()
            assertEquals(1, cameraController.captureInvocations.size)
            assertEquals(0, decoder.uriDecodeCalls.size)

            // Complete capture -> temp capture file is deleted, draft is persisted, Studio navigation emitted
            gate.complete(Unit)
            advanceUntilIdle()

            assertFalse(viewModel.uiState.value.isCapturing)
            assertNotNull(viewModel.uiState.value.pendingOpenStudioDraftId)
            val tempCaptureFile = cameraController.captureInvocations.single().outputFile
            assertFalse("Raw temp capture file must be deleted after bounded draft creation", tempCaptureFile.exists())
            assertEquals(1, draftRepository.createdDrafts.size)

            // After mutex releases, import succeeds
            viewModel.onOpenStudioHandled()
            viewModel.onImportPhotoUri("content://media/external/images/42")
            advanceUntilIdle()
            assertEquals(1, decoder.uriDecodeCalls.size)
            assertNotNull(viewModel.uiState.value.pendingOpenStudioDraftId)
        }

    @Test
    fun shutterAndImportMutex_blocksConcurrentCaptureWhileImportIsInFlight() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()
            viewModel.onPermissionStateEvaluated(granted = true, shouldShowRationale = false)
            viewModel.onBindCamera()
            advanceUntilIdle()

            val importGate = CompletableDeferred<Unit>()
            decoder.importGate = importGate

            viewModel.onImportPhotoUri("content://media/external/images/99")
            runCurrent()
            assertTrue(viewModel.uiState.value.isImporting)

            // Concurrent shutter capture must be blocked while import holds the mutex
            viewModel.onCapturePhoto(viewportAspectRatio = 0.75f, orientation = CaptureOrientation())
            runCurrent()
            assertEquals(0, cameraController.captureInvocations.size)

            importGate.complete(Unit)
            advanceUntilIdle()
            assertFalse(viewModel.uiState.value.isImporting)
            assertEquals(1, draftRepository.createdDrafts.size)
            assertNotNull(viewModel.uiState.value.pendingOpenStudioDraftId)
        }

    @Test
    fun reactiveZoomState_handlesNullInitialValue_andClampsChipsAndSelection() =
        runTest(testDispatcher) {
            cameraController.rearZoomBounds = null
            val viewModel = createViewModel()
            viewModel.onPermissionStateEvaluated(granted = true, shouldShowRationale = false)
            viewModel.onBindCamera()
            advanceUntilIdle()

            // Null initial zoomState produces safe fallback with no crash
            assertNull(viewModel.uiState.value.zoomBounds)
            assertEquals(listOf(1f), viewModel.uiState.value.supportedZoomOptions)
            assertEquals(1f, viewModel.uiState.value.selectedZoomRatio, 0.001f)

            // Reactive emission with wide range enables 0.5x, 1.0x, 2.0x chips
            cameraController.emitZoomBounds(CameraZoomBounds(minZoomRatio = 0.5f, maxZoomRatio = 5f, zoomRatio = 1f))
            advanceUntilIdle()
            assertEquals(listOf(0.5f, 1f, 2f), viewModel.uiState.value.supportedZoomOptions)

            // Selecting above max clamps to maxZoomRatio
            viewModel.onSelectZoom(10f)
            advanceUntilIdle()
            assertEquals(5f, viewModel.uiState.value.selectedZoomRatio, 0.001f)

            // Narrower zoom range drops unsupported 2.0x chip and clamps active zoom
            cameraController.emitZoomBounds(CameraZoomBounds(minZoomRatio = 1f, maxZoomRatio = 1.5f, zoomRatio = 1f))
            advanceUntilIdle()
            assertEquals(listOf(1f), viewModel.uiState.value.supportedZoomOptions)
            assertEquals(1.5f, viewModel.uiState.value.selectedZoomRatio, 0.001f)
        }

    @Test
    fun importWorksWithoutCameraPermission_andPreservesExifCreatedAtMillis() =
        runTest(testDispatcher) {
            decoder.nextExifCreatedAtMillis = 1_650_000_000_000L
            val viewModel = createViewModel()
            viewModel.onPermissionStateEvaluated(granted = false, shouldShowRationale = false)
            advanceUntilIdle()

            assertFalse(viewModel.uiState.value.hasCameraPermission)
            assertFalse(viewModel.uiState.value.canCapture)

            viewModel.onImportPhotoUri("content://media/external/images/7")
            advanceUntilIdle()

            assertEquals(1, draftRepository.createdDrafts.size)
            assertEquals(1_650_000_000_000L, draftRepository.createdDrafts.single().createdAtMillis)
            assertEquals(draftRepository.createdDrafts.single().id, viewModel.uiState.value.pendingOpenStudioDraftId)
        }

    @Test
    fun captureFailure_emitsSnackbarError_withoutFallbackNavigation() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()
            viewModel.onPermissionStateEvaluated(granted = true, shouldShowRationale = false)
            viewModel.onBindCamera()
            advanceUntilIdle()

            cameraController.shouldFailNextCapture = true
            viewModel.onCapturePhoto(viewportAspectRatio = 0.75f, orientation = CaptureOrientation())
            advanceUntilIdle()

            assertNull(viewModel.uiState.value.pendingOpenStudioDraftId)
            assertEquals(CameraSnackbarEvent.CAPTURE_FAILED, viewModel.uiState.value.snackbarEvent)
            assertTrue(draftRepository.createdDrafts.isEmpty())
        }

    @Test
    fun permissionTransitions_detectPermanentDenial_andRecoverOnResume() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()
            viewModel.onPermissionStateEvaluated(granted = false, shouldShowRationale = false)
            assertEquals(CameraPermissionStatus.REQUESTABLE, viewModel.uiState.value.permissionStatus)

            viewModel.onPermissionResult(granted = false, shouldShowRationale = true)
            assertEquals(CameraPermissionStatus.REQUESTABLE, viewModel.uiState.value.permissionStatus)

            viewModel.onPermissionResult(granted = false, shouldShowRationale = false)
            assertEquals(CameraPermissionStatus.PERMANENTLY_DENIED, viewModel.uiState.value.permissionStatus)

            viewModel.onResume(hasCameraPermission = true, shouldShowRationale = false)
            assertEquals(CameraPermissionStatus.GRANTED, viewModel.uiState.value.permissionStatus)
        }

    @Test
    fun frontCameraCapture_passesFrontLensFacingForSingleCaptureTimeMirroring() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()
            viewModel.onPermissionStateEvaluated(granted = true, shouldShowRationale = false)
            viewModel.onBindCamera()
            advanceUntilIdle()

            viewModel.onToggleLens()
            viewModel.onBindCamera()
            advanceUntilIdle()
            assertEquals(CameraLensFacing.FRONT, viewModel.uiState.value.lensFacing)
            assertFalse(viewModel.uiState.value.isFlashAvailable)

            viewModel.onCapturePhoto(viewportAspectRatio = 0.75f, orientation = CaptureOrientation())
            advanceUntilIdle()

            val capture = cameraController.captureInvocations.single()
            assertEquals(CameraLensFacing.FRONT, capture.lensFacing)
            assertTrue(capture.mirroredHorizontally)
            assertEquals(CameraFlashMode.OFF, capture.flashMode)
        }

    @Test
    fun importPhoto_preservesNativeAspectRatioFull_regardlessOfActiveCameraRatio() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()
            settingsRepository.updateCameraAspectRatio(CameraAspectRatio.RATIO_16_9)
            advanceUntilIdle()
            assertEquals(CameraAspectRatio.RATIO_16_9, viewModel.uiState.value.settings.cameraAspectRatio)

            viewModel.onImportPhotoUri("content://media/external/images/native-1")
            advanceUntilIdle()
            assertEquals(CameraAspectRatio.FULL, decoder.uriDecodeCalls.last().second)

            viewModel.onOpenStudioHandled()
            settingsRepository.updateCameraAspectRatio(CameraAspectRatio.RATIO_1_1)
            advanceUntilIdle()
            viewModel.onImportPhotoUri("content://media/external/images/native-2")
            advanceUntilIdle()
            assertEquals(CameraAspectRatio.FULL, decoder.uriDecodeCalls.last().second)
        }

    @Test
    fun permissionStateMachine_backDismissalAndResumeBeforeCallback_stayRequestableUntilPermanentDenial() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()
            viewModel.onPermissionStateEvaluated(granted = false, shouldShowRationale = false)
            viewModel.onAutoPermissionPromptLaunched()

            // Pre-callback ON_RESUME race must NOT prematurely lock out to PERMANENTLY_DENIED
            assertFalse(viewModel.uiState.value.hasRequestedCameraPermission)
            viewModel.onResume(hasCameraPermission = false, shouldShowRationale = false)
            assertEquals(CameraPermissionStatus.REQUESTABLE, viewModel.uiState.value.permissionStatus)

            // First dismissal via Back (granted=false, shouldShowRationale=false) sets hasRequested=true
            // yet stays REQUESTABLE so "Enable Camera" remains actionable
            viewModel.onPermissionResult(granted = false, shouldShowRationale = false)
            assertTrue(viewModel.uiState.value.hasRequestedCameraPermission)
            assertEquals(CameraPermissionStatus.REQUESTABLE, viewModel.uiState.value.permissionStatus)
            viewModel.onResume(hasCameraPermission = false, shouldShowRationale = false)
            assertEquals(CameraPermissionStatus.REQUESTABLE, viewModel.uiState.value.permissionStatus)

            // Subsequent callback with granted=false and shouldShowRationale=false confirms permanent denial
            viewModel.onPermissionResult(granted = false, shouldShowRationale = false)
            assertEquals(CameraPermissionStatus.PERMANENTLY_DENIED, viewModel.uiState.value.permissionStatus)
            viewModel.onResume(hasCameraPermission = false, shouldShowRationale = false)
            assertEquals(CameraPermissionStatus.PERMANENTLY_DENIED, viewModel.uiState.value.permissionStatus)

            // Granting in System Settings recovers on ON_RESUME
            viewModel.onResume(hasCameraPermission = true, shouldShowRationale = false)
            assertEquals(CameraPermissionStatus.GRANTED, viewModel.uiState.value.permissionStatus)
        }

    @Test
    fun frontOnlyDeviceFallback_propagatesActiveLensFacingToViewModelAndCapture() =
        runTest(testDispatcher) {
            cameraController.hasBackCamera = false
            cameraController.hasFrontCamera = true
            val viewModel = createViewModel()
            viewModel.onPermissionStateEvaluated(granted = true, shouldShowRationale = false)

            viewModel.onBindCamera()
            advanceUntilIdle()

            assertEquals(CameraBindState.Bound, viewModel.uiState.value.bindState)
            assertEquals(CameraLensFacing.FRONT, viewModel.uiState.value.lensFacing)
            assertFalse(viewModel.uiState.value.canSwitchLens)

            // Re-invoking onBindCamera with the resolved lens & same bucket is a no-op (no double bind)
            viewModel.onBindCamera()
            advanceUntilIdle()
            assertEquals(1, cameraController.bindRequests.size)

            viewModel.onCapturePhoto(viewportAspectRatio = 0.75f, orientation = CaptureOrientation())
            advanceUntilIdle()

            val capture = cameraController.captureInvocations.single()
            assertEquals(CameraLensFacing.FRONT, capture.lensFacing)
            assertTrue(capture.mirroredHorizontally)
        }

    @Test
    fun captureWithQuarterTurnOrientation_passesDeviceRotationAndInvertsViewportAspectRatio() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()
            viewModel.onPermissionStateEvaluated(granted = true, shouldShowRationale = false)
            viewModel.onBindCamera()
            advanceUntilIdle()

            val orientation90 =
                CaptureOrientation(
                    deviceRotation = Surface.ROTATION_90,
                    displayRotation = Surface.ROTATION_0,
                )
            viewModel.onCapturePhoto(viewportAspectRatio = 0.5f, orientation = orientation90)
            advanceUntilIdle()

            assertEquals(Surface.ROTATION_90, cameraController.captureInvocations.last().targetRotation)
            assertEquals(2.0f, decoder.fileDecodeViewportRatios.last() ?: 0f, 0.001f)

            val orientation270 =
                CaptureOrientation(
                    deviceRotation = Surface.ROTATION_270,
                    displayRotation = Surface.ROTATION_0,
                )
            viewModel.onCapturePhoto(viewportAspectRatio = 0.75f, orientation = orientation270)
            advanceUntilIdle()

            assertEquals(Surface.ROTATION_270, cameraController.captureInvocations.last().targetRotation)
            assertEquals(1f / 0.75f, decoder.fileDecodeViewportRatios.last() ?: 0f, 0.001f)
        }

    @Test
    fun captureWith180And0Orientation_passesDeviceRotationWithoutInvertingViewportAspectRatio() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()
            viewModel.onPermissionStateEvaluated(granted = true, shouldShowRationale = false)
            viewModel.onBindCamera()
            advanceUntilIdle()

            val orientation180 =
                CaptureOrientation(
                    deviceRotation = Surface.ROTATION_180,
                    displayRotation = Surface.ROTATION_0,
                )
            viewModel.onCapturePhoto(viewportAspectRatio = 0.75f, orientation = orientation180)
            advanceUntilIdle()

            assertEquals(Surface.ROTATION_180, cameraController.captureInvocations.last().targetRotation)
            assertEquals(0.75f, decoder.fileDecodeViewportRatios.last() ?: 0f, 0.001f)

            val orientation0 =
                CaptureOrientation(
                    deviceRotation = Surface.ROTATION_0,
                    displayRotation = Surface.ROTATION_0,
                )
            viewModel.onCapturePhoto(viewportAspectRatio = 0.75f, orientation = orientation0)
            advanceUntilIdle()

            assertEquals(Surface.ROTATION_0, cameraController.captureInvocations.last().targetRotation)
            assertEquals(0.75f, decoder.fileDecodeViewportRatios.last() ?: 0f, 0.001f)
        }
}

private class FakeBoundedBitmapDecoder : BoundedBitmapDecoder {
    val fileDecodeCalls = mutableListOf<Pair<File, CameraAspectRatio>>()
    val fileDecodeViewportRatios = mutableListOf<Float?>()
    val uriDecodeCalls = mutableListOf<Pair<String, CameraAspectRatio>>()
    var importGate: CompletableDeferred<Unit>? = null
    var shouldFailNextDecode: Boolean = false
    var nextExifCreatedAtMillis: Long? = null

    override suspend fun decodeFile(
        file: File,
        aspectRatio: CameraAspectRatio,
        viewportAspectRatio: Float?,
        maxDimensionPx: Int,
    ): AppResult<DecodedBitmapResult> = AppResult.Error(UnsupportedOperationException("Use writeJpeg in VM tests"))

    override suspend fun decodeUri(
        uriString: String,
        aspectRatio: CameraAspectRatio,
        viewportAspectRatio: Float?,
        maxDimensionPx: Int,
    ): AppResult<DecodedBitmapResult> = AppResult.Error(UnsupportedOperationException("Use writeJpeg in VM tests"))

    override suspend fun <T> decodeFileAndWriteJpeg(
        file: File,
        aspectRatio: CameraAspectRatio,
        viewportAspectRatio: Float?,
        maxDimensionPx: Int,
        jpegQuality: Int,
        persist: suspend (Int, Int, Long?, (OutputStream) -> Unit) -> AppResult<T>,
    ): AppResult<T> {
        fileDecodeCalls += file to aspectRatio
        fileDecodeViewportRatios += viewportAspectRatio
        if (shouldFailNextDecode) {
            return AppResult.Error(IOException("Decode failed"))
        }
        return persist(1080, 1440, nextExifCreatedAtMillis) { out ->
            out.write(byteArrayOf(1, 2, 3, 4))
        }
    }

    override suspend fun <T> decodeUriAndWriteJpeg(
        uriString: String,
        aspectRatio: CameraAspectRatio,
        viewportAspectRatio: Float?,
        maxDimensionPx: Int,
        jpegQuality: Int,
        persist: suspend (Int, Int, Long?, (OutputStream) -> Unit) -> AppResult<T>,
    ): AppResult<T> {
        uriDecodeCalls += uriString to aspectRatio
        importGate?.await()
        if (shouldFailNextDecode) {
            return AppResult.Error(IOException("Import decode failed"))
        }
        return persist(1080, 1440, nextExifCreatedAtMillis) { out ->
            out.write(byteArrayOf(1, 2, 3, 4))
        }
    }

    override suspend fun validateJpeg(
        file: File,
        maxDimensionPx: Int,
    ): Boolean = true
}

private class FakeCameraSettingsRepository : SettingsRepository {
    private val _settings = MutableStateFlow(SnapNoteSettings())
    override val settings: Flow<SnapNoteSettings> = _settings.asStateFlow()
    var failPostCaptureUpdates = false
    val postCaptureUpdates = mutableListOf<PostCaptureBehavior>()

    override suspend fun updatePostCaptureBehavior(behavior: PostCaptureBehavior): AppResult<Unit> {
        postCaptureUpdates += behavior
        if (failPostCaptureUpdates) return AppResult.Error(IOException("disk full"))
        _settings.update { it.copy(postCaptureBehavior = behavior) }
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

    override suspend fun updateCameraAspectRatio(ratio: CameraAspectRatio): AppResult<Unit> {
        _settings.update { it.copy(cameraAspectRatio = ratio) }
        return AppResult.Success(Unit)
    }

    override suspend fun updateAutoStampTimestamp(enabled: Boolean): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun updateShowCompositionGrid(enabled: Boolean): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun updateHapticFeedback(enabled: Boolean): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun updateShowWorkflowHints(enabled: Boolean): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun resetToDefaults(): AppResult<Unit> {
        _settings.value = SnapNoteSettings()
        return AppResult.Success(Unit)
    }

    override suspend fun applyPatch(patch: SettingsPatch): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun snapshotAsPatch(): AppResult<SettingsPatch> = AppResult.Success(_settings.value.toPatch())
}

private class FakeCameraSnapRepository : SnapRepository {
    private val _snaps = MutableStateFlow<List<Snap>>(emptyList())
    override val snaps: Flow<List<Snap>> = _snaps.asStateFlow()

    fun emitSnaps(snaps: List<Snap>) {
        _snaps.value = snaps
    }

    override suspend fun getSnap(snapId: String): AppResult<Snap?> = AppResult.Success(null)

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
    ): AppResult<Snap> = AppResult.Error(UnsupportedOperationException())

    override suspend fun updateGalleryUri(
        snapId: String,
        galleryUri: String,
    ): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun markPendingDelete(snapId: String): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun undoPendingDelete(snapId: String): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun finalizePendingDelete(snapId: String): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun deleteSnapImmediately(snapId: String): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun clearAllSnaps(): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun runStartupMaintenance(): AppResult<Unit> = AppResult.Success(Unit)
}

private class FakeCameraDraftRepository : DraftRepository {
    val createdDrafts = mutableListOf<Draft>()

    override suspend fun createDraft(
        baseFileWriter: (OutputStream) -> Unit,
        width: Int,
        height: Int,
        createdAtMillis: Long?,
        snapId: String?,
        initialAnnotations: AnnotationDoc,
    ): AppResult<Draft> {
        val draft =
            Draft(
                id = UUID.randomUUID().toString(),
                snapId = snapId,
                baseFile = "${UUID.randomUUID()}.jpg",
                createdAtMillis = createdAtMillis ?: 1_700_000_000_000L,
                updatedAtMillis = 1_700_000_000_000L,
                width = width,
                height = height,
                annotations = initialAnnotations,
            )
        createdDrafts += draft
        return AppResult.Success(draft)
    }

    override suspend fun createDraftFromSnap(
        snap: Snap,
        draftId: String?,
        initialAnnotations: AnnotationDoc,
    ): AppResult<Draft> = AppResult.Error(UnsupportedOperationException())

    override suspend fun getDraft(draftId: String): AppResult<Draft?> = AppResult.Success(createdDrafts.firstOrNull { it.id == draftId })

    override suspend fun autosaveAnnotations(
        draftId: String,
        annotations: AnnotationDoc,
    ): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun deleteDraft(draftId: String): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun sweepAbandonedDrafts(maxAgeMillis: Long): AppResult<Int> = AppResult.Success(0)
}
