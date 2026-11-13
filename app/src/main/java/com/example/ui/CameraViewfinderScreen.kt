package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.view.HapticFeedbackConstants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.PostCaptureBehavior
import com.example.data.SavedSnapItem
import com.example.data.SnapNoteSettings
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ShutterAmber
import com.example.ui.theme.StudioCyan
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun CameraViewfinderScreen(
    settings: SnapNoteSettings,
    studioSampleBitmap: Bitmap,
    useStudioBackdrop: Boolean,
    savedSnaps: List<SavedSnapItem>,
    onFrameCaptured: (Bitmap) -> Unit,
    onImportUri: (android.net.Uri) -> Unit,
    onOpenSettings: () -> Unit,
    onCyclePostCaptureMode: () -> Unit,
    onToggleStudioBackdrop: () -> Unit,
    onOpenRecentDrawer: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val localView = LocalView.current
    val coroutineScope = rememberCoroutineScope()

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

    // Request camera permission automatically on first launch if not granted
    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            runCatching {
                permissionLauncher.launch(Manifest.permission.CAMERA)
            }
        }
    }

    var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    var flashMode by remember { mutableIntStateOf(ImageCapture.FLASH_MODE_OFF) }
    var showShutterFlash by remember { mutableStateOf(false) }
    var cameraBindFailed by remember { mutableStateOf(false) }

    val previewViewRef = remember { mutableStateOf<PreviewView?>(null) }

    val triggerCapture = {
        if (settings.hapticFeedback) {
            localView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        }
        coroutineScope.launch {
            showShutterFlash = true
            delay(65)
            showShutterFlash = false
        }
        val liveBitmap = if (hasCameraPermission && !useStudioBackdrop && !cameraBindFailed) {
            runCatching { previewViewRef.value?.bitmap }.getOrNull()
        } else {
            null
        }
        val capturedFrame = if (liveBitmap != null && liveBitmap.width > 16 && liveBitmap.height > 16) {
            liveBitmap
        } else {
            studioSampleBitmap.copy(Bitmap.Config.ARGB_8888, false)
        }
        onFrameCaptured(capturedFrame)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBackground)
    ) {
        // 1. Live CameraX Viewfinder OR High-Res Studio Scene Backdrop
        if (hasCameraPermission && !useStudioBackdrop && !cameraBindFailed) {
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

            DisposableEffect(lensFacing, flashMode, hasCameraPermission, useStudioBackdrop) {
                val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
                val executor = ContextCompat.getMainExecutor(context)
                val listener = Runnable {
                    runCatching {
                        val cameraProvider = cameraProviderFuture.get()
                        val preview = Preview.Builder().build().also {
                            it.surfaceProvider = previewViewRef.value?.surfaceProvider
                        }
                        val imageCapture = ImageCapture.Builder()
                            .setFlashMode(flashMode)
                            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                            .build()

                        val selector = CameraSelector.Builder()
                            .requireLensFacing(lensFacing)
                            .build()

                        cameraProvider.unbindAll()
                        cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            selector,
                            preview,
                            imageCapture
                        )
                        cameraBindFailed = false
                    }.onFailure {
                        cameraBindFailed = true
                    }
                }
                cameraProviderFuture.addListener(listener, executor)
                onDispose {
                    runCatching {
                        if (cameraProviderFuture.isDone) {
                            cameraProviderFuture.get().unbindAll()
                        }
                    }
                }
            }
        } else {
            // Studio Sample Viewfinder Scene so capture works 100% reliably in emulators & without camera hardware
            Image(
                bitmap = studioSampleBitmap.asImageBitmap(),
                contentDescription = "Studio viewfinder scene",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("studio_sample_viewfinder")
            )
        }

        // 2. Architectural Composition Grid & Corner Reticles
        if (settings.showCompositionGrid) {
            CompositionGridOverlay(modifier = Modifier.fillMaxSize())
        }

        // Subtle top and bottom vignette gradients for crisp HUD legibility
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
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
                    .fillMaxWidth()
                    .widthIn(max = 640.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Active Post-Capture Behavior Badge (Fixed 148.dp width & 46.dp height for 100% consistent size across all modes)
                Surface(
                    shape = RoundedCornerShape(50),
                    color = ObsidianSurface.copy(alpha = 0.88f),
                    border = androidx.compose.foundation.BorderStroke(1.5.dp, ShutterAmber),
                    modifier = Modifier
                        .width(148.dp)
                        .height(46.dp)
                        .clip(RoundedCornerShape(50))
                        .clickable { onCyclePostCaptureMode() }
                        .testTag("post_capture_mode_pill")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp),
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
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = settings.postCaptureBehavior.shortBadge,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }

                // Right HUD Controls: Flash, Studio Backdrop Toggle, Settings Activity (All strictly 46.dp round circles)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HudCircleIconButton(
                        icon = when (flashMode) {
                            ImageCapture.FLASH_MODE_ON -> Icons.Default.FlashOn
                            ImageCapture.FLASH_MODE_AUTO -> Icons.Default.FlashAuto
                            else -> Icons.Default.FlashOff
                        },
                        contentDescription = stringResource(R.string.toggle_flash),
                        active = flashMode != ImageCapture.FLASH_MODE_OFF,
                        testTag = "toggle_flash_button",
                        onClick = {
                            flashMode = when (flashMode) {
                                ImageCapture.FLASH_MODE_OFF -> ImageCapture.FLASH_MODE_ON
                                ImageCapture.FLASH_MODE_ON -> ImageCapture.FLASH_MODE_AUTO
                                else -> ImageCapture.FLASH_MODE_OFF
                            }
                        }
                    )

                    HudCircleIconButton(
                        icon = Icons.Default.Wallpaper,
                        contentDescription = stringResource(R.string.use_studio_canvas),
                        active = useStudioBackdrop || !hasCameraPermission,
                        testTag = "toggle_studio_scene_button",
                        onClick = onToggleStudioBackdrop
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

        // 4. Bottom Shutter Deck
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
                    modifier = Modifier.padding(bottom = 18.dp)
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

            // Main Camera Controls Row: Import Photo | Shutter Button | Switch Lens / Recent Snaps
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 500.dp),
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
                    onClick = triggerCapture
                )

                // Right: Recent Snaps Drawer & Lens Flip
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
                            onClick = {
                                lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                                    CameraSelector.LENS_FACING_FRONT
                                } else {
                                    CameraSelector.LENS_FACING_BACK
                                }
                            }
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
                                onClick = onOpenRecentDrawer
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

        // 5. Crisp Shutter Flash Overlay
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
}

