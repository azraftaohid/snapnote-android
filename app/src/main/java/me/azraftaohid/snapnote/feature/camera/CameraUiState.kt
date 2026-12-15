package me.azraftaohid.snapnote.feature.camera

import me.azraftaohid.snapnote.core.model.SnapNoteSettings
import java.io.File

enum class CameraPermissionStatus {
    GRANTED,
    REQUESTABLE,
    PERMANENTLY_DENIED,
}

enum class CameraSnackbarEvent {
    CAPTURE_FAILED,
    IMPORT_FAILED,
    OPEN_SETTINGS_FAILED,
    SETTINGS_UPDATE_FAILED,
}

data class CameraUiState(
    val settings: SnapNoteSettings = SnapNoteSettings(),
    val isSettingsLoaded: Boolean = false,
    val savedSnapCount: Int = 0,
    val latestSnapRenderFile: File? = null,
    val permissionStatus: CameraPermissionStatus = CameraPermissionStatus.REQUESTABLE,
    val hasRequestedCameraPermission: Boolean = false,
    val hasAutoPromptedCameraPermission: Boolean = false,
    val bindState: CameraBindState = CameraBindState.Idle,
    val lensFacing: CameraLensFacing = CameraLensFacing.BACK,
    val flashMode: CameraFlashMode = CameraFlashMode.OFF,
    val canSwitchLens: Boolean = false,
    val hasFlashUnit: Boolean = false,
    val zoomBounds: CameraZoomBounds? = null,
    val selectedZoomRatio: Float = 1f,
    val supportedZoomOptions: List<Float> = listOf(1f),
    val isCapturing: Boolean = false,
    val isImporting: Boolean = false,
    val pendingOpenStudioDraftId: String? = null,
    val snackbarEvent: CameraSnackbarEvent? = null,
) {
    val hasCameraPermission: Boolean
        get() = permissionStatus == CameraPermissionStatus.GRANTED

    val isBusy: Boolean
        get() = isCapturing || isImporting

    val isFlashAvailable: Boolean
        get() = hasFlashUnit

    val effectiveFlashMode: CameraFlashMode
        get() = if (isFlashAvailable) flashMode else CameraFlashMode.OFF

    val sensorBucket: CameraSensorBucket
        get() =
            if (settings.cameraAspectRatio.usesWideSensorBucket) {
                CameraSensorBucket.WIDE_16_9
            } else {
                CameraSensorBucket.STANDARD_4_3
            }

    val canCapture: Boolean
        get() = hasCameraPermission && bindState == CameraBindState.Bound && !isBusy
}
