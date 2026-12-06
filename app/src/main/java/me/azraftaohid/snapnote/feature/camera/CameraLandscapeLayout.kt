package me.azraftaohid.snapnote.feature.camera

import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import me.azraftaohid.snapnote.R
import me.azraftaohid.snapnote.core.model.PostCaptureBehavior

@Composable
internal fun CameraLandscapeLayout(
    uiState: CameraUiState,
    showFlashStatusPill: Boolean,
    showAspectStatusPill: Boolean,
    focusTapOffset: Offset?,
    focusRingScale: Float,
    showShutterFlash: Boolean,
    hudContentRotation: Float,
    snackbarHostState: SnackbarHostState,
    onPreviewViewAvailable: (PreviewView?) -> Unit,
    onTapFocus: (Offset) -> Unit,
    onCyclePostCaptureMode: () -> Unit,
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
    Column(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxWidth()) {
            CameraTopHudBar(
                uiState = uiState,
                showFlashStatusPill = showFlashStatusPill,
                showAspectStatusPill = showAspectStatusPill,
                compactVertical = true,
                hudContentRotation = hudContentRotation,
                onCyclePostCaptureMode = onCyclePostCaptureMode,
                onCycleAspectRatio = onCycleAspectRatio,
                onCycleFlashMode = onCycleFlashMode,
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
                val animatedFrameSize =
                    rememberAnimatedViewfinderFrameSize(
                        selectedRatio = settings.cameraAspectRatio,
                        maxWidth = maxWidth,
                        maxHeight = maxHeight,
                        containerWidthPx = stageWidthPx,
                        containerHeightPx = stageHeightPx,
                    )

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

                LandscapeZoomOverlay(
                    animatedFrameHeight = animatedFrameSize.height,
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp),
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
                            contentRotationDegrees = hudContentRotation,
                            onSelectZoom = onSelectZoom,
                        )
                    }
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
                hudContentRotation = hudContentRotation,
                onImportPhoto = onImportPhoto,
                onToggleLens = onToggleLens,
                onOpenRecentCaptures = onOpenRecentCaptures,
                onShutterClick = { onShutterClick(stageAspectRatioRef[0]) },
            )
        }
    }
}

@Composable
private fun LandscapeRightControlDeck(
    uiState: CameraUiState,
    postCaptureBehavior: PostCaptureBehavior,
    hudContentRotation: Float,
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
                contentRotationDegrees = hudContentRotation,
                testTag = "import_photo_button",
                onClick = onImportPhoto,
            )

            HudCircleIconButton(
                icon = Icons.Default.Cameraswitch,
                contentDescription = stringResource(R.string.switch_camera),
                active = false,
                sizeDp = 48,
                enabled = uiState.canSwitchLens && !uiState.isBusy,
                contentRotationDegrees = hudContentRotation,
                testTag = "switch_camera_lens_button",
                onClick = onToggleLens,
            )

            SnapsBadgedButton(
                savedSnapCount = uiState.savedSnapCount,
                sizeDp = 48,
                contentRotationDegrees = hudContentRotation,
                onClick = onOpenRecentCaptures,
            )
        }

        ShutterReleaseButton(
            postCaptureBehavior = postCaptureBehavior,
            isCapturing = uiState.isCapturing,
            enabled = uiState.canCapture,
            contentRotationDegrees = hudContentRotation,
            onClick = onShutterClick,
        )
    }
}
