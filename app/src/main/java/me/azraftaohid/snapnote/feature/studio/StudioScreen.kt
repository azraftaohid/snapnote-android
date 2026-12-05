package me.azraftaohid.snapnote.feature.studio

import android.content.ActivityNotFoundException
import android.content.Context
import android.view.HapticFeedbackConstants
import android.view.inputmethod.InputMethodManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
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
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import me.azraftaohid.snapnote.R
import me.azraftaohid.snapnote.core.designsystem.CoralAlert
import me.azraftaohid.snapnote.core.designsystem.MintSuccess
import me.azraftaohid.snapnote.core.designsystem.ObsidianBackground
import me.azraftaohid.snapnote.core.designsystem.ObsidianElevated
import me.azraftaohid.snapnote.core.designsystem.ShutterAmber
import me.azraftaohid.snapnote.core.designsystem.StudioCyan
import me.azraftaohid.snapnote.core.designsystem.labelRes
import me.azraftaohid.snapnote.core.media.ShareIntentFactory
import me.azraftaohid.snapnote.core.model.ActiveAnnotationTool
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.NormalizedPoint
import me.azraftaohid.snapnote.core.model.SketchStroke
import me.azraftaohid.snapnote.core.model.TextBgStyle
import me.azraftaohid.snapnote.core.model.TextFontOption
import me.azraftaohid.snapnote.core.rendering.AnnotationRenderSpec
import me.azraftaohid.snapnote.core.rendering.AnnotationRenderer
import me.azraftaohid.snapnote.core.rendering.FontProvider
import me.azraftaohid.snapnote.navigation.StudioKey
import java.io.File
import kotlin.math.hypot
import kotlin.math.roundToInt

