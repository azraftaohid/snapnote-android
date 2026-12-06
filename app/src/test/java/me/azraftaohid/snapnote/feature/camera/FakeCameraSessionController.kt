package me.azraftaohid.snapnote.feature.camera

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.camera.view.PreviewView
import androidx.lifecycle.LifecycleOwner
import dagger.Binds
import dagger.Module
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import me.azraftaohid.snapnote.core.common.AppResult
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

data class FakeCaptureInvocation(
    val outputFile: File,
    val lensFacing: CameraLensFacing,
    val flashMode: CameraFlashMode,
    val mirroredHorizontally: Boolean,
    val targetRotation: Int,
)

@Singleton
class FakeCameraSessionController
    @Inject
    constructor() : CameraSessionController {
        private val _sessionState = MutableStateFlow(CameraSessionSnapshot())
        override val sessionState: StateFlow<CameraSessionSnapshot> = _sessionState.asStateFlow()

        var hasBackCamera: Boolean = true
        var hasFrontCamera: Boolean = true
        var rearHasFlashUnit: Boolean = true
        var frontHasFlashUnit: Boolean = false
        var rearZoomBounds: CameraZoomBounds? = CameraZoomBounds(minZoomRatio = 1f, maxZoomRatio = 4f, zoomRatio = 1f)
        var frontZoomBounds: CameraZoomBounds? = CameraZoomBounds(minZoomRatio = 1f, maxZoomRatio = 2f, zoomRatio = 1f)

        var shouldFailNextBind: Boolean = false
        var bindFailureThrowable: Throwable = IllegalStateException("Simulated camera bind failure")

        var shouldFailNextCapture: Boolean = false
        var captureFailureThrowable: Throwable = IOException("Simulated capture failure")

        var captureWidth: Int = 1200
        var captureHeight: Int = 900
        var captureGate: CompletableDeferred<Unit>? = null
        var writeValidJpegOnCapture: Boolean = true

        val bindRequests = mutableListOf<CameraBindRequest>()
        val captureInvocations = mutableListOf<FakeCaptureInvocation>()
        val zoomUpdates = mutableListOf<Float>()
        val flashUpdates = mutableListOf<CameraFlashMode>()
        val focusTaps = mutableListOf<Pair<Float, Float>>()
        private var attachedPreviewView: PreviewView? = null

        var attachCount: Int = 0
            private set
        var detachCount: Int = 0
            private set
        var unbindCount: Int = 0
            private set

        fun reset() {
            hasBackCamera = true
            hasFrontCamera = true
            rearHasFlashUnit = true
            frontHasFlashUnit = false
            rearZoomBounds = CameraZoomBounds(minZoomRatio = 1f, maxZoomRatio = 4f, zoomRatio = 1f)
            frontZoomBounds = CameraZoomBounds(minZoomRatio = 1f, maxZoomRatio = 2f, zoomRatio = 1f)
            shouldFailNextBind = false
            bindFailureThrowable = IllegalStateException("Simulated camera bind failure")
            shouldFailNextCapture = false
            captureFailureThrowable = IOException("Simulated capture failure")
            captureWidth = 1200
            captureHeight = 900
            captureGate = null
            writeValidJpegOnCapture = true
            bindRequests.clear()
            captureInvocations.clear()
            zoomUpdates.clear()
            flashUpdates.clear()
            focusTaps.clear()
            attachedPreviewView = null
            attachCount = 0
            detachCount = 0
            unbindCount = 0
            _sessionState.value = CameraSessionSnapshot()
        }

        fun emitZoomBounds(bounds: CameraZoomBounds?) {
            _sessionState.update { it.copy(zoomBounds = bounds) }
        }

        override fun attachPreviewSurface(
            previewView: PreviewView,
            lifecycleOwner: LifecycleOwner,
        ) {
            attachedPreviewView = previewView
            attachCount += 1
        }

        override fun detachPreviewSurface(previewView: PreviewView) {
            detachCount += 1
            if (attachedPreviewView !== previewView) return
            attachedPreviewView = null
            _sessionState.update {
                it.copy(
                    bindState = CameraBindState.Idle,
                    hasFlashUnit = false,
                    zoomBounds = null,
                )
            }
        }

        override suspend fun bind(request: CameraBindRequest): AppResult<Unit> {
            bindRequests += request
            _sessionState.update {
                it.copy(
                    bindState = CameraBindState.Binding,
                    activeLensFacing = request.lensFacing,
                )
            }

            if (shouldFailNextBind) {
                val failure = bindFailureThrowable
                _sessionState.update {
                    it.copy(
                        bindState = CameraBindState.Error(failure),
                        canSwitchLens = hasBackCamera && hasFrontCamera,
                        hasFlashUnit = false,
                        zoomBounds = null,
                    )
                }
                return AppResult.Error(failure)
            }

            val resolvedLens =
                when {
                    request.lensFacing == CameraLensFacing.BACK && hasBackCamera -> CameraLensFacing.BACK
                    request.lensFacing == CameraLensFacing.FRONT && hasFrontCamera -> CameraLensFacing.FRONT
                    hasBackCamera -> CameraLensFacing.BACK
                    hasFrontCamera -> CameraLensFacing.FRONT
                    else -> {
                        val err = IllegalStateException("No camera available")
                        _sessionState.update { it.copy(bindState = CameraBindState.Error(err)) }
                        return AppResult.Error(err)
                    }
                }

            val hasFlash = if (resolvedLens == CameraLensFacing.BACK) rearHasFlashUnit else frontHasFlashUnit
            val rawBounds = if (resolvedLens == CameraLensFacing.BACK) rearZoomBounds else frontZoomBounds
            val appliedBounds =
                rawBounds?.copy(
                    zoomRatio = request.requestedZoomRatio.coerceIn(rawBounds.minZoomRatio, rawBounds.maxZoomRatio),
                )

            _sessionState.update {
                it.copy(
                    bindState = CameraBindState.Bound,
                    activeLensFacing = resolvedLens,
                    canSwitchLens = hasBackCamera && hasFrontCamera,
                    hasFlashUnit = hasFlash,
                    zoomBounds = appliedBounds,
                )
            }
            return AppResult.Success(Unit)
        }

        override suspend fun unbind() {
            unbindCount += 1
            _sessionState.update {
                it.copy(
                    bindState = CameraBindState.Idle,
                    hasFlashUnit = false,
                    zoomBounds = null,
                )
            }
        }

        override fun setFlashMode(flashMode: CameraFlashMode) {
            flashUpdates += flashMode
        }

        override fun setZoomRatio(zoomRatio: Float) {
            zoomUpdates += zoomRatio
            _sessionState.update { state ->
                val bounds = state.zoomBounds ?: return@update state
                val clamped = zoomRatio.coerceIn(bounds.minZoomRatio, bounds.maxZoomRatio)
                state.copy(zoomBounds = bounds.copy(zoomRatio = clamped))
            }
        }

        override fun startFocusAndMetering(
            x: Float,
            y: Float,
        ) {
            focusTaps += x to y
        }

        override suspend fun captureToFile(
            outputFile: File,
            lensFacing: CameraLensFacing,
            flashMode: CameraFlashMode,
            targetRotation: Int,
        ): AppResult<File> {
            val mirrored = lensFacing == CameraLensFacing.FRONT
            captureInvocations +=
                FakeCaptureInvocation(
                    outputFile = outputFile,
                    lensFacing = lensFacing,
                    flashMode = flashMode,
                    mirroredHorizontally = mirrored,
                    targetRotation = targetRotation,
                )
            captureGate?.await()

            if (shouldFailNextCapture) {
                return AppResult.Error(captureFailureThrowable)
            }

            if (writeValidJpegOnCapture) {
                writeGeneratedJpeg(outputFile, captureWidth, captureHeight, mirrored)
            } else {
                outputFile.parentFile?.mkdirs()
                outputFile.writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte()))
            }
            return AppResult.Success(outputFile)
        }

        private fun writeGeneratedJpeg(
            file: File,
            width: Int,
            height: Int,
            mirroredHorizontally: Boolean,
        ) {
            file.parentFile?.mkdirs()
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            try {
                val canvas = Canvas(bitmap)
                val leftColor = if (mirroredHorizontally) Color.BLUE else Color.RED
                val rightColor = if (mirroredHorizontally) Color.RED else Color.BLUE
                val paint = Paint()
                paint.color = leftColor
                canvas.drawRect(0f, 0f, width / 2f, height.toFloat(), paint)
                paint.color = rightColor
                canvas.drawRect(width / 2f, 0f, width.toFloat(), height.toFloat(), paint)
                FileOutputStream(file).use { out ->
                    check(bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)) {
                        "Failed to write fake camera JPEG"
                    }
                }
            } finally {
                bitmap.recycle()
            }
        }
    }

@Module
@TestInstallIn(
    components = [SingletonComponent::class],
    replaces = [CameraModule::class],
)
abstract class FakeCameraModule {
    @Binds
    @Singleton
    abstract fun bindFakeCameraSessionController(impl: FakeCameraSessionController): CameraSessionController
}
