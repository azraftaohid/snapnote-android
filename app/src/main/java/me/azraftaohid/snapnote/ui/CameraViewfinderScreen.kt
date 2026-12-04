package me.azraftaohid.snapnote.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.view.HapticFeedbackConstants
import android.view.Surface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import me.azraftaohid.snapnote.R
import me.azraftaohid.snapnote.core.designsystem.hudLabelRes
import me.azraftaohid.snapnote.core.designsystem.labelRes
import me.azraftaohid.snapnote.core.designsystem.shortBadgeRes
import me.azraftaohid.snapnote.core.model.CameraAspectRatio
import me.azraftaohid.snapnote.core.model.PostCaptureBehavior
import me.azraftaohid.snapnote.core.model.SavedSnapItem
import me.azraftaohid.snapnote.core.model.SnapNoteSettings
import me.azraftaohid.snapnote.ui.theme.ObsidianBackground
import me.azraftaohid.snapnote.ui.theme.ObsidianSurface
import me.azraftaohid.snapnote.ui.theme.ShutterAmber
import me.azraftaohid.snapnote.ui.theme.StudioCyan
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun CameraViewfinderScreen(
    settings: SnapNoteSettings,
    studioSampleBitmap: Bitmap,
    savedSnaps: List<SavedSnapItem>,
    lensFacing: Int,
    flashMode: Int,
    zoomRatio: Float,
    hasRequestedCameraPermission: Boolean,
    onToggleLens: () -> Unit,
    onCycleFlashMode: () -> Unit,
    onCycleAspectRatio: () -> Unit,
    onSelectZoom: (Float) -> Unit,
    onCameraPermissionRequested: () -> Unit,
    onFrameCaptured: (Bitmap) -> Unit,
    onImportUri: (android.net.Uri) -> Unit,
    onOpenSettings: () -> Unit,
    onCyclePostCaptureMode: () -> Unit,
    onOpenRecentCaptures: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val localView = LocalView.current
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }
    val captureExecutor = remember { Executors.newSingleThreadExecutor() }

    var isViewfinderActive by remember { mutableStateOf(true) }
    DisposableEffect(Unit) {
        onDispose {
            isViewfinderActive = false
            captureExecutor.shutdown()
        }
    }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onImportUri(uri)
        }
    }

    // Request camera permission automatically at most once per session so returning from Recent Captures never re-nags
    LaunchedEffect(hasCameraPermission, hasRequestedCameraPermission) {
        if (!hasCameraPermission && !hasRequestedCameraPermission) {
            onCameraPermissionRequested()
            runCatching {
                permissionLauncher.launch(Manifest.permission.CAMERA)
            }
        }
    }

    val animatedStudioZoom by animateFloatAsState(
        targetValue = zoomRatio,
        animationSpec = tween(durationMillis = 220),
        label = "studio_zoom"
    )
    var showShutterFlash by remember { mutableStateOf(false) }
    var isCapturing by remember { mutableStateOf(false) }
    var cameraBindFailed by remember { mutableStateOf(false) }
    var activeCamera by remember { mutableStateOf<Camera?>(null) }
    var activeImageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var hasHardwareFlashUnit by remember { mutableStateOf(false) }

    val currentFlashMode by rememberUpdatedState(flashMode)
    val currentZoomRatio by rememberUpdatedState(zoomRatio)
    val currentOnFrameCaptured by rememberUpdatedState(onFrameCaptured)

    // Authoritative flash availability: hardware query when camera is bound, rear-lens heuristic in fallback/test mode
    val isFlashAvailable = if (activeCamera != null) {
        hasHardwareFlashUnit
    } else {
        lensFacing == CameraSelector.LENS_FACING_BACK
    }
    val effectiveFlashMode = if (isFlashAvailable) flashMode else ImageCapture.FLASH_MODE_OFF

    // Dynamically sync ImageCapture flash mode without rebinding the camera session, and strictly keep continuous torch OFF
    LaunchedEffect(effectiveFlashMode, activeImageCapture, activeCamera) {
        activeImageCapture?.flashMode = effectiveFlashMode
        runCatching { activeCamera?.cameraControl?.enableTorch(false) }
    }

    // Brief status badge feedback when the user toggles flash mode or aspect ratio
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

    // Tap-to-focus reticle state (in framed viewport coordinates)
    var focusTapOffset by remember { mutableStateOf<Offset?>(null) }
    var focusTriggerId by remember { mutableIntStateOf(0) }
    val focusRingScale by animateFloatAsState(
        targetValue = if (focusTapOffset != null) 0.68f else 1f,
        animationSpec = tween(durationMillis = 240),
        label = "focus_ring_scale"
    )

    LaunchedEffect(focusTriggerId) {
        if (focusTapOffset != null) {
            delay(880)
            focusTapOffset = null
        }
    }

    val previewViewRef = remember { mutableStateOf<PreviewView?>(null) }

    val pulseShutterFeedback: () -> Unit = {
        coroutineScope.launch {
            showShutterFlash = true
            delay(65)
            showShutterFlash = false
        }
    }

    val onViewfinderTap: (Offset) -> Unit = { tapOffset ->
        if (settings.hapticFeedback) {
            localView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
        focusTapOffset = tapOffset
        focusTriggerId += 1
        val previewView = previewViewRef.value
        val camera = activeCamera
        if (previewView != null && camera != null) {
            runCatching {
                val point = previewView.meteringPointFactory.createPoint(tapOffset.x, tapOffset.y)
                val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
                    .setAutoCancelDuration(3, TimeUnit.SECONDS)
                    .build()
                camera.cameraControl.startFocusAndMetering(action)
            }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBackground)
    ) {
        val containerWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val containerHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val selectedRatio = settings.cameraAspectRatio
        val targetAspectRatio = selectedRatio.targetWidthOverHeight(containerWidthPx, containerHeightPx)
        val currentTargetAspectRatio by rememberUpdatedState(targetAspectRatio)

        // Compute framed letterbox dimensions matching the exact captured area
        val (targetFrameWidthDp, targetFrameHeightDp) = if (selectedRatio == CameraAspectRatio.FULL) {
            maxWidth to maxHeight
        } else {
            val containerRatio = containerWidthPx / containerHeightPx
            if (targetAspectRatio > containerRatio) {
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
            label = "viewfinder_frame_width"
        )
        val animatedFrameHeight by animateDpAsState(
            targetValue = targetFrameHeightDp,
            animationSpec = tween(durationMillis = 220),
            label = "viewfinder_frame_height"
        )

        val buildFallbackBitmap: (Float) -> Bitmap = { aspectRatio ->
            val liveBitmap = if (hasCameraPermission && !cameraBindFailed) {
                runCatching { previewViewRef.value?.bitmap }.getOrNull()
            } else {
                null
            }
            val rawFrame = if (liveBitmap != null && liveBitmap.width > 16 && liveBitmap.height > 16) {
                liveBitmap
            } else if (zoomRatio > 1.05f) {
                val srcW = studioSampleBitmap.width
                val srcH = studioSampleBitmap.height
                val cropW = (srcW / zoomRatio).roundToInt().coerceIn(64, srcW)
                val cropH = (srcH / zoomRatio).roundToInt().coerceIn(64, srcH)
                val startX = ((srcW - cropW) / 2).coerceAtLeast(0)
                val startY = ((srcH - cropH) / 2).coerceAtLeast(0)
                runCatching {
                    val cropped = Bitmap.createBitmap(studioSampleBitmap, startX, startY, cropW, cropH)
                    Bitmap.createScaledBitmap(cropped, srcW, srcH, true)
                }.getOrElse {
                    studioSampleBitmap.copy(Bitmap.Config.ARGB_8888, false)
                }
            } else {
                studioSampleBitmap.copy(Bitmap.Config.ARGB_8888, false)
            }
            cropBitmapToAspectRatio(rawFrame, aspectRatio, recycleSourceIfCropped = rawFrame !== studioSampleBitmap)
        }

        val triggerCapture: () -> Unit = triggerCapture@{
            if (isCapturing) return@triggerCapture
            if (settings.hapticFeedback) {
                localView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            }

            val captureTargetRatio = currentTargetAspectRatio
            val imageCapture = activeImageCapture
            if (hasCameraPermission && !cameraBindFailed && imageCapture != null) {
                isCapturing = true
                val captureLensFacing = lensFacing
                val targetRotation = previewViewRef.value?.display?.rotation ?: Surface.ROTATION_0
                imageCapture.targetRotation = targetRotation
                imageCapture.flashMode = effectiveFlashMode
                // Ensure torch stays off so FLASH_MODE_AUTO accurately meters ambient darkness
                runCatching { activeCamera?.cameraControl?.enableTorch(false) }

                imageCapture.takePicture(
                    captureExecutor,
                    object : ImageCapture.OnImageCapturedCallback() {
                        override fun onCaptureStarted() {
                            mainExecutor.execute {
                                if (isViewfinderActive) {
                                    pulseShutterFeedback()
                                }
                            }
                        }

                        override fun onCaptureSuccess(image: ImageProxy) {
                            val processed = try {
                                imageProxyToOrientedBitmap(
                                    image = image,
                                    mirrorHorizontally = captureLensFacing == CameraSelector.LENS_FACING_FRONT,
                                    targetAspectRatio = captureTargetRatio
                                )
                            } finally {
                                image.close()
                            }

                            mainExecutor.execute {
                                if (!isViewfinderActive) return@execute
                                isCapturing = false
                                currentOnFrameCaptured(processed ?: buildFallbackBitmap(captureTargetRatio))
                            }
                        }

                        override fun onError(exception: ImageCaptureException) {
                            mainExecutor.execute {
                                if (!isViewfinderActive) return@execute
                                isCapturing = false
                                pulseShutterFeedback()
                                currentOnFrameCaptured(buildFallbackBitmap(captureTargetRatio))
                            }
                        }
                    }
                )
            } else {
                pulseShutterFeedback()
                currentOnFrameCaptured(buildFallbackBitmap(captureTargetRatio))
            }
        }

        // 1. Framed WYSIWYG Viewfinder Viewport (Letterboxed over ObsidianBackground for 4:3, 16:9, 1:1; edge-to-edge for Full)
        val isLetterboxed = selectedRatio != CameraAspectRatio.FULL
        val useWideSensorBucket = selectedRatio.usesWideSensorBucket

        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(width = animatedFrameWidth, height = animatedFrameHeight)
                .then(
                    if (isLetterboxed) {
                        Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(4.dp))
                    } else {
                        Modifier
                    }
                )
                .pointerInput(hasCameraPermission, cameraBindFailed) {
                    detectTapGestures(onTap = onViewfinderTap)
                }
                .testTag("viewfinder_frame_container")
        ) {
            if (hasCameraPermission && !cameraBindFailed) {
                AndroidView(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("camera_preview_view"),
                    factory = { ctx ->
                        PreviewView(ctx).apply {
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                            previewViewRef.value = this
                        }
                    },
                    update = { previewView ->
                        previewViewRef.value = previewView
                    }
                )

                // Keyed on lensFacing, permission, and native sensor aspect bucket (4:3 vs 16:9) so
                // flash toggles and same-bucket ratio switches (4:3 <-> 1:1, 16:9 <-> Full) never rebind
                DisposableEffect(lensFacing, hasCameraPermission, useWideSensorBucket) {
                    var isDisposed = false
                    val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
                    val listener = Runnable {
                        if (isDisposed) return@Runnable
                        runCatching {
                            val cameraProvider = cameraProviderFuture.get()
                            if (isDisposed) return@runCatching
                            val displayRotation = previewViewRef.value?.display?.rotation ?: Surface.ROTATION_0
                            val resolutionSelector = ResolutionSelector.Builder()
                                .setAspectRatioStrategy(
                                    if (useWideSensorBucket) {
                                        AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY
                                    } else {
                                        AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
                                    }
                                )
                                .build()

                            val preview = Preview.Builder()
                                .setResolutionSelector(resolutionSelector)
                                .setTargetRotation(displayRotation)
                                .build()
                                .also {
                                    it.surfaceProvider = previewViewRef.value?.surfaceProvider
                                }
                            val imageCapture = ImageCapture.Builder()
                                .setResolutionSelector(resolutionSelector)
                                .setFlashMode(ImageCapture.FLASH_MODE_OFF)
                                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                                .setTargetRotation(displayRotation)
                                .build()

                            val selector = CameraSelector.Builder()
                                .requireLensFacing(lensFacing)
                                .build()

                            cameraProvider.unbindAll()
                            val boundCamera = cameraProvider.bindToLifecycle(
                                lifecycleOwner,
                                selector,
                                preview,
                                imageCapture
                            )
                            val flashSupported = runCatching {
                                boundCamera.cameraInfo.hasFlashUnit()
                            }.getOrDefault(false)
                            imageCapture.flashMode = if (flashSupported) {
                                currentFlashMode
                            } else {
                                ImageCapture.FLASH_MODE_OFF
                            }
                            runCatching { boundCamera.cameraControl.enableTorch(false) }
                            runCatching { boundCamera.cameraControl.setZoomRatio(currentZoomRatio) }

                            activeCamera = boundCamera
                            activeImageCapture = imageCapture
                            hasHardwareFlashUnit = flashSupported
                            cameraBindFailed = false
                        }.onFailure {
                            activeCamera = null
                            activeImageCapture = null
                            hasHardwareFlashUnit = false
                            cameraBindFailed = true
                        }
                    }
                    cameraProviderFuture.addListener(listener, mainExecutor)
                    onDispose {
                        isDisposed = true
                        isCapturing = false
                        activeCamera = null
                        activeImageCapture = null
                        hasHardwareFlashUnit = false
                        runCatching {
                            if (cameraProviderFuture.isDone) {
                                cameraProviderFuture.get().unbindAll()
                            }
                        }
                    }
                }
            } else {
                // Studio Sample Viewfinder Scene cropped identically inside the framed viewport
                Image(
                    bitmap = studioSampleBitmap.asImageBitmap(),
                    contentDescription = "Studio viewfinder scene",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer(
                            scaleX = animatedStudioZoom,
                            scaleY = animatedStudioZoom
                        )
                        .testTag("studio_sample_viewfinder")
                )
            }

            // 2. Architectural Composition Grid clipped strictly to the active capture frame
            if (settings.showCompositionGrid) {
                CompositionGridOverlay(modifier = Modifier.fillMaxSize())
            }

            // 2b. Animated Tap-to-Focus Amber Reticle Ring (exact PreviewView-local coordinates)
            val currentFocusTap = focusTapOffset
            if (currentFocusTap != null) {
                val baseSizeDp = 64.dp
                val ringSizePx = with(density) { (baseSizeDp * focusRingScale).toPx() }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset {
                            IntOffset(
                                x = (currentFocusTap.x - ringSizePx / 2f).roundToInt(),
                                y = (currentFocusTap.y - ringSizePx / 2f).roundToInt()
                            )
                        }
                        .size(baseSizeDp * focusRingScale)
                        .border(2.dp, ShutterAmber, CircleShape)
                        .testTag("focus_reticle_ring"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(ShutterAmber)
                    )
                }
            }

            // 2c. Crisp Shutter Flash Overlay constrained to the captured frame
            AnimatedVisibility(
                visible = showShutterFlash,
                enter = fadeIn(tween(30)),
                exit = fadeOut(tween(120)),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.White.copy(alpha = 0.85f))
                )
            }
        }

        // Subtle top and bottom vignette gradients for crisp HUD legibility over tall/full frames
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(230.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.86f))
                    )
                )
        )

        // 3. Top Viewfinder HUD Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .align(Alignment.TopCenter),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Active Post-Capture Behavior Badge
                Surface(
                    shape = RoundedCornerShape(50),
                    color = ObsidianSurface.copy(alpha = 0.88f),
                    border = androidx.compose.foundation.BorderStroke(1.5.dp, ShutterAmber),
                    modifier = Modifier
                        .width(138.dp)
                        .height(48.dp)
                        .clip(RoundedCornerShape(50))
                        .clickable { onCyclePostCaptureMode() }
                        .testTag("post_capture_mode_pill")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = when (settings.postCaptureBehavior) {
                                PostCaptureBehavior.INSTANT_TEXT -> Icons.Default.TextFields
                                PostCaptureBehavior.FREEHAND_SKETCH -> Icons.Default.Brush
                                PostCaptureBehavior.ASK_EVERY_TIME -> Icons.Default.TouchApp
                            },
                            contentDescription = null,
                            tint = ShutterAmber,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(settings.postCaptureBehavior.shortBadgeRes()),
                            style = MaterialTheme.typography.labelMedium,
                            fontSize = 11.sp,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }

                // Right HUD Controls: Aspect Ratio, Flash & Settings (all 48.dp accessible circles)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val aspectCd = stringResource(
                        R.string.aspect_ratio_cd_format,
                        stringResource(selectedRatio.labelRes())
                    )
                    HudAspectRatioButton(
                        label = stringResource(selectedRatio.hudLabelRes()),
                        contentDescription = aspectCd,
                        highlightBorder = selectedRatio != CameraAspectRatio.RATIO_4_3,
                        testTag = "toggle_aspect_ratio_button",
                        onClick = {
                            if (settings.hapticFeedback) {
                                localView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            }
                            showFlashStatusPill = false
                            onCycleAspectRatio()
                            aspectToastTriggerId += 1
                        }
                    )

                    val flashContentDescription = if (!isFlashAvailable) {
                        stringResource(R.string.flash_unavailable_cd)
                    } else {
                        when (flashMode) {
                            ImageCapture.FLASH_MODE_ON -> stringResource(R.string.flash_mode_on_cd)
                            ImageCapture.FLASH_MODE_AUTO -> stringResource(R.string.flash_mode_auto_cd)
                            else -> stringResource(R.string.flash_mode_off_cd)
                        }
                    }

                    HudCircleIconButton(
                        icon = when (effectiveFlashMode) {
                            ImageCapture.FLASH_MODE_ON -> Icons.Default.FlashOn
                            ImageCapture.FLASH_MODE_AUTO -> Icons.Default.FlashAuto
                            else -> Icons.Default.FlashOff
                        },
                        contentDescription = flashContentDescription,
                        active = isFlashAvailable && effectiveFlashMode != ImageCapture.FLASH_MODE_OFF,
                        enabled = isFlashAvailable,
                        testTag = "toggle_flash_button",
                        onClick = {
                            if (settings.hapticFeedback) {
                                localView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            }
                            showAspectStatusPill = false
                            onCycleFlashMode()
                            flashToastTriggerId += 1
                        }
                    )

                    HudCircleIconButton(
                        icon = Icons.Default.Settings,
                        contentDescription = stringResource(R.string.open_settings),
                        active = false,
                        testTag = "open_settings_button",
                        onClick = onOpenSettings
                    )
                }
            }

            // Brief flash mode confirmation pill on toggle
            AnimatedVisibility(
                visible = showFlashStatusPill && isFlashAvailable && !showAspectStatusPill,
                enter = fadeIn(tween(120)),
                exit = fadeOut(tween(240))
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = ObsidianSurface.copy(alpha = 0.9f),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (effectiveFlashMode != ImageCapture.FLASH_MODE_OFF) ShutterAmber.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.2f)
                    ),
                    modifier = Modifier
                        .padding(top = 10.dp)
                        .testTag("flash_status_pill")
                ) {
                    Text(
                        text = when (effectiveFlashMode) {
                            ImageCapture.FLASH_MODE_ON -> stringResource(R.string.flash_status_on)
                            ImageCapture.FLASH_MODE_AUTO -> stringResource(R.string.flash_status_auto)
                            else -> stringResource(R.string.flash_status_off)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (effectiveFlashMode != ImageCapture.FLASH_MODE_OFF) ShutterAmber else Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            // Brief aspect ratio confirmation pill on toggle
            AnimatedVisibility(
                visible = showAspectStatusPill,
                enter = fadeIn(tween(120)),
                exit = fadeOut(tween(240))
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = ObsidianSurface.copy(alpha = 0.9f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, ShutterAmber.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .padding(top = 10.dp)
                        .testTag("aspect_ratio_status_pill")
                ) {
                    Text(
                        text = stringResource(
                            R.string.aspect_ratio_status_format,
                            stringResource(selectedRatio.hudLabelRes())
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = ShutterAmber,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            // Optional compact permission chip if camera permission was denied
            if (!hasCameraPermission) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xE61A1E29),
                    border = androidx.compose.foundation.BorderStroke(1.dp, StudioCyan.copy(alpha = 0.6f))
                ) {
                    Row(
                        modifier = Modifier
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PhotoCamera,
                            contentDescription = null,
                            tint = StudioCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Studio Test Canvas active. Grant camera for live lens.",
                            style = MaterialTheme.typography.bodyMedium,
                            fontSize = 12.sp,
                            color = Color.White,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Button(
                            onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = StudioCyan,
                                contentColor = Color(0xFF001F2E)
                            ),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                horizontal = 12.dp,
                                vertical = 4.dp
                            ),
                            modifier = Modifier
                                .height(32.dp)
                                .testTag("grant_camera_permission_button")
                        ) {
                            Text(
                                text = stringResource(R.string.grant_camera_permission),
                                style = MaterialTheme.typography.labelMedium,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
        }

        // 4. Bottom Shutter Deck + 1x/2x Zoom Pill
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (settings.showWorkflowHints) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color(0xCC12151E),
                    modifier = Modifier.padding(bottom = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(ShutterAmber)
                        )
                        Text(
                            text = when (settings.postCaptureBehavior) {
                                PostCaptureBehavior.INSTANT_TEXT ->
                                    "Capture → Opens Keyboard & Text Input Immediately on Frame"
                                PostCaptureBehavior.FREEHAND_SKETCH ->
                                    "Capture → Opens Freehand Sketch Brush Immediately on Frame"
                                PostCaptureBehavior.ASK_EVERY_TIME ->
                                    "Capture → Opens Floating Tool Selector on Frame"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.92f)
                        )
                    }
                }
            }

            // 1.0x / 2.0x Optical/Digital Zoom Pill
            ZoomTogglePill(
                currentZoom = zoomRatio,
                onSelectZoom = { newZoom ->
                    if (settings.hapticFeedback) {
                        localView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    onSelectZoom(newZoom)
                    runCatching {
                        activeCamera?.cameraControl?.setZoomRatio(newZoom)
                    }
                },
                modifier = Modifier.padding(bottom = 14.dp)
            )

            // Main Camera Controls Row: Import Photo | Shutter Button | Switch Lens / Recent Snaps
            Row(
                modifier = Modifier
                    .widthIn(max = 500.dp)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left: Import Photo from Gallery (Zero-Permission Photo Picker)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    HudCircleIconButton(
                        icon = Icons.Default.PhotoLibrary,
                        contentDescription = stringResource(R.string.import_from_gallery),
                        active = false,
                        sizeDp = 54,
                        testTag = "import_photo_button",
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Import",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.8f)
                    )
                }

                // Center: Tactile Leica-Amber Shutter Button
                ShutterReleaseButton(
                    postCaptureBehavior = settings.postCaptureBehavior,
                    isCapturing = isCapturing,
                    onClick = triggerCapture
                )

                // Right: Recent Snaps Gallery & Lens Flip
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        HudCircleIconButton(
                            icon = Icons.Default.Cameraswitch,
                            contentDescription = stringResource(R.string.switch_camera),
                            active = false,
                            sizeDp = 54,
                            testTag = "switch_camera_lens_button",
                            onClick = onToggleLens
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Flip",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        BadgedBox(
                            badge = {
                                if (savedSnaps.isNotEmpty()) {
                                    Badge(
                                        containerColor = ShutterAmber,
                                        contentColor = Color.Black
                                    ) {
                                        Text("${savedSnaps.size}")
                                    }
                                }
                            }
                        ) {
                            HudCircleIconButton(
                                icon = Icons.Default.Collections,
                                contentDescription = stringResource(R.string.open_gallery_drawer),
                                active = false,
                                sizeDp = 54,
                                highlightBorder = savedSnaps.isNotEmpty(),
                                testTag = "open_recent_snaps_button",
                                onClick = onOpenRecentCaptures
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Snaps",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                    }
                }
            }
        }
    }
}

private fun cropBitmapToAspectRatio(
    source: Bitmap,
    targetWidthOverHeight: Float,
    recycleSourceIfCropped: Boolean
): Bitmap {
    val srcW = source.width
    val srcH = source.height
    if (srcW <= 2 || srcH <= 2 || targetWidthOverHeight <= 0f) return source

    val currentRatio = srcW.toFloat() / srcH.toFloat()
    if (abs(currentRatio - targetWidthOverHeight) <= 0.01f) {
        return source
    }

    val cropW: Int
    val cropH: Int
    if (currentRatio > targetWidthOverHeight) {
        cropH = srcH
        cropW = (srcH * targetWidthOverHeight).roundToInt().coerceIn(1, srcW)
    } else {
        cropW = srcW
        cropH = (srcW / targetWidthOverHeight).roundToInt().coerceIn(1, srcH)
    }

    val startX = ((srcW - cropW) / 2).coerceAtLeast(0)
    val startY = ((srcH - cropH) / 2).coerceAtLeast(0)
    return runCatching {
        val cropped = Bitmap.createBitmap(source, startX, startY, cropW, cropH)
        if (recycleSourceIfCropped && cropped !== source) {
            source.recycle()
        }
        cropped
    }.getOrDefault(source)
}

private fun imageProxyToOrientedBitmap(
    image: ImageProxy,
    mirrorHorizontally: Boolean,
    targetAspectRatio: Float,
    maxDimensionPx: Int = 2048
): Bitmap? {
    val rawBitmap = runCatching { image.toBitmap() }.getOrNull() ?: return null
    val rotationDegrees = image.imageInfo.rotationDegrees
    val width = rawBitmap.width
    val height = rawBitmap.height
    if (width <= 0 || height <= 0) {
        rawBitmap.recycle()
        return null
    }

    // Step 1: Rotate upright & apply front-camera mirror
    val uprightBitmap = if (rotationDegrees != 0 || mirrorHorizontally) {
        val orientMatrix = Matrix().apply {
            if (rotationDegrees != 0) {
                postRotate(rotationDegrees.toFloat())
            }
            if (mirrorHorizontally) {
                postScale(-1f, 1f)
            }
        }
        runCatching {
            val rotated = Bitmap.createBitmap(rawBitmap, 0, 0, width, height, orientMatrix, true)
            if (rotated !== rawBitmap) {
                rawBitmap.recycle()
            }
            rotated
        }.getOrElse { rawBitmap }
    } else {
        rawBitmap
    }

    // Step 2: Center-crop upright frame to match the exact framed viewfinder aspect ratio (WYSIWYG)
    val aspectCropped = cropBitmapToAspectRatio(
        source = uprightBitmap,
        targetWidthOverHeight = targetAspectRatio,
        recycleSourceIfCropped = true
    )

    // Step 3: Cap longest side to maxDimensionPx to prevent Canvas lag / OOM on high-MP sensors
    val finalW = aspectCropped.width
    val finalH = aspectCropped.height
    val maxSide = maxOf(finalW, finalH)
    if (maxSide <= maxDimensionPx) {
        return aspectCropped
    }

    val scale = maxDimensionPx.toFloat() / maxSide.toFloat()
    val scaledW = (finalW * scale).roundToInt().coerceAtLeast(1)
    val scaledH = (finalH * scale).roundToInt().coerceAtLeast(1)
    return runCatching {
        val scaled = Bitmap.createScaledBitmap(aspectCropped, scaledW, scaledH, true)
        if (scaled !== aspectCropped) {
            aspectCropped.recycle()
        }
        scaled
    }.getOrElse { aspectCropped }
}

@Composable
private fun HudAspectRatioButton(
    label: String,
    contentDescription: String,
    highlightBorder: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val borderColor = if (highlightBorder) ShutterAmber else Color.White.copy(alpha = 0.25f)
    Box(
        modifier = Modifier
            .requiredSize(48.dp)
            .clip(CircleShape)
            .background(ObsidianSurface.copy(alpha = 0.85f), CircleShape)
            .border(width = 1.dp, color = borderColor, shape = CircleShape)
            .semantics { this.contentDescription = contentDescription }
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = if (highlightBorder) ShutterAmber else Color.White,
            maxLines = 1
        )
    }
}

