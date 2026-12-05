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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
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
import me.azraftaohid.snapnote.core.designsystem.ObsidianElevated
import me.azraftaohid.snapnote.core.designsystem.ObsidianSurface
import me.azraftaohid.snapnote.core.designsystem.ShutterAmber
import me.azraftaohid.snapnote.core.designsystem.hudLabelRes
import me.azraftaohid.snapnote.core.designsystem.labelRes
import me.azraftaohid.snapnote.core.designsystem.shortBadgeRes
import me.azraftaohid.snapnote.core.model.CameraAspectRatio
import me.azraftaohid.snapnote.core.model.PostCaptureBehavior
import kotlin.math.roundToInt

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
        if (!granted && !uiState.hasRequestedCameraPermission) {
            viewModel.onPermissionRequested()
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
        uiState.lensFacing,
        uiState.sensorBucket,
        lifecycleOwner,
        uiState.hasCameraPermission,
    ) {
        val attached = previewView
        if (attached != null && uiState.hasCameraPermission) {
            surfaceConnector.attachPreviewSurface(attached, lifecycleOwner)
            viewModel.onBindCamera()
        }
        onDispose {
            if (attached != null) {
                surfaceConnector.detachPreviewSurface(attached)
            }
        }
    }

    CameraScreen(
        uiState = uiState,
        onPreviewViewAvailable = { view -> previewView = view },
        onRequestPermission = {
            viewModel.onPermissionRequested()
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
    onCapturePhoto: (viewportAspectRatio: Float) -> Unit,
    onImportPhoto: () -> Unit,
    onOpenSettings: () -> Unit,
    onCyclePostCaptureMode: () -> Unit,
    onOpenRecentCaptures: () -> Unit,
    onSnackbarHandled: () -> Unit,
) {
    val localView = LocalView.current
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val settings = uiState.settings
    val selectedRatio = settings.cameraAspectRatio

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

    val triggerShutter: (Float) -> Unit = { viewportAspectRatio ->
        if (settings.hapticFeedback) {
            localView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        }
        coroutineScope.launch {
            showShutterFlash = true
            delay(65)
            showShutterFlash = false
        }
        onCapturePhoto(viewportAspectRatio)
    }

    BoxWithConstraints(
        modifier =
            Modifier
                .fillMaxSize()
                .background(ObsidianBackground),
    ) {
        val isLandscapeLayout = maxWidth > maxHeight && maxHeight < 500.dp

        if (isLandscapeLayout) {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    CameraTopHudBar(
                        uiState = uiState,
                        showFlashStatusPill = showFlashStatusPill,
                        showAspectStatusPill = showAspectStatusPill,
                        compactVertical = true,
                        onCyclePostCaptureMode = onCyclePostCaptureMode,
                        onCycleAspectRatio = {
                            if (settings.hapticFeedback) {
                                localView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            }
                            showFlashStatusPill = false
                            onCycleAspectRatio()
                            aspectToastTriggerId += 1
                        },
                        onCycleFlashMode = {
                            if (settings.hapticFeedback) {
                                localView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            }
                            showAspectStatusPill = false
                            onCycleFlashMode()
                            flashToastTriggerId += 1
                        },
                        onOpenSettings = onOpenSettings,
                    )
                }

                val stageAspectRatioRef = remember { floatArrayOf(16f / 9f) }

                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BoxWithConstraints(
                        modifier =
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .windowInsetsPadding(
                                    WindowInsets.navigationBars
                                        .only(WindowInsetsSides.Bottom + WindowInsetsSides.Start)
                                        .union(WindowInsets.displayCutout.only(WindowInsetsSides.Start)),
                                ),
                    ) {
                        val stageWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                        val stageHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                        stageAspectRatioRef[0] = stageWidthPx / stageHeightPx

                        ViewfinderFrame(
                            uiState = uiState,
                            selectedRatio = selectedRatio,
                            maxWidth = maxWidth,
                            maxHeight = maxHeight,
                            containerWidthPx = stageWidthPx,
                            containerHeightPx = stageHeightPx,
                            focusTapOffset = focusTapOffset,
                            focusRingScale = focusRingScale,
                            showShutterFlash = showShutterFlash,
                            onPreviewViewAvailable = onPreviewViewAvailable,
                            onTapFocus = { tapOffset ->
                                if (settings.hapticFeedback) {
                                    localView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                }
                                focusTapOffset = tapOffset
                                focusTriggerId += 1
                                onTapToFocus(tapOffset.x, tapOffset.y)
                            },
                        )

                        Column(
                            modifier =
                                Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            CameraSnackbarHost(
                                snackbarHostState = snackbarHostState,
                                modifier = Modifier.padding(bottom = 6.dp),
                            )

                            ZoomTogglePill(
                                zoomOptions = uiState.supportedZoomOptions,
                                currentZoom = uiState.selectedZoomRatio,
                                enabled =
                                    uiState.hasCameraPermission &&
                                        uiState.bindState == CameraBindState.Bound &&
                                        !uiState.isBusy,
                                onSelectZoom = { newZoom ->
                                    if (settings.hapticFeedback) {
                                        localView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    }
                                    onSelectZoom(newZoom)
                                },
                            )
                        }

                        if (!uiState.hasCameraPermission || uiState.bindState is CameraBindState.Error) {
                            Box(
                                modifier =
                                    Modifier
                                        .fillMaxSize()
                                        .verticalScroll(rememberScrollState())
                                        .padding(horizontal = 12.dp, vertical = 4.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CameraStatusOverlayCard(
                                    uiState = uiState,
                                    compact = true,
                                    onRequestPermission = onRequestPermission,
                                    onOpenAppSettings = onOpenAppSettings,
                                    onRetryBind = onRetryBind,
                                )
                            }
                        }
                    }

                    LandscapeRightControlDeck(
                        uiState = uiState,
                        postCaptureBehavior = settings.postCaptureBehavior,
                        onImportPhoto = onImportPhoto,
                        onToggleLens = onToggleLens,
                        onOpenRecentCaptures = onOpenRecentCaptures,
                        onShutterClick = { triggerShutter(stageAspectRatioRef[0]) },
                    )
                }
            }
        } else {
            val containerWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val containerHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
            val viewportAspectRatio = containerWidthPx / containerHeightPx

            // 1. Framed WYSIWYG Viewfinder Viewport
            ViewfinderFrame(
                uiState = uiState,
                selectedRatio = selectedRatio,
                maxWidth = maxWidth,
                maxHeight = maxHeight,
                containerWidthPx = containerWidthPx,
                containerHeightPx = containerHeightPx,
                focusTapOffset = focusTapOffset,
                focusRingScale = focusRingScale,
                showShutterFlash = showShutterFlash,
                onPreviewViewAvailable = onPreviewViewAvailable,
                onTapFocus = { tapOffset ->
                    if (settings.hapticFeedback) {
                        localView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    focusTapOffset = tapOffset
                    focusTriggerId += 1
                    onTapToFocus(tapOffset.x, tapOffset.y)
                },
            )

            // Top and bottom vignette gradients for crisp HUD legibility
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent),
                            ),
                        ),
            )
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(230.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.86f)),
                            ),
                        ),
            )

            // 2. Top Viewfinder HUD Bar (statusBars + displayCutout)
            CameraTopHudBar(
                uiState = uiState,
                showFlashStatusPill = showFlashStatusPill,
                showAspectStatusPill = showAspectStatusPill,
                compactVertical = false,
                modifier = Modifier.align(Alignment.TopCenter),
                onCyclePostCaptureMode = onCyclePostCaptureMode,
                onCycleAspectRatio = {
                    if (settings.hapticFeedback) {
                        localView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    showFlashStatusPill = false
                    onCycleAspectRatio()
                    aspectToastTriggerId += 1
                },
                onCycleFlashMode = {
                    if (settings.hapticFeedback) {
                        localView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    showAspectStatusPill = false
                    onCycleFlashMode()
                    flashToastTriggerId += 1
                },
                onOpenSettings = onOpenSettings,
            )

            // 3. Bottom Shutter Deck (single bottom inset strategy: navigationBarsPadding)
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CameraSnackbarHost(
                    snackbarHostState = snackbarHostState,
                    modifier = Modifier.padding(bottom = 8.dp),
                )

                if (settings.showWorkflowHints) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color(0xCC12151E),
                        modifier = Modifier.padding(bottom = 12.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier =
                                    Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(ShutterAmber),
                            )
                            Text(
                                text =
                                    stringResource(
                                        when (settings.postCaptureBehavior) {
                                            PostCaptureBehavior.INSTANT_TEXT -> R.string.camera_hint_instant_text
                                            PostCaptureBehavior.FREEHAND_SKETCH -> R.string.camera_hint_freehand_sketch
                                            PostCaptureBehavior.ASK_EVERY_TIME -> R.string.camera_hint_ask_every_time
                                        },
                                    ),
                                style = MaterialTheme.typography.bodyMedium,
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.92f),
                            )
                        }
                    }
                }

                ZoomTogglePill(
                    zoomOptions = uiState.supportedZoomOptions,
                    currentZoom = uiState.selectedZoomRatio,
                    enabled =
                        uiState.hasCameraPermission &&
                            uiState.bindState == CameraBindState.Bound &&
                            !uiState.isBusy,
                    onSelectZoom = { newZoom ->
                        if (settings.hapticFeedback) {
                            localView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        }
                        onSelectZoom(newZoom)
                    },
                    modifier = Modifier.padding(bottom = 14.dp),
                )

                Row(
                    modifier =
                        Modifier
                            .widthIn(max = 500.dp)
                            .fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        HudCircleIconButton(
                            icon = Icons.Default.PhotoLibrary,
                            contentDescription = stringResource(R.string.import_from_gallery),
                            active = false,
                            sizeDp = 54,
                            enabled = !uiState.isBusy,
                            testTag = "import_photo_button",
                            onClick = onImportPhoto,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.camera_action_import),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.8f),
                        )
                    }

                    ShutterReleaseButton(
                        postCaptureBehavior = settings.postCaptureBehavior,
                        isCapturing = uiState.isCapturing,
                        enabled = uiState.canCapture,
                        onClick = { triggerShutter(viewportAspectRatio) },
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            HudCircleIconButton(
                                icon = Icons.Default.Cameraswitch,
                                contentDescription = stringResource(R.string.switch_camera),
                                active = false,
                                sizeDp = 54,
                                enabled = uiState.canSwitchLens && !uiState.isBusy,
                                testTag = "switch_camera_lens_button",
                                onClick = onToggleLens,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.camera_action_flip),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.8f),
                            )
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            SnapsBadgedButton(
                                savedSnapCount = uiState.savedSnapCount,
                                sizeDp = 54,
                                onClick = onOpenRecentCaptures,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.camera_action_snaps),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.8f),
                            )
                        }
                    }
                }
            }

            // 4. Permission or Bind Error overlay positioned clear of top HUD & bottom shutter deck
            if (!uiState.hasCameraPermission || uiState.bindState is CameraBindState.Error) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .displayCutoutPadding()
                            .padding(top = 72.dp, bottom = 184.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CameraStatusOverlayCard(
                        uiState = uiState,
                        compact = false,
                        onRequestPermission = onRequestPermission,
                        onOpenAppSettings = onOpenAppSettings,
                        onRetryBind = onRetryBind,
                    )
                }
            }
        }
    }
}

