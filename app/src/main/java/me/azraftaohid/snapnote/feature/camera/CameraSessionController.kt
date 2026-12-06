package me.azraftaohid.snapnote.feature.camera

import androidx.camera.view.PreviewView
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.flow.StateFlow
import me.azraftaohid.snapnote.core.common.AppResult
import java.io.File

enum class CameraLensFacing {
    BACK,
    FRONT,
    ;

    fun toggled(): CameraLensFacing =
        when (this) {
            BACK -> FRONT
            FRONT -> BACK
        }
}

enum class CameraFlashMode {
    OFF,
    ON,
    AUTO,
    ;

    fun next(): CameraFlashMode =
        when (this) {
            OFF -> ON
            ON -> AUTO
            AUTO -> OFF
        }
}

enum class CameraSensorBucket {
    STANDARD_4_3,
    WIDE_16_9,
}

data class CameraZoomBounds(
    val minZoomRatio: Float,
    val maxZoomRatio: Float,
    val zoomRatio: Float,
)

sealed interface CameraBindState {
    data object Idle : CameraBindState

    data object Binding : CameraBindState

    data object Bound : CameraBindState

    data class Error(
        val cause: Throwable? = null,
    ) : CameraBindState
}

data class CameraSessionSnapshot(
    val bindState: CameraBindState = CameraBindState.Idle,
    val activeLensFacing: CameraLensFacing = CameraLensFacing.BACK,
    val canSwitchLens: Boolean = false,
    val hasFlashUnit: Boolean = false,
    val zoomBounds: CameraZoomBounds? = null,
)

data class CameraBindRequest(
    val lensFacing: CameraLensFacing,
    val sensorBucket: CameraSensorBucket,
    val flashMode: CameraFlashMode,
    val requestedZoomRatio: Float,
)

interface CameraPreviewSurfaceConnector {
    fun attachPreviewSurface(
        previewView: PreviewView,
        lifecycleOwner: LifecycleOwner,
    )

    fun detachPreviewSurface(previewView: PreviewView)
}

interface CameraSessionController : CameraPreviewSurfaceConnector {
    val sessionState: StateFlow<CameraSessionSnapshot>

    suspend fun bind(request: CameraBindRequest): AppResult<Unit>

    suspend fun unbind()

    fun setFlashMode(flashMode: CameraFlashMode)

    fun setZoomRatio(zoomRatio: Float)

    fun startFocusAndMetering(
        x: Float,
        y: Float,
    )

    suspend fun captureToFile(
        outputFile: File,
        lensFacing: CameraLensFacing,
        flashMode: CameraFlashMode,
        targetRotation: Int,
    ): AppResult<File>
}