@Composable
private fun ZoomTogglePill(
    currentZoom: Float,
    onSelectZoom: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = ObsidianSurface.copy(alpha = 0.88f),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
        modifier = modifier.testTag("zoom_toggle_pill")
    ) {
        Row(
            modifier = Modifier.padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val options = listOf(1f to "1.0x", 2f to "2.0x")
            options.forEach { (zoomVal, label) ->
                val isSelected = abs(currentZoom - zoomVal) < 0.1f
                Box(
                    modifier = Modifier
                        .width(46.dp)
                        .height(28.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (isSelected) ShutterAmber else Color.Transparent)
                        .clickable { onSelectZoom(zoomVal) }
                        .semantics { selected = isSelected }
                        .testTag("zoom_option_${label.replace(".", "_")}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (isSelected) Color(0xFF140B00) else Color.White.copy(alpha = 0.85f)
                    )
                }
            }
        }
    }
}

@Composable
private fun ShutterReleaseButton(
    postCaptureBehavior: PostCaptureBehavior,
    isCapturing: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(84.dp)
            .clip(CircleShape)
            .border(
                width = 4.dp,
                color = if (isCapturing) ShutterAmber.copy(alpha = 0.5f) else ShutterAmber,
                shape = CircleShape
            )
            .padding(6.dp)
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    colors = if (isCapturing) {
                        listOf(Color(0xFFFFB36B).copy(alpha = 0.7f), ShutterAmber.copy(alpha = 0.7f))
                    } else {
                        listOf(Color(0xFFFFB36B), ShutterAmber)
                    }
                )
            )
            .clickable(enabled = !isCapturing, onClick = onClick)
            .testTag("capture_shutter_button"),
        contentAlignment = Alignment.Center
    ) {
        if (isCapturing) {
            CircularProgressIndicator(
                color = Color(0xFF140B00),
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(26.dp)
            )
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = when (postCaptureBehavior) {
                        PostCaptureBehavior.INSTANT_TEXT -> Icons.Default.TextFields
                        PostCaptureBehavior.FREEHAND_SKETCH -> Icons.Default.Brush
                        PostCaptureBehavior.ASK_EVERY_TIME -> Icons.Default.PhotoCamera
                    },
                    contentDescription = stringResource(R.string.capture_photo),
                    tint = Color(0xFF140B00),
                    modifier = Modifier.size(28.dp)
                )
                Text(
                    text = when (postCaptureBehavior) {
                        PostCaptureBehavior.INSTANT_TEXT -> "SNAP+TEXT"
                        PostCaptureBehavior.FREEHAND_SKETCH -> "SNAP+DRAW"
                        PostCaptureBehavior.ASK_EVERY_TIME -> "CAPTURE"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF140B00)
                )
            }
        }
    }
}