@Composable
private fun ShutterReleaseButton(
    postCaptureBehavior: PostCaptureBehavior,
    onClick: () -> Unit
) {
    val scale by animateFloatAsState(targetValue = 1f, label = "shutter_scale")
    Box(
        modifier = Modifier
            .size(84.dp)
            .clip(CircleShape)
            .border(width = 4.dp, color = ShutterAmber, shape = CircleShape)
            .padding(6.dp)
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFFFFB36B), ShutterAmber)
                )
            )
            .clickable(onClick = onClick)
            .testTag("capture_shutter_button"),
        contentAlignment = Alignment.Center
    ) {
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

@Composable
private fun HudCircleIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    active: Boolean,
    testTag: String,
    sizeDp: Int = 46,
    highlightBorder: Boolean = false,
    onClick: () -> Unit
) {
    val bgColor = if (active) ShutterAmber else ObsidianSurface.copy(alpha = 0.85f)
    val borderColor = when {
        active || highlightBorder -> ShutterAmber
        else -> Color.White.copy(alpha = 0.25f)
    }
    Box(
        modifier = Modifier
            .requiredSize(sizeDp.dp)
            .clip(CircleShape)
            .background(bgColor, CircleShape)
            .border(width = 1.dp, color = borderColor, shape = CircleShape)
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (active) Color(0xFF140B00) else Color.White,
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
