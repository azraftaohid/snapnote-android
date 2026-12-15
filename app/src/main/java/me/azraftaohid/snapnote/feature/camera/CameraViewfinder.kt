package me.azraftaohid.snapnote.feature.camera

import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import me.azraftaohid.snapnote.core.designsystem.ObsidianSurface
import me.azraftaohid.snapnote.core.model.CameraAspectRatio
import kotlin.math.roundToInt

@Composable
internal fun BoxScope.ViewfinderFrame(
    uiState: CameraUiState,
    selectedRatio: CameraAspectRatio,
    frameSize: DpSize,
    focusTapOffset: Offset?,
    focusRingScale: Float,
    showShutterFlash: Boolean,
    onPreviewViewAvailable: (PreviewView?) -> Unit,
    onTapFocus: (Offset) -> Unit,
) {
    val density = LocalDensity.current
    val isLetterboxed = selectedRatio != CameraAspectRatio.FULL

    Box(
        modifier =
            Modifier
                .align(Alignment.Center)
                .size(width = frameSize.width, height = frameSize.height)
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
            FocusCornerBrackets(
                modifier =
                    Modifier
                        .align(Alignment.TopStart)
                        .offset {
                            IntOffset(
                                x = (focusTapOffset.x - ringSizePx / 2f).roundToInt(),
                                y = (focusTapOffset.y - ringSizePx / 2f).roundToInt(),
                            )
                        }.size(baseSizeDp * focusRingScale)
                        .testTag("focus_reticle_ring"),
            )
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

/** Crisp minimal corner brackets shown only on tap-to-focus (no persistent reticle). */
@Composable
private fun FocusCornerBrackets(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val stroke = 1.5.dp.toPx()
        val arm = size.minDimension * 0.28f
        val inset = stroke / 2f
        val left = inset
        val top = inset
        val right = size.width - inset
        val bottom = size.height - inset
        val color = Color.White.copy(alpha = 0.92f)
        val corners =
            listOf(
                Triple(Offset(left, top), 1f, 1f),
                Triple(Offset(right, top), -1f, 1f),
                Triple(Offset(left, bottom), 1f, -1f),
                Triple(Offset(right, bottom), -1f, -1f),
            )
        for ((corner, dx, dy) in corners) {
            drawLine(color, corner, Offset(corner.x + dx * arm, corner.y), stroke, StrokeCap.Round)
            drawLine(color, corner, Offset(corner.x, corner.y + dy * arm), stroke, StrokeCap.Round)
        }
    }
}
