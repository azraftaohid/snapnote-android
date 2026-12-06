package me.azraftaohid.snapnote.feature.camera

import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import me.azraftaohid.snapnote.core.designsystem.ObsidianSurface
import me.azraftaohid.snapnote.core.designsystem.ShutterAmber
import me.azraftaohid.snapnote.core.model.CameraAspectRatio
import kotlin.math.roundToInt

@Composable
internal fun BoxScope.ViewfinderFrame(
    uiState: CameraUiState,
    selectedRatio: CameraAspectRatio,
    maxWidth: Dp,
    maxHeight: Dp,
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
