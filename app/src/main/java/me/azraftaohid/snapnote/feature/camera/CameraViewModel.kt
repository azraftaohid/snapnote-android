package me.azraftaohid.snapnote.feature.camera

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import me.azraftaohid.snapnote.core.common.AppResult
import me.azraftaohid.snapnote.core.common.IoDispatcher
import me.azraftaohid.snapnote.core.data.DraftRepository
import me.azraftaohid.snapnote.core.data.SettingsRepository
import me.azraftaohid.snapnote.core.data.SnapRepository
import me.azraftaohid.snapnote.core.media.BoundedBitmapDecoder
import me.azraftaohid.snapnote.core.model.CameraAspectRatio
import me.azraftaohid.snapnote.core.model.PostCaptureBehavior
import me.azraftaohid.snapnote.core.storage.SnapFileStore
import java.io.File
import java.io.IOException
import javax.inject.Inject

@HiltViewModel
class CameraViewModel
    @Inject
    constructor(
        private val savedStateHandle: SavedStateHandle,
        private val settingsRepository: SettingsRepository,
        private val snapRepository: SnapRepository,
        private val draftRepository: DraftRepository,
        private val snapFileStore: SnapFileStore,
        private val boundedBitmapDecoder: BoundedBitmapDecoder,
        private val cameraSessionController: CameraSessionController,
        @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) : ViewModel() {
        private val captureImportMutex = Mutex()
        private var bindJob: Job? = null

        private var preferredZoomRatio: Float = savedStateHandle.get<Float>(KEY_ZOOM_RATIO) ?: 1f
        private var hasShownPermissionRationale: Boolean =
            savedStateHandle.get<Boolean>(KEY_PERMISSION_RATIONALE_SHOWN) ?: false
        private var isPermissionPermanentlyDenied: Boolean =
            savedStateHandle.get<Boolean>(KEY_PERMISSION_PERMANENTLY_DENIED) ?: false
        private var lastBoundSensorBucket: CameraSensorBucket? = null

        private val _uiState =
            MutableStateFlow(
                CameraUiState(
                    hasRequestedCameraPermission =
                        savedStateHandle.get<Boolean>(KEY_PERMISSION_REQUESTED) ?: false,
                    hasAutoPromptedCameraPermission =
                        savedStateHandle.get<Boolean>(KEY_PERMISSION_AUTO_PROMPTED) ?: false,
                    lensFacing =
                        savedStateHandle
                            .get<String>(KEY_LENS_FACING)
                            ?.let { runCatching { CameraLensFacing.valueOf(it) }.getOrNull() }
                            ?: CameraLensFacing.BACK,
                    flashMode =
                        savedStateHandle
                            .get<String>(KEY_FLASH_MODE)
                            ?.let { runCatching { CameraFlashMode.valueOf(it) }.getOrNull() }
                            ?: CameraFlashMode.OFF,
                    selectedZoomRatio = preferredZoomRatio,
                ),
            )
        val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

        init {
            viewModelScope.launch {
                settingsRepository.settings.collect { settings ->
                    _uiState.update { it.copy(settings = settings, isSettingsLoaded = true) }
                }
            }
            viewModelScope.launch {
                snapRepository.snaps
                    .map { snaps ->
                        // snaps are ordered createdAtMillis DESC, so the first entry is the newest.
                        // Path resolution canonicalizes against the filesystem, so keep it off Main.
                        snaps.size to snaps.firstOrNull()?.renderFile?.let(::resolveRenderFileOrNull)
                    }.flowOn(ioDispatcher)
                    .collect { (count, latestRenderFile) ->
                        _uiState.update {
                            it.copy(savedSnapCount = count, latestSnapRenderFile = latestRenderFile)
                        }
                    }
            }
            viewModelScope.launch {
                cameraSessionController.sessionState.collect { snapshot ->
                    applySessionSnapshot(snapshot)
                }
            }
        }

        fun onAutoPermissionPromptLaunched() {
            savedStateHandle[KEY_PERMISSION_AUTO_PROMPTED] = true
            _uiState.update { it.copy(hasAutoPromptedCameraPermission = true) }
        }

        fun onPermissionStateEvaluated(
            granted: Boolean,
            shouldShowRationale: Boolean,
        ) {
            val status =
                updateAndResolvePermissionStatus(
                    granted = granted,
                    shouldShowRationale = shouldShowRationale,
                    fromCallback = false,
                )
            _uiState.update { it.copy(permissionStatus = status) }
            if (!granted) {
                unbindCamera()
            }
        }

        fun onPermissionResult(
            granted: Boolean,
            shouldShowRationale: Boolean,
        ) {
            val status =
                updateAndResolvePermissionStatus(
                    granted = granted,
                    shouldShowRationale = shouldShowRationale,
                    fromCallback = true,
                )
            savedStateHandle[KEY_PERMISSION_REQUESTED] = true
            _uiState.update {
                it.copy(
                    hasRequestedCameraPermission = true,
                    permissionStatus = status,
                )
            }
            if (!granted) {
                unbindCamera()
            }
        }

        fun onResume(
            hasCameraPermission: Boolean,
            shouldShowRationale: Boolean,
        ) {
            val previousBindState = _uiState.value.bindState
            val status =
                updateAndResolvePermissionStatus(
                    granted = hasCameraPermission,
                    shouldShowRationale = shouldShowRationale,
                    fromCallback = false,
                )
            _uiState.update { state ->
                state.copy(
                    permissionStatus = status,
                    bindState =
                        if (hasCameraPermission && state.bindState is CameraBindState.Error) {
                            CameraBindState.Idle
                        } else {
                            state.bindState
                        },
                )
            }
            if (!hasCameraPermission) {
                unbindCamera()
            } else if (previousBindState is CameraBindState.Error) {
                onBindCamera()
            }
        }

        fun onBindCamera() {
            val state = _uiState.value
            if (!state.hasCameraPermission) return
            val existingSnapshot = cameraSessionController.sessionState.value
            if (existingSnapshot.bindState == CameraBindState.Bound &&
                existingSnapshot.activeLensFacing == state.lensFacing &&
                lastBoundSensorBucket == state.sensorBucket
            ) {
                return
            }
            bindJob?.cancel()
            bindJob =
                viewModelScope.launch {
                    val current = _uiState.value
                    val request =
                        CameraBindRequest(
                            lensFacing = current.lensFacing,
                            sensorBucket = current.sensorBucket,
                            flashMode = current.flashMode,
                            requestedZoomRatio = preferredZoomRatio,
                        )
                    val result = cameraSessionController.bind(request)
                    val snapshot = cameraSessionController.sessionState.value
                    if (result is AppResult.Success && snapshot.bindState == CameraBindState.Bound) {
                        lastBoundSensorBucket = request.sensorBucket
                    } else {
                        lastBoundSensorBucket = null
                    }
                    applySessionSnapshot(
                        if (result is AppResult.Error && snapshot.bindState !is CameraBindState.Error) {
                            snapshot.copy(bindState = CameraBindState.Error(result.cause))
                        } else {
                            snapshot
                        },
                    )
                }
        }

        fun onRetryBind() {
            if (!_uiState.value.hasCameraPermission) return
            lastBoundSensorBucket = null
            _uiState.update { it.copy(bindState = CameraBindState.Idle) }
            onBindCamera()
        }

        fun onToggleLens() {
            val state = _uiState.value
            if (!state.canSwitchLens || state.isBusy) return
            val nextLens = state.lensFacing.toggled()
            savedStateHandle[KEY_LENS_FACING] = nextLens.name
            _uiState.update {
                it.copy(
                    lensFacing = nextLens,
                    bindState =
                        if (it.bindState is CameraBindState.Error) {
                            CameraBindState.Idle
                        } else {
                            it.bindState
                        },
                )
            }
        }

        fun onCycleFlashMode() {
            val state = _uiState.value
            if (!state.isFlashAvailable) return
            val nextFlash = state.flashMode.next()
            savedStateHandle[KEY_FLASH_MODE] = nextFlash.name
            _uiState.update { it.copy(flashMode = nextFlash) }
            cameraSessionController.setFlashMode(nextFlash)
        }

        fun onSelectZoom(requestedZoom: Float) {
            val bounds = _uiState.value.zoomBounds
            val clamped = resolveClampedZoom(requestedZoom, bounds)
            preferredZoomRatio = clamped
            savedStateHandle[KEY_ZOOM_RATIO] = clamped
            _uiState.update { it.copy(selectedZoomRatio = clamped) }
            cameraSessionController.setZoomRatio(clamped)
        }

        fun onTapToFocus(
            x: Float,
            y: Float,
        ) {
            if (_uiState.value.bindState != CameraBindState.Bound) return
            cameraSessionController.startFocusAndMetering(x, y)
        }

        fun onCycleAspectRatio() {
            val next =
                _uiState.value.settings.cameraAspectRatio
                    .next()
            viewModelScope.launch {
                val result = settingsRepository.updateCameraAspectRatio(next)
                if (result is AppResult.Error) {
                    _uiState.update { it.copy(snackbarEvent = CameraSnackbarEvent.SETTINGS_UPDATE_FAILED) }
                }
            }
        }

        fun onCyclePostCaptureMode() {
            val next =
                when (_uiState.value.settings.postCaptureBehavior) {
                    PostCaptureBehavior.INSTANT_TEXT -> PostCaptureBehavior.FREEHAND_SKETCH
                    PostCaptureBehavior.FREEHAND_SKETCH -> PostCaptureBehavior.ASK_EVERY_TIME
                    PostCaptureBehavior.ASK_EVERY_TIME -> PostCaptureBehavior.INSTANT_TEXT
                }
            persistPostCaptureBehavior(next)
        }

        fun onSelectPostCaptureMode(behavior: PostCaptureBehavior) {
            persistPostCaptureBehavior(behavior)
        }

        private fun persistPostCaptureBehavior(behavior: PostCaptureBehavior) {
            viewModelScope.launch {
                val result = settingsRepository.updatePostCaptureBehavior(behavior)
                if (result is AppResult.Error) {
                    _uiState.update { it.copy(snackbarEvent = CameraSnackbarEvent.SETTINGS_UPDATE_FAILED) }
                }
            }
        }

        private fun resolveRenderFileOrNull(relativeName: String): File? =
            try {
                snapFileStore.resolveSnapFile(relativeName)
            } catch (_: IllegalArgumentException) {
                null
            } catch (_: IOException) {
                null
            }

        fun onCapturePhoto(
            viewportAspectRatio: Float,
            orientation: CaptureOrientation,
        ) {
            val current = _uiState.value
            if (!current.canCapture) return
            if (!captureImportMutex.tryLock()) return

            _uiState.update { it.copy(isCapturing = true) }
            viewModelScope.launch {
                var tempFile: java.io.File? = null
                try {
                    val captureState = _uiState.value
                    val targetFile =
                        withContext(ioDispatcher) {
                            snapFileStore.createTempCaptureFile()
                        }
                    tempFile = targetFile

                    val captureResult =
                        cameraSessionController.captureToFile(
                            outputFile = targetFile,
                            lensFacing = captureState.lensFacing,
                            flashMode = captureState.effectiveFlashMode,
                            targetRotation = orientation.deviceRotation,
                        )
                    val capturedFile =
                        when (captureResult) {
                            is AppResult.Success -> captureResult.value
                            is AppResult.Error -> {
                                _uiState.update { it.copy(snackbarEvent = CameraSnackbarEvent.CAPTURE_FAILED) }
                                return@launch
                            }
                        }

                    val effectiveViewportAspectRatio =
                        if (orientation.isQuarterTurnFromDisplay && viewportAspectRatio > 0f) {
                            1f / viewportAspectRatio
                        } else {
                            viewportAspectRatio
                        }

                    val draftResult =
                        boundedBitmapDecoder.decodeFileAndWriteJpeg(
                            file = capturedFile,
                            aspectRatio = captureState.settings.cameraAspectRatio,
                            viewportAspectRatio = effectiveViewportAspectRatio,
                        ) { width, height, _, writer ->
                            draftRepository.createDraft(
                                baseFileWriter = writer,
                                width = width,
                                height = height,
                            )
                        }

                    when (draftResult) {
                        is AppResult.Success -> {
                            _uiState.update {
                                it.copy(pendingOpenStudioDraftId = draftResult.value.id)
                            }
                        }
                        is AppResult.Error -> {
                            _uiState.update { it.copy(snackbarEvent = CameraSnackbarEvent.CAPTURE_FAILED) }
                        }
                    }
                } finally {
                    val fileToDelete = tempFile
                    if (fileToDelete != null) {
                        withContext(NonCancellable + ioDispatcher) {
                            runCatching { fileToDelete.delete() }
                        }
                    }
                    _uiState.update { it.copy(isCapturing = false) }
                    captureImportMutex.unlock()
                }
            }
        }

        fun onImportPhotoUri(uriString: String) {
            if (uriString.isBlank()) return
            if (!captureImportMutex.tryLock()) return

            _uiState.update { it.copy(isImporting = true) }
            viewModelScope.launch {
                try {
                    val draftResult =
                        boundedBitmapDecoder.decodeUriAndWriteJpeg(
                            uriString = uriString,
                            aspectRatio = CameraAspectRatio.FULL,
                            viewportAspectRatio = null,
                        ) { width, height, exifCreatedAtMillis, writer ->
                            draftRepository.createDraft(
                                baseFileWriter = writer,
                                width = width,
                                height = height,
                                createdAtMillis = exifCreatedAtMillis,
                            )
                        }
                    when (draftResult) {
                        is AppResult.Success -> {
                            _uiState.update {
                                it.copy(pendingOpenStudioDraftId = draftResult.value.id)
                            }
                        }
                        is AppResult.Error -> {
                            _uiState.update { it.copy(snackbarEvent = CameraSnackbarEvent.IMPORT_FAILED) }
                        }
                    }
                } finally {
                    _uiState.update { it.copy(isImporting = false) }
                    captureImportMutex.unlock()
                }
            }
        }

        fun onOpenStudioHandled() {
            _uiState.update { it.copy(pendingOpenStudioDraftId = null) }
        }

        fun onOpenAppSettingsFailed() {
            _uiState.update { it.copy(snackbarEvent = CameraSnackbarEvent.OPEN_SETTINGS_FAILED) }
        }

        fun onImportLaunchFailed() {
            _uiState.update { it.copy(snackbarEvent = CameraSnackbarEvent.IMPORT_FAILED) }
        }

        fun onSnackbarHandled() {
            _uiState.update { it.copy(snackbarEvent = null) }
        }

        private fun applySessionSnapshot(snapshot: CameraSessionSnapshot) {
            val options = computeSupportedZoomOptions(snapshot.zoomBounds)
            val effectiveZoom = resolveClampedZoom(preferredZoomRatio, snapshot.zoomBounds)
            if (snapshot.bindState == CameraBindState.Bound &&
                snapshot.activeLensFacing != _uiState.value.lensFacing
            ) {
                savedStateHandle[KEY_LENS_FACING] = snapshot.activeLensFacing.name
            }
            if (snapshot.bindState != CameraBindState.Bound) {
                lastBoundSensorBucket = null
            }
            _uiState.update { state ->
                state.copy(
                    bindState = snapshot.bindState,
                    lensFacing =
                        if (snapshot.bindState == CameraBindState.Bound) {
                            snapshot.activeLensFacing
                        } else {
                            state.lensFacing
                        },
                    canSwitchLens = snapshot.canSwitchLens,
                    hasFlashUnit = snapshot.hasFlashUnit,
                    zoomBounds = snapshot.zoomBounds,
                    supportedZoomOptions = options,
                    selectedZoomRatio = effectiveZoom,
                )
            }
        }

        private fun unbindCamera() {
            bindJob?.cancel()
            bindJob = null
            lastBoundSensorBucket = null
            viewModelScope.launch {
                cameraSessionController.unbind()
            }
        }

        private fun updateAndResolvePermissionStatus(
            granted: Boolean,
            shouldShowRationale: Boolean,
            fromCallback: Boolean,
        ): CameraPermissionStatus {
            if (granted) {
                hasShownPermissionRationale = false
                isPermissionPermanentlyDenied = false
                savedStateHandle[KEY_PERMISSION_RATIONALE_SHOWN] = false
                savedStateHandle[KEY_PERMISSION_PERMANENTLY_DENIED] = false
                return CameraPermissionStatus.GRANTED
            }
            if (shouldShowRationale) {
                hasShownPermissionRationale = true
                isPermissionPermanentlyDenied = false
                savedStateHandle[KEY_PERMISSION_RATIONALE_SHOWN] = true
                savedStateHandle[KEY_PERMISSION_PERMANENTLY_DENIED] = false
                return CameraPermissionStatus.REQUESTABLE
            }
            if (fromCallback && (_uiState.value.hasRequestedCameraPermission || hasShownPermissionRationale)) {
                isPermissionPermanentlyDenied = true
                savedStateHandle[KEY_PERMISSION_PERMANENTLY_DENIED] = true
                return CameraPermissionStatus.PERMANENTLY_DENIED
            }
            return if (isPermissionPermanentlyDenied) {
                CameraPermissionStatus.PERMANENTLY_DENIED
            } else {
                CameraPermissionStatus.REQUESTABLE
            }
        }

        private fun computeSupportedZoomOptions(bounds: CameraZoomBounds?): List<Float> {
            if (bounds == null) return listOf(1f)
            val presets = listOf(0.5f, 1f, 2f)
            val filtered =
                presets.filter { preset ->
                    preset >= bounds.minZoomRatio - ZOOM_EPSILON && preset <= bounds.maxZoomRatio + ZOOM_EPSILON
                }
            return filtered.ifEmpty { listOf(bounds.minZoomRatio) }
        }

        private fun resolveClampedZoom(
            requested: Float,
            bounds: CameraZoomBounds?,
        ): Float {
            if (bounds == null) return 1f
            return requested.coerceIn(bounds.minZoomRatio, bounds.maxZoomRatio)
        }

        companion object {
            private const val KEY_LENS_FACING = "camera_lens_facing"
            private const val KEY_FLASH_MODE = "camera_flash_mode"
            private const val KEY_ZOOM_RATIO = "camera_zoom_ratio"
            private const val KEY_PERMISSION_REQUESTED = "camera_permission_requested"
            private const val KEY_PERMISSION_AUTO_PROMPTED = "camera_permission_auto_prompted"
            private const val KEY_PERMISSION_RATIONALE_SHOWN = "camera_permission_rationale_shown"
            private const val KEY_PERMISSION_PERMANENTLY_DENIED = "camera_permission_permanently_denied"
            private const val ZOOM_EPSILON = 0.01f
        }
    }
