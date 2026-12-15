package me.azraftaohid.snapnote.feature.studio

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import me.azraftaohid.snapnote.R
import me.azraftaohid.snapnote.core.designsystem.HairlineBorder
import me.azraftaohid.snapnote.core.designsystem.ObsidianBackground
import me.azraftaohid.snapnote.core.designsystem.ObsidianElevated
import me.azraftaohid.snapnote.core.designsystem.ShutterAmber
import me.azraftaohid.snapnote.core.designsystem.StudioCyan
import me.azraftaohid.snapnote.core.designsystem.TextPrimaryDark
import me.azraftaohid.snapnote.core.model.ActiveAnnotationTool
import me.azraftaohid.snapnote.core.model.NormalizedPoint
import me.azraftaohid.snapnote.core.model.SketchStroke
import me.azraftaohid.snapnote.core.rendering.AnnotationRenderSpec
import me.azraftaohid.snapnote.core.rendering.AnnotationRenderer
import me.azraftaohid.snapnote.core.rendering.FontProvider
import kotlin.math.roundToInt

@Composable
internal fun StudioCanvasStage(
    uiState: StudioUiState,
    annotationRenderer: AnnotationRenderer,
    fontProvider: FontProvider,
    focusRequester: FocusRequester,
    snackbarHostState: SnackbarHostState,
    liveDragPoints: SnapshotStateList<NormalizedPoint>,
    onAddNewTextAt: (Float, Float) -> Unit,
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
    onAddSketchStroke: (List<NormalizedPoint>, Float, Float) -> Unit,
    onChangeTextSize: (Float) -> Unit,
    onTextSizeChangeFinished: () -> Unit,
    onChangeBrushWidth: (Float) -> Unit,
    onDismissSavedBanner: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val keyboardController = LocalSoftwareKeyboardController.current

    BoxWithConstraints(
        modifier =
            modifier
                // While the IME is open the photo keeps its resting size and pans inside the (shrunk) stage, so
                // the stage must act as a viewport: never draw over, or steal taps from, the top bar.
                .clipToBounds()
                .background(ObsidianBackground)
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .then(if (!uiState.isLoading) Modifier.testTag("captured_frame_canvas") else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        val stageWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val stageHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val density = LocalDensity.current
        val imeBottomPx = WindowInsets.ime.getBottom(density)
        var restingStageHeightPx by remember { mutableFloatStateOf(0f) }
        if (imeBottomPx == 0) {
            restingStageHeightPx = stageHeightPx
        }
        val layoutStageHeightPx =
            if (imeBottomPx > 0 && uiState.activeEditingTextId != null && restingStageHeightPx > stageHeightPx) {
                restingStageHeightPx
            } else {
                stageHeightPx
            }

        val capturedBitmap = uiState.baseBitmap?.takeIf { !it.isRecycled }
        if (uiState.isLoading && capturedBitmap == null) {
            CircularProgressIndicator(color = ShutterAmber, strokeWidth = 3.dp)
        } else {
            val bmpW = (capturedBitmap?.width ?: 1080).coerceAtLeast(1)
            val bmpH = (capturedBitmap?.height ?: 1440).coerceAtLeast(1)
            val bmpAspect = bmpW.toFloat() / bmpH.toFloat()
            val stageAspect = stageWidthPx / layoutStageHeightPx

            val (imageWidthPx, imageHeightPx) =
                if (stageAspect > bmpAspect) {
                    val h = layoutStageHeightPx
                    val w = h * bmpAspect
                    w to h
                } else {
                    val w = stageWidthPx
                    val h = w / bmpAspect
                    w to h
                }

            val imageWidthDp = with(density) { imageWidthPx.toDp() }
            val imageHeightDp = with(density) { imageHeightPx.toDp() }
            val scaleFactor = AnnotationRenderSpec.scaleFactor(imageWidthPx, imageHeightPx)
            val activeEditingItem =
                uiState.activeEditingTextId?.let { id ->
                    uiState.doc.textOverlays.find { it.id == id }
                }
            val activeBadgeCenterYPx =
                activeEditingItem?.let { item ->
                    item.normalizedY.coerceIn(
                        AnnotationRenderSpec.MIN_NORMALIZED_COORD,
                        AnnotationRenderSpec.MAX_NORMALIZED_COORD,
                    ) * imageHeightPx
                }
            val targetImeOffsetY =
                computeImeCanvasOffsetYPx(
                    stageHeightPx = stageHeightPx,
                    imageHeightPx = imageHeightPx,
                    activeBadgeCenterYPx = activeBadgeCenterYPx,
                    imeBottomPx = imeBottomPx,
                    isDragging = uiState.draggingTextId != null,
                )
            val animatedImeOffsetY by animateFloatAsState(
                targetValue = targetImeOffsetY,
                animationSpec = tween(durationMillis = 180),
                label = "studio_ime_canvas_offset_y",
            )

            val currentTextOverlays by rememberUpdatedState(uiState.doc.textOverlays)
            val currentActiveTool by rememberUpdatedState(uiState.activeTool)
            val currentEditingId by rememberUpdatedState(uiState.activeEditingTextId)
            val currentIsSaving by rememberUpdatedState(uiState.isSaving)

            Box(
                modifier =
                    Modifier
                        .requiredSize(width = imageWidthDp, height = imageHeightDp)
                        .offset { IntOffset(x = 0, y = animatedImeOffsetY.roundToInt()) }
                        .clip(PhotoFrameShape)
                        .border(1.dp, HairlineBorder, PhotoFrameShape),
            ) {
                if (capturedBitmap != null) {
                    Image(
                        bitmap = capturedBitmap.asImageBitmap(),
                        contentDescription = stringResource(R.string.studio_captured_frame_cd),
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                // Single shared Android Canvas renderer for strokes, committed text badges, and live timestamp.
                Canvas(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .pointerInput(uiState.activeTool, uiState.activeEditingTextId, uiState.isSaving) {
                                if (currentIsSaving) return@pointerInput
                                if (currentActiveTool == ActiveAnnotationTool.SKETCH) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = true)
                                        val w = size.width.toFloat().coerceAtLeast(1f)
                                        val h = size.height.toFloat().coerceAtLeast(1f)
                                        val startPt =
                                            NormalizedPoint(
                                                x = (down.position.x / w).coerceIn(0f, 1f),
                                                y = (down.position.y / h).coerceIn(0f, 1f),
                                            )
                                        val collected = mutableListOf(startPt)
                                        liveDragPoints.clear()
                                        liveDragPoints.add(startPt)
                                        var cancelled = false
                                        try {
                                            while (true) {
                                                val event = awaitPointerEvent()
                                                val change =
                                                    event.changes.firstOrNull { it.id == down.id } ?: break
                                                if (change.isConsumed) {
                                                    cancelled = true
                                                    break
                                                }
                                                if (!change.pressed) {
                                                    break
                                                }
                                                if (change.positionChanged()) {
                                                    change.consume()
                                                    val nextPt =
                                                        NormalizedPoint(
                                                            x = (change.position.x / w).coerceIn(0f, 1f),
                                                            y = (change.position.y / h).coerceIn(0f, 1f),
                                                        )
                                                    collected.add(nextPt)
                                                    liveDragPoints.add(nextPt)
                                                }
                                            }
                                            if (!cancelled && collected.isNotEmpty()) {
                                                onAddSketchStroke(collected.toList(), w, h)
                                            }
                                        } finally {
                                            liveDragPoints.clear()
                                        }
                                    }
                                } else {
                                    detectTapGestures(
                                        onTap = { offset ->
                                            if (currentEditingId != null) {
                                                keyboardController?.hide()
                                                onFinishTextEditing()
                                            } else if (currentActiveTool == ActiveAnnotationTool.TEXT) {
                                                val normX = (offset.x / size.width).coerceIn(0.04f, 0.96f)
                                                val normY = (offset.y / size.height).coerceIn(0.04f, 0.96f)
                                                onAddNewTextAt(normX, normY)
                                            }
                                        },
                                    )
                                }
                            }.testTag("sketch_drawing_surface"),
                ) {
                    val liveStroke =
                        if (liveDragPoints.isNotEmpty()) {
                            SketchStroke(
                                id = "live_preview",
                                points = liveDragPoints.toList(),
                                colorArgb = uiState.brushColorArgb,
                                strokeWidthDp = uiState.brushWidthDp,
                                brushType = uiState.brushType,
                            )
                        } else {
                            null
                        }

                    drawIntoCanvas { canvas ->
                        annotationRenderer.drawPreview(
                            canvas = canvas.nativeCanvas,
                            doc = uiState.doc,
                            widthPx = size.width,
                            heightPx = size.height,
                            stamp = uiState.visibleStampText,
                            liveStroke = liveStroke,
                            hiddenTextIds = setOfNotNull(uiState.activeEditingTextId),
                            draggingTextId = uiState.draggingTextId,
                            isDraggingOverTrash = uiState.isDraggingOverTrash,
                        )
                    }
                }

                // Interactive text overlays (strictly ignored when SKETCH tool is active).
                if (uiState.activeTool != ActiveAnnotationTool.SKETCH && !uiState.isSaving) {
                    StudioTextOverlayLayer(
                        uiState = uiState,
                        imageWidthPx = imageWidthPx,
                        imageHeightPx = imageHeightPx,
                        scaleFactor = scaleFactor,
                        annotationRenderer = annotationRenderer,
                        fontProvider = fontProvider,
                        focusRequester = focusRequester,
                        latestOverlaysProvider = { currentTextOverlays },
                        onFocusTextOverlay = onFocusTextOverlay,
                        onUpdateActiveText = onUpdateActiveText,
                        onFinishTextEditing = onFinishTextEditing,
                        onDeleteTextOverlay = onDeleteTextOverlay,
                        onBeginTextTransform = onBeginTextTransform,
                        onMoveTextOverlay = onMoveTextOverlay,
                        onScaleTextOverlay = onScaleTextOverlay,
                        onUpdateTextDragState = onUpdateTextDragState,
                        onCompleteTextDrag = onCompleteTextDrag,
                        onCancelTextDrag = onCancelTextDrag,
                    )
                }

                StudioDragToTrashZone(
                    visible = uiState.draggingTextId != null,
                    isDraggingOverTrash = uiState.isDraggingOverTrash,
                )
            }
        }

        if (uiState.activeTool != ActiveAnnotationTool.NONE && !uiState.isLoading && uiState.draggingTextId == null) {
            StudioToolEdgeSlider(
                uiState = uiState,
                height = edgeSliderHeightFor(maxHeight),
                onChangeTextSize = onChangeTextSize,
                onTextSizeChangeFinished = onTextSizeChangeFinished,
                onChangeBrushWidth = onChangeBrushWidth,
                modifier =
                    Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 6.dp),
            )
        }

        if (uiState.settings.showWorkflowHints && uiState.draggingTextId == null) {
            StudioWorkflowHintPill(uiState = uiState)
        }

        StudioSavedBanner(
            visible = uiState.savedBannerVisible,
            saveConfirmation = uiState.saveConfirmation,
            onDismiss = onDismissSavedBanner,
        )

        SnackbarHost(
            hostState = snackbarHostState,
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 8.dp),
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
}