@Composable
private fun BoxScope.ViewfinderFrame(
    uiState: CameraUiState,
    selectedRatio: CameraAspectRatio,
    maxWidth: androidx.compose.ui.unit.Dp,
    maxHeight: androidx.compose.ui.unit.Dp,
    containerWidthPx: Float,
    containerHeightPx: Float,
    focusTapOffset: Offset?,
    focusRingScale: Float,
    showShutterFlash: Boolean,
    onPreviewViewAvailable: (PreviewView?) -> Unit,
    onTapFocus: (Offset) -> Unit,
) {
    val density = LocalDensity.current
    val viewportAspectRatio = containerWidthPx / containerHeightPx
    val targetAspectRatio = selectedRatio.targetWidthOverHeight(containerWidthPx, containerHeightPx)

    val (targetFrameWidthDp, targetFrameHeightDp) =
        if (selectedRatio == CameraAspectRatio.FULL) {
            maxWidth to maxHeight
        } else {
            if (targetAspectRatio > viewportAspectRatio) {
                val w = maxWidth
                val h = w / targetAspectRatio
                w to h
            } else {
                val h = maxHeight
                val w = h * targetAspectRatio
                w to h
            }
        }

    val animatedFrameWidth by animateDpAsState(
        targetValue = targetFrameWidthDp,
        animationSpec = tween(durationMillis = 220),
        label = "viewfinder_frame_width",
    )
    val animatedFrameHeight by animateDpAsState(
        targetValue = targetFrameHeightDp,
        animationSpec = tween(durationMillis = 220),
        label = "viewfinder_frame_height",
    )

    val isLetterboxed = selectedRatio != CameraAspectRatio.FULL

    Box(
        modifier =
            Modifier
                .align(Alignment.Center)
                .size(width = animatedFrameWidth, height = animatedFrameHeight)
                .then(
                    if (isLetterboxed) {
                        Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(4.dp))
                    } else {
                        Modifier
                    },
                ).pointerInput(uiState.bindState) {
                    detectTapGestures(
                        onTap = { tapOffset ->
                            if (uiState.bindState == CameraBindState.Bound) {
                                onTapFocus(tapOffset)
                            }
                        },
                    )
                }.testTag("viewfinder_frame_container"),
    ) {
        if (uiState.hasCameraPermission) {
            AndroidView(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .testTag("camera_preview_view"),
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        implementationMode = PreviewView.ImplementationMode.PERFORMANCE
                        onPreviewViewAvailable(this)
                    }
                },
                update = { view ->
                    onPreviewViewAvailable(view)
                },
            )
        } else {
            LaunchedEffect(Unit) {
                onPreviewViewAvailable(null)
            }
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(ObsidianSurface),
            )
        }

        if (uiState.hasCameraPermission && uiState.bindState is CameraBindState.Error) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(ObsidianSurface.copy(alpha = 0.92f)),
            )
        }

        if (uiState.settings.showCompositionGrid &&
            uiState.hasCameraPermission &&
            uiState.bindState == CameraBindState.Bound
        ) {
            CompositionGridOverlay(modifier = Modifier.fillMaxSize())
        }

        if (focusTapOffset != null) {
            val baseSizeDp = 64.dp
            val ringSizePx = with(density) { (baseSizeDp * focusRingScale).toPx() }
            Box(
                modifier =
                    Modifier
                        .align(Alignment.TopStart)
                        .offset {
                            IntOffset(
                                x = (focusTapOffset.x - ringSizePx / 2f).roundToInt(),
                                y = (focusTapOffset.y - ringSizePx / 2f).roundToInt(),
                            )
                        }.size(baseSizeDp * focusRingScale)
                        .border(2.dp, ShutterAmber, CircleShape)
                        .testTag("focus_reticle_ring"),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(ShutterAmber),
                )
            }
        }

        AnimatedVisibility(
            visible = showShutterFlash,
            enter = fadeIn(tween(30)),
            exit = fadeOut(tween(120)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(Color.White.copy(alpha = 0.85f)),
            )
        }
    }
}

