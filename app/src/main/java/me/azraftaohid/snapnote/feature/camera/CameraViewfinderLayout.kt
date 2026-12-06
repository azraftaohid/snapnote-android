package me.azraftaohid.snapnote.feature.camera

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import me.azraftaohid.snapnote.core.model.CameraAspectRatio
import kotlin.math.roundToInt

internal val PortraitZoomPillFrameBottomMargin = 16.dp
internal val PortraitZoomPillControlsGap = 12.dp
internal val LandscapeZoomPillFrameBottomMargin = 8.dp
internal val LandscapeZoomPillStageBottomMargin = 6.dp
internal const val VIEWFINDER_FRAME_ANIMATION_DURATION_MS = 220

private const val SLOT_FLOATING_ZOOM = "floating_zoom"
private const val SLOT_PERSISTENT_CONTROLS = "persistent_controls"

internal fun computeViewfinderFrameSize(
    ratio: CameraAspectRatio,
    maxWidth: Dp,
    maxHeight: Dp,
    containerWidthPx: Float,
    containerHeightPx: Float,
): DpSize {
    if (ratio == CameraAspectRatio.FULL) {
        return DpSize(width = maxWidth, height = maxHeight)
    }
    val safeWidthPx = containerWidthPx.coerceAtLeast(1f)
    val safeHeightPx = containerHeightPx.coerceAtLeast(1f)
    val viewportAspectRatio = safeWidthPx / safeHeightPx
    val targetAspectRatio = ratio.targetWidthOverHeight(safeWidthPx, safeHeightPx)
    return if (targetAspectRatio > viewportAspectRatio) {
        DpSize(width = maxWidth, height = maxWidth / targetAspectRatio)
    } else {
        DpSize(width = maxHeight * targetAspectRatio, height = maxHeight)
    }
}

internal fun computeZoomPillBottomPx(
    containerHeightPx: Float,
    frameHeightPx: Float,
    frameBottomMarginPx: Float,
    maxBottomPx: Float,
): Float {
    val frameBottomPx = (containerHeightPx + frameHeightPx) / 2f
    return minOf(frameBottomPx - frameBottomMarginPx, maxBottomPx).coerceAtLeast(0f)
}

@Composable
internal fun rememberAnimatedViewfinderFrameSize(
    selectedRatio: CameraAspectRatio,
    maxWidth: Dp,
    maxHeight: Dp,
    containerWidthPx: Float,
    containerHeightPx: Float,
): DpSize {
    val targetSize =
        computeViewfinderFrameSize(
            ratio = selectedRatio,
            maxWidth = maxWidth,
            maxHeight = maxHeight,
            containerWidthPx = containerWidthPx,
            containerHeightPx = containerHeightPx,
        )
    val animatedWidth by animateDpAsState(
        targetValue = targetSize.width,
        animationSpec = tween(durationMillis = VIEWFINDER_FRAME_ANIMATION_DURATION_MS),
        label = "viewfinder_frame_width",
    )
    val animatedHeight by animateDpAsState(
        targetValue = targetSize.height,
        animationSpec = tween(durationMillis = VIEWFINDER_FRAME_ANIMATION_DURATION_MS),
        label = "viewfinder_frame_height",
    )
    return DpSize(width = animatedWidth, height = animatedHeight)
}

@Composable
internal fun PortraitZoomAndControlsOverlay(
    animatedFrameHeight: Dp,
    modifier: Modifier = Modifier,
    floatingZoomContent: @Composable () -> Unit,
    persistentControlsContent: @Composable () -> Unit,
) {
    Layout(
        content = {
            Box(modifier = Modifier.layoutId(SLOT_FLOATING_ZOOM)) {
                floatingZoomContent()
            }
            Box(modifier = Modifier.layoutId(SLOT_PERSISTENT_CONTROLS)) {
                persistentControlsContent()
            }
        },
        modifier = modifier.fillMaxSize(),
    ) { measurables, constraints ->
        val containerWidth = constraints.maxWidth
        val containerHeight = constraints.maxHeight
        val looseConstraints = constraints.copy(minWidth = 0, minHeight = 0)

        val controlsPlaceable =
            measurables
                .first { it.layoutId == SLOT_PERSISTENT_CONTROLS }
                .measure(looseConstraints)
        val floatingPlaceable =
            measurables
                .first { it.layoutId == SLOT_FLOATING_ZOOM }
                .measure(looseConstraints)

        val controlsTopPx = (containerHeight - controlsPlaceable.height).toFloat()
        val pillBottomPx =
            computeZoomPillBottomPx(
                containerHeightPx = containerHeight.toFloat(),
                frameHeightPx = animatedFrameHeight.toPx(),
                frameBottomMarginPx = PortraitZoomPillFrameBottomMargin.toPx(),
                maxBottomPx = controlsTopPx - PortraitZoomPillControlsGap.toPx(),
            )
        val floatingTopPx = (pillBottomPx - floatingPlaceable.height).roundToInt().coerceAtLeast(0)

        layout(containerWidth, containerHeight) {
            controlsPlaceable.placeRelative(
                x = (containerWidth - controlsPlaceable.width) / 2,
                y = containerHeight - controlsPlaceable.height,
            )
            floatingPlaceable.placeRelative(
                x = (containerWidth - floatingPlaceable.width) / 2,
                y = floatingTopPx,
            )
        }
    }
}

@Composable
internal fun LandscapeZoomOverlay(
    animatedFrameHeight: Dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Layout(
        content = content,
        modifier = modifier.fillMaxSize(),
    ) { measurables, constraints ->
        val containerWidth = constraints.maxWidth
        val containerHeight = constraints.maxHeight
        val looseConstraints = constraints.copy(minWidth = 0, minHeight = 0)
        val placeable = measurables.single().measure(looseConstraints)

        val pillBottomPx =
            computeZoomPillBottomPx(
                containerHeightPx = containerHeight.toFloat(),
                frameHeightPx = animatedFrameHeight.toPx(),
                frameBottomMarginPx = LandscapeZoomPillFrameBottomMargin.toPx(),
                maxBottomPx = containerHeight.toFloat() - LandscapeZoomPillStageBottomMargin.toPx(),
            )
        val topPx = (pillBottomPx - placeable.height).roundToInt().coerceAtLeast(0)

        layout(containerWidth, containerHeight) {
            placeable.placeRelative(
                x = (containerWidth - placeable.width) / 2,
                y = topPx,
            )
        }
    }
}
