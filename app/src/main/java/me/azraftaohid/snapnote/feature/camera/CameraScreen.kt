package me.azraftaohid.snapnote.feature.camera

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.azraftaohid.snapnote.R
import me.azraftaohid.snapnote.core.designsystem.ObsidianBackground
import me.azraftaohid.snapnote.core.model.PostCaptureBehavior

@Composable
fun CameraRoute(
    surfaceConnector: CameraPreviewSurfaceConnector,
    onOpenStudio: (draftId: String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenRecentCaptures: () -> Unit,
    viewModel: CameraViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val captureOrientation by rememberCaptureOrientation()
    val currentOnOpenStudio by rememberUpdatedState(onOpenStudio)

    val checkCameraPermission: () -> Pair<Boolean, Boolean> = {
        val granted =
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        val activity = context.findActivity()
        val shouldShowRationale =
            if (!granted && activity != null) {
                ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
            } else {
                false
            }
        granted to shouldShowRationale
    }

    val permissionLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission(),
        ) { granted ->
            val activity = context.findActivity()
            val shouldShowRationale =
                if (!granted && activity != null) {
                    ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
                } else {
                    false
                }
            viewModel.onPermissionResult(granted = granted, shouldShowRationale = shouldShowRationale)
        }

    val photoPickerLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickVisualMedia(),
        ) { uri ->
            if (uri != null) {
                viewModel.onImportPhotoUri(uri.toString())
            }
        }

    LaunchedEffect(Unit) {
        val (granted, shouldShowRationale) = checkCameraPermission()
        viewModel.onPermissionStateEvaluated(granted = granted, shouldShowRationale = shouldShowRationale)
        if (!granted && !uiState.hasAutoPromptedCameraPermission) {
            viewModel.onAutoPermissionPromptLaunched()
            runCatching { permissionLauncher.launch(Manifest.permission.CAMERA) }
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val (granted, shouldShowRationale) = checkCameraPermission()
        viewModel.onResume(
            hasCameraPermission = granted,
            shouldShowRationale = shouldShowRationale,
        )
    }

    LaunchedEffect(uiState.pendingOpenStudioDraftId) {
        val draftId = uiState.pendingOpenStudioDraftId ?: return@LaunchedEffect
        viewModel.onOpenStudioHandled()
        currentOnOpenStudio(draftId)
    }

    var previewView by remember { mutableStateOf<PreviewView?>(null) }

    DisposableEffect(
        previewView,
        lifecycleOwner,
        uiState.hasCameraPermission,
    ) {
        val attached = previewView
        if (attached != null && uiState.hasCameraPermission) {
            surfaceConnector.attachPreviewSurface(attached, lifecycleOwner)
        }
        onDispose {
            if (attached != null) {
                surfaceConnector.detachPreviewSurface(attached)
            }
        }
    }

    LaunchedEffect(
        previewView,
        lifecycleOwner,
        uiState.hasCameraPermission,
        uiState.isSettingsLoaded,
        uiState.lensFacing,
        uiState.sensorBucket,
    ) {
        if (previewView != null && uiState.hasCameraPermission && uiState.isSettingsLoaded) {
            viewModel.onBindCamera()
        }
    }

    CameraScreen(
        uiState = uiState,
        captureOrientation = captureOrientation,
        onPreviewViewAvailable = { view -> previewView = view },
        onRequestPermission = {
            runCatching { permissionLauncher.launch(Manifest.permission.CAMERA) }
        },
        onOpenAppSettings = {
            val intent =
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null),
                )
            runCatching { context.startActivity(intent) }
                .onFailure { viewModel.onOpenAppSettingsFailed() }
        },
        onRetryBind = viewModel::onRetryBind,
        onToggleLens = viewModel::onToggleLens,
        onCycleFlashMode = viewModel::onCycleFlashMode,
        onCycleAspectRatio = viewModel::onCycleAspectRatio,
        onSelectZoom = viewModel::onSelectZoom,
        onTapToFocus = viewModel::onTapToFocus,
        onCapturePhoto = viewModel::onCapturePhoto,
        onImportPhoto = {
            runCatching {
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                )
            }.onFailure {
                viewModel.onImportLaunchFailed()
            }
        },
        onOpenSettings = onOpenSettings,
        onSelectPostCaptureMode = viewModel::onSelectPostCaptureMode,
        onCyclePostCaptureMode = viewModel::onCyclePostCaptureMode,
        onOpenRecentCaptures = onOpenRecentCaptures,
        onSnackbarHandled = viewModel::onSnackbarHandled,
    )
}