@Composable
private fun HudCircleIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    active: Boolean,
    testTag: String,
    sizeDp: Int = 48,
    enabled: Boolean = true,
    highlightBorder: Boolean = false,
    onClick: () -> Unit
) {
    val bgColor = when {
        !enabled -> ObsidianSurface.copy(alpha = 0.45f)
        active -> ShutterAmber
        else -> ObsidianSurface.copy(alpha = 0.85f)
    }
    val borderColor = when {
        !enabled -> Color.White.copy(alpha = 0.12f)
        active || highlightBorder -> ShutterAmber
        else -> Color.White.copy(alpha = 0.25f)
    }
    val iconTint = when {
        !enabled -> Color.White.copy(alpha = 0.32f)
        active -> Color(0xFF140B00)
        else -> Color.White
    }
    Box(
        modifier = Modifier
            .requiredSize(sizeDp.dp)
            .clip(CircleShape)
            .background(bgColor, CircleShape)
            .border(width = 1.dp, color = borderColor, shape = CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun CompositionGridOverlay(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val lineColor = Color.White.copy(alpha = 0.18f)
        val stroke = 1.dp.toPx()

        // Rule of thirds vertical lines
        drawLine(
            color = lineColor,
            start = Offset(w / 3f, 0f),
            end = Offset(w / 3f, h),
            strokeWidth = stroke
        )
        drawLine(
            color = lineColor,
            start = Offset(2f * w / 3f, 0f),
            end = Offset(2f * w / 3f, h),
            strokeWidth = stroke
        )

        // Rule of thirds horizontal lines
        drawLine(
            color = lineColor,
            start = Offset(0f, h / 3f),
            end = Offset(w, h / 3f),
            strokeWidth = stroke
        )
        drawLine(
            color = lineColor,
            start = Offset(0f, 2f * h / 3f),
            end = Offset(w, 2f * h / 3f),
            strokeWidth = stroke
        )

        // Center crosshair reticle
        val cx = w / 2f
        val cy = h / 2f
        val arm = 14.dp.toPx()
        val reticleColor = Color(0xFFFF8A2B).copy(alpha = 0.55f)
        drawLine(
            color = reticleColor,
            start = Offset(cx - arm, cy),
            end = Offset(cx + arm, cy),
            strokeWidth = 1.5.dp.toPx()
        )
        drawLine(
            color = reticleColor,
            start = Offset(cx, cy - arm),
            end = Offset(cx, cy + arm),
            strokeWidth = 1.5.dp.toPx()
        )
    }
}