@Composable
private fun CameraTopHudBar(
    uiState: CameraUiState,
    showFlashStatusPill: Boolean,
    showAspectStatusPill: Boolean,
    compactVertical: Boolean,
    onCyclePostCaptureMode: () -> Unit,
    onCycleAspectRatio: () -> Unit,
    onCycleFlashMode: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val settings = uiState.settings
    val selectedRatio = settings.cameraAspectRatio

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = 16.dp, vertical = if (compactVertical) 6.dp else 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier =
                Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = ObsidianSurface.copy(alpha = 0.88f),
                border = BorderStroke(1.5.dp, ShutterAmber),
                modifier =
                    Modifier
                        .widthIn(min = 138.dp)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(50))
                        .clickable(role = Role.Button, onClick = onCyclePostCaptureMode)
                        .testTag("post_capture_mode_pill"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector =
                            when (settings.postCaptureBehavior) {
                                PostCaptureBehavior.INSTANT_TEXT -> Icons.Default.TextFields
                                PostCaptureBehavior.FREEHAND_SKETCH -> Icons.Default.Brush
                                PostCaptureBehavior.ASK_EVERY_TIME -> Icons.Default.TouchApp
                            },
                        contentDescription = null,
                        tint = ShutterAmber,
                        modifier = Modifier.size(17.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(settings.postCaptureBehavior.shortBadgeRes()),
                        style = MaterialTheme.typography.labelMedium,
                        fontSize = 11.sp,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val aspectCd =
                    stringResource(
                        R.string.aspect_ratio_cd_format,
                        stringResource(selectedRatio.labelRes()),
                    )
                HudAspectRatioButton(
                    label = stringResource(selectedRatio.hudLabelRes()),
                    contentDescription = aspectCd,
                    highlightBorder = selectedRatio != CameraAspectRatio.RATIO_4_3,
                    testTag = "toggle_aspect_ratio_button",
                    onClick = onCycleAspectRatio,
                )

                val effectiveFlashMode = uiState.effectiveFlashMode
                val flashContentDescription =
                    if (!uiState.isFlashAvailable) {
                        stringResource(R.string.flash_unavailable_cd)
                    } else {
                        when (uiState.flashMode) {
                            CameraFlashMode.ON -> stringResource(R.string.flash_mode_on_cd)
                            CameraFlashMode.AUTO -> stringResource(R.string.flash_mode_auto_cd)
                            CameraFlashMode.OFF -> stringResource(R.string.flash_mode_off_cd)
                        }
                    }

                HudCircleIconButton(
                    icon =
                        when (effectiveFlashMode) {
                            CameraFlashMode.ON -> Icons.Default.FlashOn
                            CameraFlashMode.AUTO -> Icons.Default.FlashAuto
                            CameraFlashMode.OFF -> Icons.Default.FlashOff
                        },
                    contentDescription = flashContentDescription,
                    active = uiState.isFlashAvailable && effectiveFlashMode != CameraFlashMode.OFF,
                    enabled = uiState.isFlashAvailable,
                    testTag = "toggle_flash_button",
                    onClick = onCycleFlashMode,
                )

                HudCircleIconButton(
                    icon = Icons.Default.Settings,
                    contentDescription = stringResource(R.string.open_settings),
                    active = false,
                    testTag = "open_settings_button",
                    onClick = onOpenSettings,
                )
            }
        }

        AnimatedVisibility(
            visible = showFlashStatusPill && uiState.isFlashAvailable && !showAspectStatusPill,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(240)),
        ) {
            val effectiveFlashMode = uiState.effectiveFlashMode
            Surface(
                shape = RoundedCornerShape(50),
                color = ObsidianSurface.copy(alpha = 0.9f),
                border =
                    BorderStroke(
                        1.dp,
                        if (effectiveFlashMode != CameraFlashMode.OFF) {
                            ShutterAmber.copy(alpha = 0.7f)
                        } else {
                            Color.White.copy(alpha = 0.2f)
                        },
                    ),
                modifier =
                    Modifier
                        .padding(top = 6.dp)
                        .testTag("flash_status_pill"),
            ) {
                Text(
                    text =
                        when (effectiveFlashMode) {
                            CameraFlashMode.ON -> stringResource(R.string.flash_status_on)
                            CameraFlashMode.AUTO -> stringResource(R.string.flash_status_auto)
                            CameraFlashMode.OFF -> stringResource(R.string.flash_status_off)
                        },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color =
                        if (effectiveFlashMode != CameraFlashMode.OFF) {
                            ShutterAmber
                        } else {
                            Color.White.copy(alpha = 0.85f)
                        },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }

        AnimatedVisibility(
            visible = showAspectStatusPill,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(240)),
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = ObsidianSurface.copy(alpha = 0.9f),
                border = BorderStroke(1.dp, ShutterAmber.copy(alpha = 0.7f)),
                modifier =
                    Modifier
                        .padding(top = 6.dp)
                        .testTag("aspect_ratio_status_pill"),
            ) {
                Text(
                    text =
                        stringResource(
                            R.string.aspect_ratio_status_format,
                            stringResource(selectedRatio.hudLabelRes()),
                        ),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = ShutterAmber,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun LandscapeRightControlDeck(
    uiState: CameraUiState,
    postCaptureBehavior: PostCaptureBehavior,
    onImportPhoto: () -> Unit,
    onToggleLens: () -> Unit,
    onOpenRecentCaptures: () -> Unit,
    onShutterClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxHeight()
                .windowInsetsPadding(
                    WindowInsets.navigationBars
                        .only(WindowInsetsSides.Bottom + WindowInsetsSides.End)
                        .union(WindowInsets.displayCutout.only(WindowInsetsSides.End)),
                ).padding(start = 6.dp, end = 12.dp, top = 4.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            HudCircleIconButton(
                icon = Icons.Default.PhotoLibrary,
                contentDescription = stringResource(R.string.import_from_gallery),
                active = false,
                sizeDp = 48,
                enabled = !uiState.isBusy,
                testTag = "import_photo_button",
                onClick = onImportPhoto,
            )

            HudCircleIconButton(
                icon = Icons.Default.Cameraswitch,
                contentDescription = stringResource(R.string.switch_camera),
                active = false,
                sizeDp = 48,
                enabled = uiState.canSwitchLens && !uiState.isBusy,
                testTag = "switch_camera_lens_button",
                onClick = onToggleLens,
            )

            SnapsBadgedButton(
                savedSnapCount = uiState.savedSnapCount,
                sizeDp = 48,
                onClick = onOpenRecentCaptures,
            )
        }

        ShutterReleaseButton(
            postCaptureBehavior = postCaptureBehavior,
            isCapturing = uiState.isCapturing,
            enabled = uiState.canCapture,
            onClick = onShutterClick,
        )
    }
}

@Composable
private fun SnapsBadgedButton(
    savedSnapCount: Int,
    sizeDp: Int,
    onClick: () -> Unit,
) {
    BadgedBox(
        badge = {
            if (savedSnapCount > 0) {
                Badge(
                    containerColor = ShutterAmber,
                    contentColor = Color.Black,
                ) {
                    Text("$savedSnapCount")
                }
            }
        },
    ) {
        HudCircleIconButton(
            icon = Icons.Default.Collections,
            contentDescription = stringResource(R.string.open_gallery_drawer),
            active = false,
            sizeDp = sizeDp,
            highlightBorder = savedSnapCount > 0,
            testTag = "open_recent_snaps_button",
            onClick = onClick,
        )
    }
}

@Composable
private fun CameraStatusOverlayCard(
    uiState: CameraUiState,
    compact: Boolean,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onRetryBind: () -> Unit,
) {
    if (!uiState.hasCameraPermission) {
        CameraPermissionCard(
            permanentlyDenied = uiState.permissionStatus == CameraPermissionStatus.PERMANENTLY_DENIED,
            onRequestPermission = onRequestPermission,
            onOpenAppSettings = onOpenAppSettings,
            compact = compact,
        )
    } else if (uiState.bindState is CameraBindState.Error) {
        CameraBindErrorCard(
            onRetry = onRetryBind,
            compact = compact,
        )
    }
}

@Composable
private fun CameraSnackbarHost(
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    SnackbarHost(
        hostState = snackbarHostState,
        modifier = modifier,
    ) { data ->
        Snackbar(
            snackbarData = data,
            containerColor = ObsidianElevated,
            contentColor = Color.White,
            actionColor = ShutterAmber,
            shape = RoundedCornerShape(14.dp),
        )
    }
}

private tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