@Composable
fun StudioRoute(
    key: StudioKey,
    annotationRenderer: AnnotationRenderer,
    fontProvider: FontProvider,
    shareIntentFactory: ShareIntentFactory,
    onNavigateBack: () -> Unit,
    onNavigateToCamera: () -> Unit,
    onOpenSettings: () -> Unit,
    onSnapSaved: (isNewSnap: Boolean) -> Unit,
    viewModel: StudioViewModel =
        hiltViewModel<StudioViewModel, StudioViewModel.Factory>(
            key = "studio_${key.draftId}",
        ) { factory ->
            factory.create(key)
        },
) {
    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val currentOnNavigateBack by rememberUpdatedState(onNavigateBack)
    val currentOnNavigateToCamera by rememberUpdatedState(onNavigateToCamera)
    val currentOnSnapSaved by rememberUpdatedState(onSnapSaved)
    val shareChooserTitle = stringResource(R.string.share_chooser_title)

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        viewModel.onStop()
    }

    // Studio-local BackHandler: block while saving, dismiss dialog, close active text edit,
    // or show Discard dialog when dirty. When clean, falls through to NavDisplay.onBack.
    val interceptBack =
        uiState.isSaving ||
            uiState.showDiscardDialog ||
            uiState.activeEditingTextId != null ||
            uiState.isDirty

    BackHandler(enabled = interceptBack) {
        if (uiState.activeEditingTextId != null) {
            keyboardController?.hide()
        }
        viewModel.onBackPressed()
    }

    LaunchedEffect(uiState.pendingNavigation) {
        val navEvent = uiState.pendingNavigation ?: return@LaunchedEffect
        keyboardController?.hide()
        viewModel.onNavigationHandled()
        when (navEvent) {
            StudioNavigationEvent.POP_BACK -> currentOnNavigateBack()
            StudioNavigationEvent.POP_TO_CAMERA -> currentOnNavigateToCamera()
        }
    }

    LaunchedEffect(uiState.pendingSnapSavedNotification) {
        val isNewSnap = uiState.pendingSnapSavedNotification ?: return@LaunchedEffect
        viewModel.onSnapSavedNotificationHandled()
        currentOnSnapSaved(isNewSnap)
    }

    LaunchedEffect(uiState.pendingShareRequest) {
        val request = uiState.pendingShareRequest ?: return@LaunchedEffect
        viewModel.onShareHandled()
        val launched =
            try {
                val chooser =
                    shareIntentFactory.createShareChooserIntent(
                        file = File(request.filePath),
                        caption = request.caption,
                        chooserTitle = shareChooserTitle,
                    )
                context.startActivity(chooser)
                true
            } catch (_: ActivityNotFoundException) {
                false
            } catch (_: IllegalArgumentException) {
                false
            }
        if (!launched) {
            viewModel.onShareFailed()
        }
    }

    StudioScreen(
        uiState = uiState,
        annotationRenderer = annotationRenderer,
        fontProvider = fontProvider,
        onRetake = {
            keyboardController?.hide()
            viewModel.onRetakeClicked()
        },
        onSelectTool = viewModel::onSelectTool,
        onAddNewTextAt = viewModel::onAddNewTextAt,
        onFocusTextOverlay = viewModel::onFocusTextOverlay,
        onUpdateActiveText = viewModel::onUpdateActiveText,
        onFinishTextEditing = viewModel::onFinishTextEditing,
        onDeleteTextOverlay = viewModel::onDeleteTextOverlay,
        onBeginTextTransform = viewModel::onBeginTextTransform,
        onMoveTextOverlay = viewModel::onMoveTextOverlay,
        onScaleTextOverlay = viewModel::onScaleTextOverlay,
        onUpdateTextDragState = viewModel::onUpdateTextDragState,
        onCompleteTextDrag = viewModel::onCompleteTextDrag,
        onCancelTextDrag = viewModel::onCancelTextDrag,
        onSelectTextColor = viewModel::onSelectTextColor,
        onSelectTextBgStyle = viewModel::onSelectTextBgStyle,
        onSelectTextFont = viewModel::onSelectTextFont,
        onChangeTextSize = viewModel::onChangeTextSize,
        onTextSizeChangeFinished = viewModel::onTextSizeChangeFinished,
        onSelectBrushType = viewModel::onSelectBrushType,
        onSelectBrushColor = viewModel::onSelectBrushColor,
        onChangeBrushWidth = viewModel::onChangeBrushWidth,
        onAddSketchStroke = viewModel::onAddSketchStroke,
        onUndo = viewModel::onUndo,
        onRedo = viewModel::onRedo,
        onClearAll = viewModel::onClearAllAnnotations,
        onSaveSnap = viewModel::onSaveSnap,
        onShareSnap = viewModel::onShareSnap,
        onOpenSettings = {
            keyboardController?.hide()
            onOpenSettings()
        },
        onDismissSavedBanner = viewModel::onDismissSavedBanner,
        onKeepEditing = viewModel::onKeepEditing,
        onConfirmDiscard = viewModel::onConfirmDiscard,
        onSnackbarHandled = viewModel::onSnackbarHandled,
    )
}

