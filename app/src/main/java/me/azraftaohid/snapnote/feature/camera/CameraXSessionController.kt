package me.azraftaohid.snapnote.feature.camera

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.util.Size
import android.view.Surface
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.ZoomState
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.view.PreviewView
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LiveData
import androidx.lifecycle.Observer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.suspendCancellableCoroutine
import me.azraftaohid.snapnote.core.common.AppResult
import me.azraftaohid.snapnote.core.media.BoundedBitmapDecoder
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

@Singleton
class CameraXSessionController
    @Inject
    constructor() : CameraSessionController {
        private val mainHandler = Handler(Looper.getMainLooper())
        private val _sessionState = MutableStateFlow(CameraSessionSnapshot())
        override val sessionState: StateFlow<CameraSessionSnapshot> = _sessionState.asStateFlow()

        private var attachedPreviewView: PreviewView? = null
        private var attachedLifecycleOwner: LifecycleOwner? = null
        private var appContext: Context? = null

        private var cameraProvider: ProcessCameraProvider? = null
        private var activeCamera: Camera? = null
        private var activePreview: Preview? = null
        private var activeImageCapture: ImageCapture? = null
        private var activeHasFlashUnit: Boolean = false
        private var pendingRequestedZoomRatio: Float = 1f

        private var observedZoomLiveData: LiveData<ZoomState>? = null
        private var zoomObserver: Observer<ZoomState>? = null

        private var displayManager: DisplayManager? = null
        private var displayListener: DisplayManager.DisplayListener? = null

        private var captureExecutorHandle: CaptureExecutorHandle? = null

        override fun attachPreviewSurface(
            previewView: PreviewView,
            lifecycleOwner: LifecycleOwner,
        ) {
            attachedPreviewView = previewView
            attachedLifecycleOwner = lifecycleOwner
            appContext = previewView.context.applicationContext
        }

        override fun detachPreviewSurface(previewView: PreviewView) {
            if (attachedPreviewView !== previewView) return
            cleanupActiveCamera(resetBindState = true)
            attachedPreviewView = null
            attachedLifecycleOwner = null
        }

        override suspend fun bind(request: CameraBindRequest): AppResult<Unit> {
            val previewView =
                attachedPreviewView
                    ?: return AppResult.Error(IllegalStateException("PreviewView is not attached"))
            val lifecycleOwner =
                attachedLifecycleOwner
                    ?: return AppResult.Error(IllegalStateException("LifecycleOwner is not attached"))
            val context =
                appContext
                    ?: previewView.context.applicationContext.also { appContext = it }

            pendingRequestedZoomRatio = request.requestedZoomRatio
            _sessionState.update {
                it.copy(
                    bindState = CameraBindState.Binding,
                    activeLensFacing = request.lensFacing,
                )
            }

            return try {
                val provider = ProcessCameraProvider.awaitInstance(context)
                if (attachedPreviewView !== previewView || attachedLifecycleOwner !== lifecycleOwner) {
                    return AppResult.Error(IllegalStateException("PreviewView changed during camera bind"))
                }
                cameraProvider = provider

                val hasBack = runCatching { provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) }.getOrDefault(false)
                val hasFront =
                    runCatching {
                        provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
                    }.getOrDefault(false)
                val canSwitchLens = hasBack && hasFront

                val resolvedLens =
                    when {
                        request.lensFacing == CameraLensFacing.BACK && hasBack -> CameraLensFacing.BACK
                        request.lensFacing == CameraLensFacing.FRONT && hasFront -> CameraLensFacing.FRONT
                        hasBack -> CameraLensFacing.BACK
                        hasFront -> CameraLensFacing.FRONT
                        else -> throw IllegalStateException("No compatible camera available on device")
                    }

                cleanupActiveCamera(resetBindState = false)

                val displayRotation = previewView.display?.rotation ?: Surface.ROTATION_0
                val aspectStrategy =
                    when (request.sensorBucket) {
                        CameraSensorBucket.WIDE_16_9 -> AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY
                        CameraSensorBucket.STANDARD_4_3 -> AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
                    }
                val resolutionStrategy =
                    ResolutionStrategy(
                        Size(
                            BoundedBitmapDecoder.MAX_EDIT_DIMENSION_PX,
                            BoundedBitmapDecoder.MAX_EDIT_DIMENSION_PX,
                        ),
                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
                    )
                val resolutionSelector =
                    ResolutionSelector
                        .Builder()
                        .setAspectRatioStrategy(aspectStrategy)
                        .setResolutionStrategy(resolutionStrategy)
                        .build()

                val preview =
                    Preview
                        .Builder()
                        .setResolutionSelector(resolutionSelector)
                        .setTargetRotation(displayRotation)
                        .build()
                        .also { it.surfaceProvider = previewView.surfaceProvider }

                val imageCapture =
                    ImageCapture
                        .Builder()
                        .setResolutionSelector(resolutionSelector)
                        .setFlashMode(ImageCapture.FLASH_MODE_OFF)
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .setTargetRotation(displayRotation)
                        .build()

                val selector =
                    CameraSelector
                        .Builder()
                        .requireLensFacing(resolvedLens.toCameraX())
                        .build()

                provider.unbindAll()
                val boundCamera =
                    provider.bindToLifecycle(
                        lifecycleOwner,
                        selector,
                        preview,
                        imageCapture,
                    )

                val hasFlashUnit = runCatching { boundCamera.cameraInfo.hasFlashUnit() }.getOrDefault(false)
                imageCapture.flashMode =
                    if (hasFlashUnit) {
                        request.flashMode.toCameraX()
                    } else {
                        ImageCapture.FLASH_MODE_OFF
                    }
                runCatching { boundCamera.cameraControl.enableTorch(false) }

                activeCamera = boundCamera
                activePreview = preview
                activeImageCapture = imageCapture
                activeHasFlashUnit = hasFlashUnit
                captureExecutorHandle = CaptureExecutorHandle()

                registerDisplayListener(context, previewView)
                observeZoomState(boundCamera, request.requestedZoomRatio)

                _sessionState.update {
                    it.copy(
                        bindState = CameraBindState.Bound,
                        activeLensFacing = resolvedLens,
                        canSwitchLens = canSwitchLens,
                        hasFlashUnit = hasFlashUnit,
                    )
                }
                AppResult.Success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                cleanupActiveCamera(resetBindState = false)
                _sessionState.update {
                    it.copy(
                        bindState = CameraBindState.Error(t),
                        hasFlashUnit = false,
                        zoomBounds = null,
                    )
                }
                AppResult.Error(t)
            }
        }

        override suspend fun unbind() {
            cleanupActiveCamera(resetBindState = true)
        }

        override fun setFlashMode(flashMode: CameraFlashMode) {
            val effectiveMode =
                if (activeHasFlashUnit) {
                    flashMode.toCameraX()
                } else {
                    ImageCapture.FLASH_MODE_OFF
                }
            activeImageCapture?.flashMode = effectiveMode
            runCatching { activeCamera?.cameraControl?.enableTorch(false) }
        }

        override fun setZoomRatio(zoomRatio: Float) {
            pendingRequestedZoomRatio = zoomRatio
            val bounds = _sessionState.value.zoomBounds
            val clamped =
                if (bounds != null) {
                    zoomRatio.coerceIn(bounds.minZoomRatio, bounds.maxZoomRatio)
                } else {
                    zoomRatio.coerceAtLeast(1f)
                }
            runCatching { activeCamera?.cameraControl?.setZoomRatio(clamped) }
        }

        override fun startFocusAndMetering(
            x: Float,
            y: Float,
        ) {
            val previewView = attachedPreviewView ?: return
            val camera = activeCamera ?: return
            runCatching {
                val point = previewView.meteringPointFactory.createPoint(x, y)
                val action =
                    FocusMeteringAction
                        .Builder(point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
                        .setAutoCancelDuration(3, TimeUnit.SECONDS)
                        .build()
                camera.cameraControl.startFocusAndMetering(action)
            }
        }

        override suspend fun captureToFile(
            outputFile: File,
            lensFacing: CameraLensFacing,
            flashMode: CameraFlashMode,
        ): AppResult<File> {
            val imageCapture =
                activeImageCapture
                    ?: return AppResult.Error(IllegalStateException("Camera is not bound"))
            val executorHandle =
                captureExecutorHandle
                    ?: return AppResult.Error(IllegalStateException("Capture executor is unavailable"))
            if (!executorHandle.tryAcquireCapture()) {
                return AppResult.Error(IllegalStateException("Camera session is closing"))
            }

            val rotation = attachedPreviewView?.display?.rotation ?: Surface.ROTATION_0
            imageCapture.targetRotation = rotation
            imageCapture.flashMode =
                if (activeHasFlashUnit) {
                    flashMode.toCameraX()
                } else {
                    ImageCapture.FLASH_MODE_OFF
                }
            runCatching { activeCamera?.cameraControl?.enableTorch(false) }

            val metadata =
                ImageCapture.Metadata().apply {
                    isReversedHorizontal = (lensFacing == CameraLensFacing.FRONT)
                }
            val outputOptions =
                ImageCapture.OutputFileOptions
                    .Builder(outputFile)
                    .setMetadata(metadata)
                    .build()

            return suspendCancellableCoroutine { continuation ->
                try {
                    imageCapture.takePicture(
                        outputOptions,
                        executorHandle.executor,
                        object : ImageCapture.OnImageSavedCallback {
                            override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                executorHandle.releaseCapture()
                                if (continuation.isActive) {
                                    continuation.resume(AppResult.Success(outputFile))
                                } else {
                                    outputFile.delete()
                                }
                            }

                            override fun onError(exception: ImageCaptureException) {
                                executorHandle.releaseCapture()
                                outputFile.delete()
                                if (continuation.isActive) {
                                    continuation.resume(AppResult.Error(exception))
                                }
                            }
                        },
                    )
                } catch (t: Throwable) {
                    executorHandle.releaseCapture()
                    outputFile.delete()
                    if (continuation.isActive) {
                        continuation.resume(AppResult.Error(t))
                    }
                }
            }
        }

        private fun observeZoomState(
            camera: Camera,
            requestedZoomRatio: Float,
        ) {
            removeZoomObserver()
            val zoomLiveData = camera.cameraInfo.zoomState
            val initialZoomState = zoomLiveData.value
            if (initialZoomState == null) {
                _sessionState.update { it.copy(zoomBounds = null) }
            }
            var appliedInitialZoom = false
            val observer =
                Observer<ZoomState> { zoomState: ZoomState? ->
                    if (zoomState == null) {
                        _sessionState.update { it.copy(zoomBounds = null) }
                        return@Observer
                    }
                    val bounds =
                        CameraZoomBounds(
                            minZoomRatio = zoomState.minZoomRatio,
                            maxZoomRatio = zoomState.maxZoomRatio,
                            zoomRatio = zoomState.zoomRatio,
                        )
                    _sessionState.update { it.copy(zoomBounds = bounds) }
                    if (!appliedInitialZoom) {
                        appliedInitialZoom = true
                        val clamped =
                            pendingRequestedZoomRatio
                                .takeIf { it > 0f }
                                ?.coerceIn(bounds.minZoomRatio, bounds.maxZoomRatio)
                                ?: requestedZoomRatio.coerceIn(bounds.minZoomRatio, bounds.maxZoomRatio)
                        if (kotlin.math.abs(clamped - zoomState.zoomRatio) > 0.01f) {
                            runCatching { camera.cameraControl.setZoomRatio(clamped) }
                        }
                    }
                }
            observedZoomLiveData = zoomLiveData
            zoomObserver = observer
            zoomLiveData.observeForever(observer)
        }

        private fun removeZoomObserver() {
            val liveData = observedZoomLiveData
            val observer = zoomObserver
            if (liveData != null && observer != null) {
                liveData.removeObserver(observer)
            }
            observedZoomLiveData = null
            zoomObserver = null
        }

        private fun registerDisplayListener(
            context: Context,
            previewView: PreviewView,
        ) {
            unregisterDisplayListener()
            val manager = context.getSystemService(DisplayManager::class.java) ?: return
            val listener =
                object : DisplayManager.DisplayListener {
                    override fun onDisplayAdded(displayId: Int) = Unit

                    override fun onDisplayRemoved(displayId: Int) = Unit

                    override fun onDisplayChanged(displayId: Int) {
                        val currentDisplay = previewView.display ?: return
                        if (currentDisplay.displayId == displayId) {
                            val rotation = currentDisplay.rotation
                            activeImageCapture?.targetRotation = rotation
                            activePreview?.targetRotation = rotation
                        }
                    }
                }
            displayManager = manager
            displayListener = listener
            manager.registerDisplayListener(listener, mainHandler)
        }

        private fun unregisterDisplayListener() {
            val manager = displayManager
            val listener = displayListener
            if (manager != null && listener != null) {
                runCatching { manager.unregisterDisplayListener(listener) }
            }
            displayManager = null
            displayListener = null
        }

        private fun cleanupActiveCamera(resetBindState: Boolean) {
            removeZoomObserver()
            unregisterDisplayListener()
            runCatching { cameraProvider?.unbindAll() }
            activeCamera = null
            activePreview = null
            activeImageCapture = null
            activeHasFlashUnit = false
            captureExecutorHandle?.requestShutdownAfterInFlight()
            captureExecutorHandle = null
            if (resetBindState) {
                _sessionState.update {
                    it.copy(
                        bindState = CameraBindState.Idle,
                        hasFlashUnit = false,
                        zoomBounds = null,
                    )
                }
            }
        }

        private class CaptureExecutorHandle {
            val executor: ExecutorService = Executors.newSingleThreadExecutor()
            private val inFlightCount = AtomicInteger(0)
            private val shutdownRequested = AtomicBoolean(false)

            fun tryAcquireCapture(): Boolean {
                if (shutdownRequested.get()) return false
                inFlightCount.incrementAndGet()
                if (shutdownRequested.get()) {
                    releaseCapture()
                    return false
                }
                return true
            }

            fun releaseCapture() {
                if (inFlightCount.decrementAndGet() == 0 && shutdownRequested.get()) {
                    executor.shutdown()
                }
            }

            fun requestShutdownAfterInFlight() {
                if (shutdownRequested.compareAndSet(false, true) && inFlightCount.get() == 0) {
                    executor.shutdown()
                }
            }
        }
    }

private fun CameraLensFacing.toCameraX(): Int =
    when (this) {
        CameraLensFacing.BACK -> CameraSelector.LENS_FACING_BACK
        CameraLensFacing.FRONT -> CameraSelector.LENS_FACING_FRONT
    }

private fun CameraFlashMode.toCameraX(): Int =
    when (this) {
        CameraFlashMode.OFF -> ImageCapture.FLASH_MODE_OFF
        CameraFlashMode.ON -> ImageCapture.FLASH_MODE_ON
        CameraFlashMode.AUTO -> ImageCapture.FLASH_MODE_AUTO
    }
