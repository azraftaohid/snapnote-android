package me.azraftaohid.snapnote.feature.camera

import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.azraftaohid.snapnote.R
import me.azraftaohid.snapnote.core.designsystem.HairlineBorder
import me.azraftaohid.snapnote.core.designsystem.ObsidianElevated
import me.azraftaohid.snapnote.core.designsystem.ObsidianSurfaceVariant
import me.azraftaohid.snapnote.core.designsystem.ShutterAmber
import me.azraftaohid.snapnote.core.designsystem.SurfaceScrim
import me.azraftaohid.snapnote.core.designsystem.TextPrimaryDark
import me.azraftaohid.snapnote.core.designsystem.TextSecondaryDark
import me.azraftaohid.snapnote.core.model.PostCaptureBehavior

@Composable
internal fun BoxScope.CameraPortraitLayout(
    uiState: CameraUiState,
    maxWidth: Dp,
    maxHeight: Dp,
    containerWidthPx: Float,
    containerHeightPx: Float,
    showFlashStatusPill: Boolean,
    showAspectStatusPill: Boolean,
    focusTapOffset: Offset?,
    focusRingScale: Float,
    showShutterFlash: Boolean,
    hudContentRotation: Float,
    snackbarHostState: SnackbarHostState,
    onPreviewViewAvailable: (PreviewView?) -> Unit,
    onTapFocus: (Offset) -> Unit,
    onSelectPostCaptureMode: (PostCaptureBehavior) -> Unit,
    onCycleAspectRatio: () -> Unit,
    onCycleFlashMode: () -> Unit,
    onOpenSettings: () -> Unit,
    onSelectZoom: (Float) -> Unit,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onRetryBind: () -> Unit,
    onImportPhoto: () -> Unit,
    onToggleLens: () -> Unit,
    onOpenRecentCaptures: () -> Unit,
    onShutterClick: (Float) -> Unit,
) {
    val settings = uiState.settings
    val viewportAspectRatio = containerWidthPx / containerHeightPx
    val animatedFrameSize =
        rememberAnimatedViewfinderFrameSize(
            selectedRatio = settings.cameraAspectRatio,
            maxWidth = maxWidth,
            maxHeight = maxHeight,
            containerWidthPx = containerWidthPx,
            containerHeightPx = containerHeightPx,
        )

    // Measured height of the bottom controls deck (including the nav-bar inset) so the status card can clear it.
    var bottomControlsHeightPx by remember { mutableIntStateOf(0) }

    // 1. Framed WYSIWYG Viewfinder Viewport
    ViewfinderFrame(
        uiState = uiState,
        selectedRatio = settings.cameraAspectRatio,
        frameSize = animatedFrameSize,
        focusTapOffset = focusTapOffset,
        focusRingScale = focusRingScale,
        showShutterFlash = showShutterFlash,
        onPreviewViewAvailable = onPreviewViewAvailable,
        onTapFocus = onTapFocus,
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
                .height(260.dp)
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
        hudContentRotation = hudContentRotation,
        modifier = Modifier.align(Alignment.TopCenter),
        onImportPhoto = onImportPhoto,
        onCycleAspectRatio = onCycleAspectRatio,
        onCycleFlashMode = onCycleFlashMode,
        onOpenSettings = onOpenSettings,
    )

    // 3. Floating Zoom/Snackbar + Persistent Bottom Controls Deck
    PortraitZoomAndControlsOverlay(
        animatedFrameHeight = animatedFrameSize.height,
        floatingZoomContent = {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                        .padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CameraSnackbarHost(
                    snackbarHostState = snackbarHostState,
                    modifier = Modifier.padding(bottom = 8.dp),
                )

                ZoomTogglePill(
                    zoomOptions = uiState.supportedZoomOptions,
                    currentZoom = uiState.selectedZoomRatio,
                    enabled =
                        uiState.hasCameraPermission &&
                            uiState.bindState == CameraBindState.Bound &&
                            !uiState.isBusy,
                    contentRotationDegrees = hudContentRotation,
                    onSelectZoom = onSelectZoom,
                )
            }
        },
        persistentControlsContent = {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .onSizeChanged { bottomControlsHeightPx = it.height }
                        .navigationBarsPadding()
                        .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                        .padding(start = 20.dp, end = 20.dp, bottom = 16.dp)
                        .testTag("camera_portrait_bottom_controls"),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (settings.showWorkflowHints) {
                    WorkflowHintPill(
                        postCaptureBehavior = settings.postCaptureBehavior,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }

                PostCaptureModeRail(
                    selected = settings.postCaptureBehavior,
                    onSelect = onSelectPostCaptureMode,
                    modifier = Modifier.padding(bottom = 10.dp),
                )

                // Symmetrical 3-slot shutter deck: Recent snaps | Shutter | Flip lens.
                Row(
                    modifier =
                        Modifier
                            .widthIn(max = 500.dp)
                            .fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        SnapsThumbnailButton(
                            latestRenderFile = uiState.latestSnapRenderFile,
                            savedSnapCount = uiState.savedSnapCount,
                            contentRotationDegrees = hudContentRotation,
                            onClick = onOpenRecentCaptures,
                        )
                    }

                    ShutterReleaseButton(
                        postCaptureBehavior = settings.postCaptureBehavior,
                        isCapturing = uiState.isCapturing,
                        enabled = uiState.canCapture,
                        contentRotationDegrees = hudContentRotation,
                        onClick = { onShutterClick(viewportAspectRatio) },
                    )

                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        FlipLensButton(
                            enabled = uiState.canSwitchLens && !uiState.isBusy,
                            contentRotationDegrees = hudContentRotation,
                            onClick = onToggleLens,
                        )
                    }
                }
            }
        },
    )

    // 4. Permission or Bind Error overlay positioned clear of top HUD & bottom shutter deck
    if (!uiState.hasCameraPermission || uiState.bindState is CameraBindState.Error) {
        val density = LocalDensity.current
        // Static fallback (plus nav-bar inset) until the deck is measured; the measured height already includes it.
        val fallbackClearance =
            WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() +
                if (settings.showWorkflowHints) StatusCardClearanceWithHints else StatusCardClearance
        val measuredClearance = with(density) { bottomControlsHeightPx.toDp() } + StatusCardControlsGap
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(
                        WindowInsets.statusBars
                            .union(WindowInsets.navigationBars)
                            .union(WindowInsets.displayCutout)
                            .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                    ).padding(top = 72.dp, bottom = maxOf(measuredClearance, fallbackClearance)),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier =
                    Modifier
                        .verticalScroll(rememberScrollState())
                        .testTag("camera_status_overlay_scroll"),
                horizontalAlignment = Alignment.CenterHorizontally,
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

private val StatusCardClearance = 184.dp
private val StatusCardClearanceWithHints = 204.dp
private val StatusCardControlsGap = 12.dp

@Composable
internal fun FlipLensButton(
    enabled: Boolean,
    contentRotationDegrees: Float,
    onClick: () -> Unit,
) {
    HudCircleIconButton(
        icon = Icons.Default.Cameraswitch,
        contentDescription = stringResource(R.string.switch_camera),
        active = false,
        sizeDp = DECK_SIDE_CONTROL_DP,
        visualSizeDp = DECK_SIDE_CONTROL_DP,
        containerColor = ObsidianSurfaceVariant,
        enabled = enabled,
        contentRotationDegrees = contentRotationDegrees,
        testTag = "switch_camera_lens_button",
        onClick = onClick,
    )
}

@Composable
private fun WorkflowHintPill(
    postCaptureBehavior: PostCaptureBehavior,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = SurfaceScrim,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = modifier.testTag("camera_workflow_hint_pill"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(postCaptureBehavior.accentColor()),
            )
            Text(
                text =
                    stringResource(
                        when (postCaptureBehavior) {
                            PostCaptureBehavior.INSTANT_TEXT -> R.string.camera_hint_instant_text
                            PostCaptureBehavior.FREEHAND_SKETCH -> R.string.camera_hint_freehand_sketch
                            PostCaptureBehavior.ASK_EVERY_TIME -> R.string.camera_hint_ask_every_time
                        },
                    ),
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 12.sp,
                color = TextSecondaryDark,
            )
        }
    }
}

@Composable
internal fun CameraStatusOverlayCard(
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
internal fun CameraSnackbarHost(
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
            contentColor = TextPrimaryDark,
            actionColor = ShutterAmber,
            shape = RoundedCornerShape(14.dp),
        )
    }
}