@Composable
fun StudioScreen(
    uiState: StudioUiState,
    annotationRenderer: AnnotationRenderer,
    fontProvider: FontProvider,
    onRetake: () -> Unit,
    onSelectTool: (ActiveAnnotationTool) -> Unit,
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
    onSelectTextColor: (Int) -> Unit,
    onSelectTextBgStyle: (TextBgStyle) -> Unit,
    onSelectTextFont: (TextFontOption) -> Unit,
    onChangeTextSize: (Float) -> Unit,
    onTextSizeChangeFinished: () -> Unit,
    onSelectBrushType: (BrushType) -> Unit,
    onSelectBrushColor: (Int) -> Unit,
    onChangeBrushWidth: (Float) -> Unit,
    onAddSketchStroke: (List<NormalizedPoint>, Float, Float) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onClearAll: () -> Unit,
    onSaveSnap: () -> Unit,
    onShareSnap: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismissSavedBanner: () -> Unit,
    onKeepEditing: () -> Unit,
    onConfirmDiscard: () -> Unit,
    onSnackbarHandled: () -> Unit,
) {
    val context = LocalContext.current
    val localView = LocalView.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val snackbarHostState = remember { SnackbarHostState() }

    val loadFailedMsg = stringResource(R.string.studio_load_failed_snackbar)
    val saveFailedMsg = stringResource(R.string.studio_save_failed_snackbar)
    val shareFailedMsg = stringResource(R.string.studio_share_failed_snackbar)

    LaunchedEffect(uiState.snackbarEvent) {
        val event = uiState.snackbarEvent ?: return@LaunchedEffect
        val message =
            when (event) {
                StudioSnackbarEvent.LOAD_FAILED -> loadFailedMsg
                StudioSnackbarEvent.SAVE_FAILED -> saveFailedMsg
                StudioSnackbarEvent.SHARE_FAILED -> shareFailedMsg
            }
        snackbarHostState.currentSnackbarData?.dismiss()
        snackbarHostState.showSnackbar(
            message = message,
            duration = SnackbarDuration.Short,
        )
        onSnackbarHandled()
    }

    LaunchedEffect(uiState.activeEditingTextId, uiState.keyboardRequestToken) {
        if (uiState.activeEditingTextId != null && uiState.settings.autoShowKeyboardInTextMode) {
            delay(40)
            runCatching {
                focusRequester.requestFocus()
                keyboardController?.show()
                val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.showSoftInput(localView, InputMethodManager.SHOW_IMPLICIT)
            }
        }
    }

    LaunchedEffect(uiState.isDraggingOverTrash) {
        if (uiState.isDraggingOverTrash && uiState.settings.hapticFeedback) {
            localView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        }
    }

    val liveDragPoints = remember { mutableStateListOf<NormalizedPoint>() }

    BoxWithConstraints(
        modifier =
            Modifier
                .fillMaxSize()
                .background(ObsidianBackground),
    ) {
        val isLandscapeLayout = maxWidth > maxHeight && maxHeight < 500.dp

        Column(modifier = Modifier.fillMaxSize()) {
            StudioTopBar(
                canUndo = uiState.canUndo,
                canRedo = uiState.canRedo,
                hasAnnotations = uiState.hasAnnotations,
                isLoading = uiState.isLoading,
                isSaving = uiState.isSaving,
                isSharing = uiState.isSharing,
                onRetake = {
                    keyboardController?.hide()
                    onRetake()
                },
                onUndo = onUndo,
                onRedo = onRedo,
                onShare = {
                    keyboardController?.hide()
                    onShareSnap()
                },
                onSave = {
                    keyboardController?.hide()
                    onSaveSnap()
                },
                onClearAll = onClearAll,
                onOpenSettings = onOpenSettings,
            )

            if (isLandscapeLayout) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .weight(1f),
                ) {
                    StudioCanvasStage(
                        uiState = uiState,
                        annotationRenderer = annotationRenderer,
                        fontProvider = fontProvider,
                        focusRequester = focusRequester,
                        snackbarHostState = snackbarHostState,
                        liveDragPoints = liveDragPoints,
                        onAddNewTextAt = onAddNewTextAt,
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
                        onAddSketchStroke = onAddSketchStroke,
                        onDismissSavedBanner = onDismissSavedBanner,
                        modifier =
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Start)),
                    )

                    StudioSideToolDock(
                        uiState = uiState,
                        fontProvider = fontProvider,
                        onSelectTool = { tool ->
                            if (tool != ActiveAnnotationTool.TEXT) {
                                keyboardController?.hide()
                            }
                            onSelectTool(tool)
                        },
                        onAddNewText = { onAddNewTextAt(0.5f, 0.42f) },
                        onSelectTextColor = onSelectTextColor,
                        onSelectTextBgStyle = onSelectTextBgStyle,
                        onSelectTextFont = onSelectTextFont,
                        onChangeTextSize = onChangeTextSize,
                        onTextSizeChangeFinished = onTextSizeChangeFinished,
                        onSelectBrushType = onSelectBrushType,
                        onSelectBrushColor = onSelectBrushColor,
                        onChangeBrushWidth = onChangeBrushWidth,
                    )
                }
            } else {
                StudioCanvasStage(
                    uiState = uiState,
                    annotationRenderer = annotationRenderer,
                    fontProvider = fontProvider,
                    focusRequester = focusRequester,
                    snackbarHostState = snackbarHostState,
                    liveDragPoints = liveDragPoints,
                    onAddNewTextAt = onAddNewTextAt,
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
                    onAddSketchStroke = onAddSketchStroke,
                    onDismissSavedBanner = onDismissSavedBanner,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)),
                )

                StudioBottomToolDock(
                    uiState = uiState,
                    fontProvider = fontProvider,
                    onSelectTool = { tool ->
                        if (tool != ActiveAnnotationTool.TEXT) {
                            keyboardController?.hide()
                        }
                        onSelectTool(tool)
                    },
                    onAddNewText = { onAddNewTextAt(0.5f, 0.42f) },
                    onSelectTextColor = onSelectTextColor,
                    onSelectTextBgStyle = onSelectTextBgStyle,
                    onSelectTextFont = onSelectTextFont,
                    onChangeTextSize = onChangeTextSize,
                    onTextSizeChangeFinished = onTextSizeChangeFinished,
                    onSelectBrushType = onSelectBrushType,
                    onSelectBrushColor = onSelectBrushColor,
                    onChangeBrushWidth = onChangeBrushWidth,
                )
            }
        }
    }

    if (uiState.showDiscardDialog) {
        StudioDiscardDialog(
            onKeepEditing = onKeepEditing,
            onConfirmDiscard = onConfirmDiscard,
        )
    }
}