@Composable
fun CameraScreen(
    uiState: CameraUiState,
    onPreviewViewAvailable: (PreviewView?) -> Unit,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onRetryBind: () -> Unit,
    onToggleLens: () -> Unit,
    onCycleFlashMode: () -> Unit,
    onCycleAspectRatio: () -> Unit,
    onSelectZoom: (Float) -> Unit,
    onTapToFocus: (x: Float, y: Float) -> Unit,
    onCapturePhoto: (viewportAspectRatio: Float, orientation: CaptureOrientation) -> Unit,
    onImportPhoto: () -> Unit,
    onOpenSettings: () -> Unit,
    onSelectPostCaptureMode: (PostCaptureBehavior) -> Unit,
    onCyclePostCaptureMode: () -> Unit,
    onOpenRecentCaptures: () -> Unit,
    onSnackbarHandled: () -> Unit,
    captureOrientation: CaptureOrientation = CaptureOrientation(),
) {
    val localView = LocalView.current
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val settings = uiState.settings

    val captureFailedMessage = stringResource(R.string.camera_capture_failed_snackbar)
    val importFailedMessage = stringResource(R.string.camera_import_failed_snackbar)
    val openSettingsFailedMessage = stringResource(R.string.camera_open_settings_failed_snackbar)
    val settingsUpdateFailedMessage = stringResource(R.string.settings_update_failed_snackbar)

    LaunchedEffect(uiState.snackbarEvent) {
        val event = uiState.snackbarEvent ?: return@LaunchedEffect
        val message =
            when (event) {
                CameraSnackbarEvent.CAPTURE_FAILED -> captureFailedMessage
                CameraSnackbarEvent.IMPORT_FAILED -> importFailedMessage
                CameraSnackbarEvent.OPEN_SETTINGS_FAILED -> openSettingsFailedMessage
                CameraSnackbarEvent.SETTINGS_UPDATE_FAILED -> settingsUpdateFailedMessage
            }
        snackbarHostState.currentSnackbarData?.dismiss()
        snackbarHostState.showSnackbar(
            message = message,
            duration = SnackbarDuration.Short,
        )
        onSnackbarHandled()
    }

    var showShutterFlash by remember { mutableStateOf(false) }

    var flashToastTriggerId by remember { mutableIntStateOf(0) }
    var showFlashStatusPill by remember { mutableStateOf(false) }
    LaunchedEffect(flashToastTriggerId) {
        if (flashToastTriggerId > 0) {
            showFlashStatusPill = true
            delay(1100)
            showFlashStatusPill = false
        }
    }

    var aspectToastTriggerId by remember { mutableIntStateOf(0) }
    var showAspectStatusPill by remember { mutableStateOf(false) }
    LaunchedEffect(aspectToastTriggerId) {
        if (aspectToastTriggerId > 0) {
            showAspectStatusPill = true
            delay(1100)
            showAspectStatusPill = false
        }
    }

    var focusTapOffset by remember { mutableStateOf<Offset?>(null) }
    var focusTriggerId by remember { mutableIntStateOf(0) }
    val focusRingScale by animateFloatAsState(
        targetValue = if (focusTapOffset != null) 0.68f else 1f,
        animationSpec = tween(durationMillis = 240),
        label = "focus_ring_scale",
    )
    LaunchedEffect(focusTriggerId) {
        if (focusTapOffset != null) {
            delay(880)
            focusTapOffset = null
        }
    }

    var hudRotationTarget by remember { mutableFloatStateOf(captureOrientation.hudRotationDegrees) }
    val desiredHudRotation = captureOrientation.hudRotationDegrees
    LaunchedEffect(desiredHudRotation) {
        hudRotationTarget = nextShortestRotationTarget(hudRotationTarget, desiredHudRotation)
    }
    val hudContentRotation by animateFloatAsState(
        targetValue = hudRotationTarget,
        animationSpec = tween(durationMillis = 250),
        label = "hud_content_rotation",
    )

    val triggerShutter: (Float) -> Unit = { viewportAspectRatio ->
        if (settings.hapticFeedback) {
            localView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        }
        coroutineScope.launch {
            showShutterFlash = true
            delay(65)
            showShutterFlash = false
        }
        onCapturePhoto(viewportAspectRatio, captureOrientation)
    }

    val handleTapFocus: (Offset) -> Unit = { tapOffset ->
        if (settings.hapticFeedback) {
            localView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
        focusTapOffset = tapOffset
        focusTriggerId += 1
        onTapToFocus(tapOffset.x, tapOffset.y)
    }

    val handleCycleAspectRatio: () -> Unit = {
        if (settings.hapticFeedback) {
            localView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
        showFlashStatusPill = false
        onCycleAspectRatio()
        aspectToastTriggerId += 1
    }

    val handleCycleFlashMode: () -> Unit = {
        if (settings.hapticFeedback) {
            localView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
        showAspectStatusPill = false
        onCycleFlashMode()
        flashToastTriggerId += 1
    }

    val handleSelectZoom: (Float) -> Unit = { newZoom ->
        if (settings.hapticFeedback) {
            localView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
        onSelectZoom(newZoom)
    }

    val handleSelectPostCaptureMode: (PostCaptureBehavior) -> Unit = { behavior ->
        if (settings.hapticFeedback && behavior != settings.postCaptureBehavior) {
            localView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
        onSelectPostCaptureMode(behavior)
    }

    val handleCyclePostCaptureMode: () -> Unit = {
        if (settings.hapticFeedback) {
            localView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
        onCyclePostCaptureMode()
    }

    BoxWithConstraints(
        modifier =
            Modifier
                .fillMaxSize()
                .background(ObsidianBackground),
    ) {
        val isLandscapeLayout = maxWidth > maxHeight && maxHeight < 500.dp

        if (isLandscapeLayout) {
            CameraLandscapeLayout(
                uiState = uiState,
                showFlashStatusPill = showFlashStatusPill,
                showAspectStatusPill = showAspectStatusPill,
                focusTapOffset = focusTapOffset,
                focusRingScale = focusRingScale,
                showShutterFlash = showShutterFlash,
                hudContentRotation = hudContentRotation,
                snackbarHostState = snackbarHostState,
                onPreviewViewAvailable = onPreviewViewAvailable,
                onTapFocus = handleTapFocus,
                onCyclePostCaptureMode = handleCyclePostCaptureMode,
                onCycleAspectRatio = handleCycleAspectRatio,
                onCycleFlashMode = handleCycleFlashMode,
                onOpenSettings = onOpenSettings,
                onSelectZoom = handleSelectZoom,
                onRequestPermission = onRequestPermission,
                onOpenAppSettings = onOpenAppSettings,
                onRetryBind = onRetryBind,
                onImportPhoto = onImportPhoto,
                onToggleLens = onToggleLens,
                onOpenRecentCaptures = onOpenRecentCaptures,
                onShutterClick = triggerShutter,
            )
        } else {
            val containerWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val containerHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
            CameraPortraitLayout(
                uiState = uiState,
                maxWidth = maxWidth,
                maxHeight = maxHeight,
                containerWidthPx = containerWidthPx,
                containerHeightPx = containerHeightPx,
                showFlashStatusPill = showFlashStatusPill,
                showAspectStatusPill = showAspectStatusPill,
                focusTapOffset = focusTapOffset,
                focusRingScale = focusRingScale,
                showShutterFlash = showShutterFlash,
                hudContentRotation = hudContentRotation,
                snackbarHostState = snackbarHostState,
                onPreviewViewAvailable = onPreviewViewAvailable,
                onTapFocus = handleTapFocus,
                onSelectPostCaptureMode = handleSelectPostCaptureMode,
                onCycleAspectRatio = handleCycleAspectRatio,
                onCycleFlashMode = handleCycleFlashMode,
                onOpenSettings = onOpenSettings,
                onSelectZoom = handleSelectZoom,
                onRequestPermission = onRequestPermission,
                onOpenAppSettings = onOpenAppSettings,
                onRetryBind = onRetryBind,
                onImportPhoto = onImportPhoto,
                onToggleLens = onToggleLens,
                onOpenRecentCaptures = onOpenRecentCaptures,
                onShutterClick = triggerShutter,
            )
        }
    }
}

private tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
