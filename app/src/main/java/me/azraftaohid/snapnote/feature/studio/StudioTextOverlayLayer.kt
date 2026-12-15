package me.azraftaohid.snapnote.feature.studio

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import me.azraftaohid.snapnote.R
import me.azraftaohid.snapnote.core.designsystem.OnShutterAmber
import me.azraftaohid.snapnote.core.designsystem.ShutterAmber
import me.azraftaohid.snapnote.core.designsystem.SurfaceScrim
import me.azraftaohid.snapnote.core.model.TextOverlayItem
import me.azraftaohid.snapnote.core.rendering.AnnotationRenderSpec
import me.azraftaohid.snapnote.core.rendering.AnnotationRenderer
import me.azraftaohid.snapnote.core.rendering.FontProvider
import kotlin.math.hypot
import kotlin.math.roundToInt

@Composable
internal fun BoxScope.StudioTextOverlayLayer(
    uiState: StudioUiState,
    imageWidthPx: Float,
    imageHeightPx: Float,
    scaleFactor: Float,
    annotationRenderer: AnnotationRenderer,
    fontProvider: FontProvider,
    focusRequester: FocusRequester,
    latestOverlaysProvider: () -> List<TextOverlayItem>,
    onFocusTextOverlay: (String) -> Unit,
    onUpdateActiveText: (String) -> Unit,
    onFinishTextEditing: () -> Unit,
    onDeleteTextOverlay: (String) -> Unit,
    onBeginTextTransform: (String) -> Unit,
    onMoveTextOverlay: (String, Float, Float) -> Unit,
    onScaleTextOverlay: (String, Float) -> Unit,
    onUpdateTextDragState: (String?, Boolean) -> Unit,
    onCompleteTextDrag: (String) -> Unit,
    onCancelTextDrag: (String) -> Unit,
) {
    val density = LocalDensity.current
    val keyboardController = LocalSoftwareKeyboardController.current

    uiState.doc.textOverlays.forEach { item ->
        val isCurrentlyEditing = uiState.activeEditingTextId == item.id
        val isBeingDragged = uiState.draggingTextId == item.id

        if (isCurrentlyEditing) {
            var badgeSize by remember(item.id) { mutableStateOf(IntSize.Zero) }
            var actionRowSize by remember(item.id) { mutableStateOf(IntSize.Zero) }
            val centerXPx =
                item.normalizedX.coerceIn(
                    AnnotationRenderSpec.MIN_NORMALIZED_COORD,
                    AnnotationRenderSpec.MAX_NORMALIZED_COORD,
                ) * imageWidthPx
            val centerYPx =
                item.normalizedY.coerceIn(
                    AnnotationRenderSpec.MIN_NORMALIZED_COORD,
                    AnnotationRenderSpec.MAX_NORMALIZED_COORD,
                ) * imageHeightPx
            val maxBadgeWidthDp =
                with(density) { (imageWidthPx * AnnotationRenderSpec.MAX_TEXT_WIDTH_FRACTION).toDp() }
            val dragScale by animateFloatAsState(
                targetValue =
                    if (isBeingDragged && uiState.isDraggingOverTrash) {
                        AnnotationRenderSpec.DRAG_OVER_TRASH_SCALE
                    } else {
                        1f
                    },
                animationSpec = tween(durationMillis = 150),
                label = "badge_drag_scale_${item.id}",
            )

            Box(
                modifier =
                    Modifier
                        .align(Alignment.TopStart)
                        .offset {
                            IntOffset(
                                x = (centerXPx - badgeSize.width / 2f).roundToInt(),
                                y = (centerYPx - badgeSize.height / 2f).roundToInt(),
                            )
                        }.graphicsLayer(
                            scaleX = dragScale,
                            scaleY = dragScale,
                            alpha =
                                if (isBeingDragged && uiState.isDraggingOverTrash) {
                                    AnnotationRenderSpec.DRAG_OVER_TRASH_ALPHA
                                } else {
                                    1f
                                },
                        ).widthIn(max = maxBadgeWidthDp)
                        .onSizeChanged { badgeSize = it }
                        .textTransformPointerInput(
                            itemId = item.id,
                            imageWidthPx = imageWidthPx,
                            imageHeightPx = imageHeightPx,
                            latestOverlaysProvider = latestOverlaysProvider,
                            onBeginTransform = onBeginTextTransform,
                            onMove = onMoveTextOverlay,
                            onScale = onScaleTextOverlay,
                            onDragStateChanged = onUpdateTextDragState,
                            onCompleteDrag = onCompleteTextDrag,
                            onCancelDrag = onCancelTextDrag,
                        ),
            ) {
                DirectOnImageTextField(
                    item = item,
                    scaleFactor = scaleFactor,
                    fontProvider = fontProvider,
                    focusRequester = focusRequester,
                    onValueChange = onUpdateActiveText,
                    onDone = {
                        keyboardController?.hide()
                        onFinishTextEditing()
                    },
                )
            }

            if (!isBeingDragged) {
                val gapPx = with(density) { 4.dp.toPx() }
                val edgeMarginPx = with(density) { 6.dp.toPx() }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier =
                        Modifier
                            .align(Alignment.TopStart)
                            .onSizeChanged { actionRowSize = it }
                            .offset {
                                computeActionRowOffset(
                                    centerXPx = centerXPx,
                                    centerYPx = centerYPx,
                                    badgeSize = badgeSize,
                                    actionRowSize = actionRowSize,
                                    imageWidthPx = imageWidthPx,
                                    imageHeightPx = imageHeightPx,
                                    gapPx = gapPx,
                                    edgeMarginPx = edgeMarginPx,
                                )
                            },
                ) {
                    Box(
                        modifier =
                            Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(50))
                                .clickable(role = Role.Button) {
                                    keyboardController?.hide()
                                    onFinishTextEditing()
                                }.testTag("done_text_editing_button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = ShutterAmber,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = OnShutterAmber,
                                    modifier = Modifier.size(14.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.done_editing_text),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = OnShutterAmber,
                                )
                            }
                        }
                    }

                    if (item.text.isNotEmpty()) {
                        val removeCd = stringResource(R.string.studio_remove_text_layer_cd)
                        Box(
                            modifier =
                                Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .semantics { contentDescription = removeCd }
                                    .clickable(role = Role.Button) {
                                        onDeleteTextOverlay(item.id)
                                    }.testTag("clear_active_text_button"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = SurfaceScrim,
                                modifier = Modifier.requiredSize(30.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else if (item.text.isNotBlank()) {
            // Transparent interactive hit target aligned 1:1 with AnnotationRenderer's drawn badge.
            val bounds =
                remember(item, imageWidthPx, imageHeightPx) {
                    annotationRenderer.measureTextOverlayBounds(item, imageWidthPx, imageHeightPx)
                }
            if (bounds != null) {
                val hitW = with(density) { bounds.width().toDp().coerceAtLeast(48.dp) }
                val hitH = with(density) { bounds.height().toDp().coerceAtLeast(48.dp) }
                val hitWpx = with(density) { hitW.toPx() }
                val hitHpx = with(density) { hitH.toPx() }

                Box(
                    modifier =
                        Modifier
                            .align(Alignment.TopStart)
                            .offset {
                                IntOffset(
                                    x = (bounds.centerX() - hitWpx / 2f).roundToInt(),
                                    y = (bounds.centerY() - hitHpx / 2f).roundToInt(),
                                )
                            }.size(width = hitW, height = hitH)
                            .semantics {
                                contentDescription = item.text
                                text = AnnotatedString(item.text)
                            }.clickable(
                                role = Role.Button,
                                onClick = { onFocusTextOverlay(item.id) },
                            ).textTransformPointerInput(
                                itemId = item.id,
                                imageWidthPx = imageWidthPx,
                                imageHeightPx = imageHeightPx,
                                latestOverlaysProvider = latestOverlaysProvider,
                                onBeginTransform = onBeginTextTransform,
                                onMove = onMoveTextOverlay,
                                onScale = onScaleTextOverlay,
                                onDragStateChanged = onUpdateTextDragState,
                                onCompleteDrag = onCompleteTextDrag,
                                onCancelDrag = onCancelTextDrag,
                            ).testTag("committed_text_badge_${item.id}"),
                )
            }
        }
    }
}

private fun Modifier.textTransformPointerInput(
    itemId: String,
    imageWidthPx: Float,
    imageHeightPx: Float,
    latestOverlaysProvider: () -> List<TextOverlayItem>,
    onBeginTransform: (String) -> Unit,
    onMove: (String, Float, Float) -> Unit,
    onScale: (String, Float) -> Unit,
    onDragStateChanged: (String?, Boolean) -> Unit,
    onCompleteDrag: (String) -> Unit,
    onCancelDrag: (String) -> Unit,
): Modifier =
    pointerInput(itemId, imageWidthPx, imageHeightPx) {
        awaitEachGesture {
            var didTransform = false
            try {
                awaitFirstDown(requireUnconsumed = false)
                onBeginTransform(itemId)
                var accumulatedMovePx = 0f
                do {
                    val event = awaitPointerEvent()
                    val canceled = event.changes.any { it.isConsumed }
                    if (!canceled) {
                        val zoomChange = event.calculateZoom()
                        val panChange = event.calculatePan()
                        accumulatedMovePx += hypot(panChange.x, panChange.y)

                        if (zoomChange != 1f) {
                            didTransform = true
                            onScale(itemId, zoomChange)
                        }
                        if (accumulatedMovePx > viewConfiguration.touchSlop && panChange != Offset.Zero) {
                            didTransform = true
                            val dx = panChange.x / imageWidthPx
                            val dy = panChange.y / imageHeightPx
                            onMove(itemId, dx, dy)
                            val latest = latestOverlaysProvider().find { it.id == itemId }
                            if (latest != null) {
                                val nextX =
                                    (latest.normalizedX + dx).coerceIn(
                                        AnnotationRenderSpec.MIN_NORMALIZED_COORD,
                                        AnnotationRenderSpec.MAX_NORMALIZED_COORD,
                                    )
                                val nextY =
                                    (latest.normalizedY + dy).coerceIn(
                                        AnnotationRenderSpec.MIN_NORMALIZED_COORD,
                                        AnnotationRenderSpec.MAX_NORMALIZED_COORD,
                                    )
                                val overTrash = nextY < 0.16f && nextX in 0.30f..0.70f
                                onDragStateChanged(itemId, overTrash)
                            }
                        }
                        if (didTransform) {
                            event.changes.forEach { change ->
                                if (change.positionChanged()) {
                                    change.consume()
                                }
                            }
                        }
                    }
                } while (event.changes.any { it.pressed })
            } finally {
                if (didTransform) {
                    onCompleteDrag(itemId)
                } else {
                    onCancelDrag(itemId)
                }
            }
        }
    }

internal fun computeActionRowOffset(
    centerXPx: Float,
    centerYPx: Float,
    badgeSize: IntSize,
    actionRowSize: IntSize,
    imageWidthPx: Float,
    imageHeightPx: Float,
    gapPx: Float,
    edgeMarginPx: Float,
): IntOffset {
    val maxX = (imageWidthPx - actionRowSize.width - edgeMarginPx).coerceAtLeast(0f)
    val minX = edgeMarginPx.coerceAtMost(maxX)
    val clampedX = (centerXPx - actionRowSize.width / 2f).coerceIn(minX, maxX)

    val belowY = centerYPx + badgeSize.height / 2f + gapPx
    val aboveY = centerYPx - badgeSize.height / 2f - gapPx - actionRowSize.height
    val maxY = (imageHeightPx - actionRowSize.height - edgeMarginPx).coerceAtLeast(0f)
    val minY = edgeMarginPx.coerceAtMost(maxY)
    val resolvedY =
        when {
            belowY + actionRowSize.height + edgeMarginPx <= imageHeightPx -> belowY
            aboveY >= edgeMarginPx -> aboveY
            else -> belowY.coerceIn(minY, maxY)
        }.coerceIn(minY, maxY)

    return IntOffset(x = clampedX.roundToInt(), y = resolvedY.roundToInt())
}