@Composable
private fun StudioCanvasStage(
    uiState: StudioUiState,
    annotationRenderer: AnnotationRenderer,
    fontProvider: FontProvider,
    focusRequester: FocusRequester,
    snackbarHostState: SnackbarHostState,
    liveDragPoints: androidx.compose.runtime.snapshots.SnapshotStateList<NormalizedPoint>,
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
    onDismissSavedBanner: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val keyboardController = LocalSoftwareKeyboardController.current

    BoxWithConstraints(
        modifier =
            modifier
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xFF07080C))
                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(22.dp))
                .then(if (!uiState.isLoading) Modifier.testTag("captured_frame_canvas") else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        val stageWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val stageHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val density = LocalDensity.current

        val capturedBitmap = uiState.baseBitmap?.takeIf { !it.isRecycled }
        if (uiState.isLoading && capturedBitmap == null) {
            CircularProgressIndicator(color = ShutterAmber, strokeWidth = 3.dp)
        } else {
            val bmpW = (capturedBitmap?.width ?: 1080).coerceAtLeast(1)
            val bmpH = (capturedBitmap?.height ?: 1440).coerceAtLeast(1)
            val bmpAspect = bmpW.toFloat() / bmpH.toFloat()
            val stageAspect = stageWidthPx / stageHeightPx

            val (imageWidthPx, imageHeightPx) =
                if (stageAspect > bmpAspect) {
                    val h = stageHeightPx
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
            val scaleRatio = scaleFactor / density.density

            val currentTextOverlays by rememberUpdatedState(uiState.doc.textOverlays)
            val currentActiveTool by rememberUpdatedState(uiState.activeTool)
            val currentEditingId by rememberUpdatedState(uiState.activeEditingTextId)
            val currentIsSaving by rememberUpdatedState(uiState.isSaving)

            Box(
                modifier =
                    Modifier
                        .size(width = imageWidthDp, height = imageHeightDp)
                        .clip(RoundedCornerShape(14.dp)),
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
                                            latestOverlaysProvider = { currentTextOverlays },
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
                                    scaleRatio = scaleRatio,
                                    fontScale = density.fontScale,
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
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier =
                                        Modifier
                                            .align(Alignment.TopStart)
                                            .onSizeChanged { actionRowSize = it }
                                            .offset {
                                                IntOffset(
                                                    x = (centerXPx - actionRowSize.width / 2f).roundToInt(),
                                                    y = (centerYPx + badgeSize.height / 2f + gapPx).roundToInt(),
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
                                                    tint = Color(0xFF140B00),
                                                    modifier = Modifier.size(14.dp),
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = stringResource(R.string.done_editing_text),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFF140B00),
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
                                                color = Color(0xCC1E222D),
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
                                                latestOverlaysProvider = { currentTextOverlays },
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

                // Drag-to-Trash Drop Zone
                androidx.compose.animation.AnimatedVisibility(
                    visible = uiState.draggingTextId != null,
                    enter = fadeIn(tween(140)),
                    exit = fadeOut(tween(140)),
                    modifier =
                        Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 12.dp),
                ) {
                    val trashScale by animateFloatAsState(
                        targetValue = if (uiState.isDraggingOverTrash) 1.15f else 1f,
                        animationSpec = tween(140),
                        label = "trash_zone_scale",
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (uiState.isDraggingOverTrash) CoralAlert else Color(0xD9161922),
                        border =
                            BorderStroke(
                                width = 1.5.dp,
                                color = if (uiState.isDraggingOverTrash) Color.White else CoralAlert.copy(alpha = 0.85f),
                            ),
                        modifier =
                            Modifier
                                .graphicsLayer(scaleX = trashScale, scaleY = trashScale)
                                .testTag("drag_to_trash_zone"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = stringResource(R.string.studio_drop_to_delete_cd),
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text =
                                    stringResource(
                                        if (uiState.isDraggingOverTrash) {
                                            R.string.studio_release_to_delete
                                        } else {
                                            R.string.studio_drag_here_to_delete
                                        },
                                    ),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                            )
                        }
                    }
                }
            }
        }

        if (uiState.settings.showWorkflowHints && uiState.draggingTextId == null) {
            Surface(
                shape = RoundedCornerShape(50),
                color = Color(0xCC12151E),
                border =
                    BorderStroke(
                        1.dp,
                        if (uiState.activeTool == ActiveAnnotationTool.TEXT) ShutterAmber else StudioCyan,
                    ),
                modifier =
                    Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector =
                            when {
                                uiState.activeEditingTextId != null -> Icons.Default.Keyboard
                                uiState.activeTool == ActiveAnnotationTool.TEXT -> Icons.Default.TextFields
                                uiState.activeTool == ActiveAnnotationTool.SKETCH -> Icons.Default.Brush
                                else -> Icons.Default.Check
                            },
                        contentDescription = null,
                        tint = if (uiState.activeTool == ActiveAnnotationTool.TEXT) ShutterAmber else StudioCyan,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text =
                            when {
                                uiState.activeEditingTextId != null -> stringResource(R.string.studio_hint_typing)
                                uiState.activeTool == ActiveAnnotationTool.TEXT ->
                                    stringResource(R.string.studio_hint_text_mode)
                                uiState.activeTool == ActiveAnnotationTool.SKETCH ->
                                    stringResource(
                                        R.string.studio_hint_sketch_mode_format,
                                        stringResource(uiState.brushType.labelRes()),
                                    )
                                else -> stringResource(R.string.studio_hint_choose_tool)
                            },
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                    )
                }
            }
        }

        androidx.compose.animation.AnimatedVisibility(
            visible = uiState.savedBannerVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 16.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = Color(0xF0112A28),
                border = BorderStroke(1.5.dp, MintSuccess),
                modifier =
                    Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(50))
                        .clickable(onClick = onDismissSavedBanner)
                        .testTag("saved_confirmation_banner"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = MintSuccess,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text =
                            stringResource(
                                when (uiState.saveConfirmation) {
                                    StudioSaveConfirmation.SAVED_TO_GALLERY ->
                                        R.string.studio_saved_to_gallery_confirmation
                                    StudioSaveConfirmation.SAVED_IN_APP_ONLY ->
                                        R.string.studio_saved_in_app_only_confirmation
                                },
                            ),
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                    )
                }
            }
        }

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
                contentColor = Color.White,
                actionColor = ShutterAmber,
                shape = RoundedCornerShape(14.dp),
            )
        }
    }
}

private fun Modifier.textTransformPointerInput(
    itemId: String,
    imageWidthPx: Float,
    imageHeightPx: Float,
    latestOverlaysProvider: () -> List<me.azraftaohid.snapnote.core.model.TextOverlayItem>,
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
                        if (accumulatedMovePx > 4f && panChange != Offset.Zero) {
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