private val PhotoFrameShape = RoundedCornerShape(16.dp)

/** Routes the floating edge slider to text size (Text) or brush width (Sketch). */
@Composable
private fun StudioToolEdgeSlider(
    uiState: StudioUiState,
    height: Dp,
    onChangeTextSize: (Float) -> Unit,
    onTextSizeChangeFinished: () -> Unit,
    onChangeBrushWidth: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (uiState.activeTool) {
        ActiveAnnotationTool.TEXT ->
            StudioVerticalEdgeSlider(
                value = uiState.pendingTextSizeSp,
                valueRange = AnnotationRenderSpec.TEXT_MIN_FONT_SIZE_SP..AnnotationRenderSpec.TEXT_MAX_FONT_SIZE_SP,
                readout = stringResource(R.string.studio_text_size_value_format, uiState.pendingTextSizeSp.roundToInt()),
                accentColor = ShutterAmber,
                contentDescription = stringResource(R.string.studio_text_size_slider_cd),
                testTag = "editor_text_size_slider",
                height = height,
                enabled = !uiState.isSaving,
                onValueChange = onChangeTextSize,
                onValueChangeFinished = onTextSizeChangeFinished,
                modifier = modifier,
            )

        ActiveAnnotationTool.SKETCH ->
            StudioVerticalEdgeSlider(
                value = uiState.brushWidthDp,
                valueRange = AnnotationRenderSpec.BRUSH_MIN_WIDTH_DP..AnnotationRenderSpec.BRUSH_MAX_WIDTH_DP,
                readout = stringResource(R.string.studio_brush_width_value_format, uiState.brushWidthDp.roundToInt()),
                accentColor = StudioCyan,
                contentDescription = stringResource(R.string.studio_brush_width_slider_cd),
                testTag = "editor_brush_width_slider",
                height = height,
                enabled = !uiState.isSaving,
                onValueChange = onChangeBrushWidth,
                modifier = modifier,
            )

        ActiveAnnotationTool.NONE -> Unit
    }
}

internal fun computeImeCanvasOffsetYPx(
    stageHeightPx: Float,
    imageHeightPx: Float,
    activeBadgeCenterYPx: Float?,
    imeBottomPx: Int,
    isDragging: Boolean,
): Float {
    if (imeBottomPx <= 0 || activeBadgeCenterYPx == null || isDragging) return 0f
    if (stageHeightPx <= 0f || imageHeightPx <= 0f) return 0f
    val currentBadgeStageY = (stageHeightPx - imageHeightPx) / 2f + activeBadgeCenterYPx
    val targetStageY = stageHeightPx * 0.42f
    return if (imageHeightPx > stageHeightPx) {
        val maxPan = (imageHeightPx - stageHeightPx) / 2f
        (targetStageY - currentBadgeStageY).coerceIn(-maxPan, maxPan)
    } else if (currentBadgeStageY > targetStageY) {
        val maxUpwardShift = ((stageHeightPx - imageHeightPx) / 2f).coerceAtLeast(0f)
        (targetStageY - currentBadgeStageY).coerceIn(-maxUpwardShift, 0f)
    } else {
        0f
    }
}
