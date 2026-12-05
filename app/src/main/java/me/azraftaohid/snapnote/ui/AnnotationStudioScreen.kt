package me.azraftaohid.snapnote.ui

import android.content.Context
import android.graphics.Bitmap
import android.view.HapticFeedbackConstants
import android.view.inputmethod.InputMethodManager
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.azraftaohid.snapnote.core.designsystem.ColorSwatchRow
import me.azraftaohid.snapnote.R
import me.azraftaohid.snapnote.core.designsystem.labelRes
import me.azraftaohid.snapnote.core.designsystem.toComposeFontFamily
import me.azraftaohid.snapnote.core.model.ActiveAnnotationTool
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.NormalizedPoint
import me.azraftaohid.snapnote.core.model.SketchStroke
import me.azraftaohid.snapnote.core.model.SnapNoteSettings
import me.azraftaohid.snapnote.core.model.TextBgStyle
import me.azraftaohid.snapnote.core.model.TextFontOption
import me.azraftaohid.snapnote.core.model.TextOverlayItem
import me.azraftaohid.snapnote.ui.theme.CoralAlert
import me.azraftaohid.snapnote.ui.theme.MintSuccess
import me.azraftaohid.snapnote.ui.theme.ObsidianBackground
import me.azraftaohid.snapnote.ui.theme.ObsidianElevated
import me.azraftaohid.snapnote.ui.theme.ObsidianSurface
import me.azraftaohid.snapnote.ui.theme.ShutterAmber
import me.azraftaohid.snapnote.ui.theme.StudioCyan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay

@Composable
fun AnnotationStudioScreen(
    uiState: EditorUiState,
    settings: SnapNoteSettings,
    onRetake: () -> Unit,
    onSelectTool: (ActiveAnnotationTool) -> Unit,
    onAddNewTextAt: (Float, Float) -> Unit,
    onFocusTextOverlay: (String) -> Unit,
    onUpdateActiveText: (String) -> Unit,
    onFinishTextEditing: () -> Unit,
    onDeleteTextOverlay: (String) -> Unit,
    onMoveTextOverlay: (String, Float, Float) -> Unit,
    onScaleTextOverlay: (String, Float) -> Unit = { _, _ -> },
    onUpdateTextDragState: (String?, Boolean) -> Unit = { _, _ -> },
    onCompleteTextDrag: (String) -> Unit = {},
    onSelectTextColor: (Int) -> Unit,
    onSelectTextBgStyle: (TextBgStyle) -> Unit,
    onSelectTextFont: (TextFontOption) -> Unit,
    onChangeTextSize: (Float) -> Unit,
    onSelectBrushType: (BrushType) -> Unit,
    onSelectBrushColor: (Int) -> Unit,
    onChangeBrushWidth: (Float) -> Unit,
    onAddSketchStroke: (List<NormalizedPoint>) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onClearAll: () -> Unit,
    onSaveSnap: () -> Unit,
    onShareSnap: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismissSavedMessage: () -> Unit
) {
    val context = LocalContext.current
    val localView = LocalView.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }

    // Auto-focus & raise software keyboard immediately when entering text input overlay on captured frame
    LaunchedEffect(uiState.activeEditingTextId, uiState.keyboardRequestToken) {
        if (uiState.activeEditingTextId != null && settings.autoShowKeyboardInTextMode) {
            delay(40)
            runCatching {
                focusRequester.requestFocus()
                keyboardController?.show()
                val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.showSoftInput(localView, InputMethodManager.SHOW_IMPLICIT)
            }
        }
    }

    // Haptic feedback when dragging enters the trash drop zone
    LaunchedEffect(uiState.isDraggingOverTrash) {
        if (uiState.isDraggingOverTrash && settings.hapticFeedback) {
            localView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        }
    }

    val liveDragPoints = remember { mutableStateListOf<NormalizedPoint>() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBackground)
            .imePadding()
    ) {
        // 1. Top Studio Action Bar
        StudioTopBar(
            canUndo = uiState.undoStack.isNotEmpty(),
            canRedo = uiState.redoStack.isNotEmpty(),
            hasAnnotations = uiState.strokes.isNotEmpty() || uiState.textOverlays.any { it.text.isNotBlank() },
            isSaving = uiState.isSaving,
            onRetake = {
                keyboardController?.hide()
                onRetake()
            },
            onUndo = onUndo,
            onRedo = onRedo,
            onClearAll = onClearAll,
            onOpenSettings = onOpenSettings,
            onShare = {
                keyboardController?.hide()
                onShareSnap()
            },
            onSave = {
                keyboardController?.hide()
                onSaveSnap()
            }
        )

        // 2. Interactive Captured Frame Canvas (Exact aspect-ratio fitted container so 0..1 coordinates match saved bitmap 1:1)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xFF07080C))
                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(22.dp))
                .testTag("captured_frame_canvas"),
            contentAlignment = Alignment.Center
        ) {
            val stageWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val stageHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
            val density = LocalDensity.current

            val capturedBitmap: Bitmap? = uiState.capturedBitmap
            val bmpW = (capturedBitmap?.width ?: 1080).coerceAtLeast(1)
            val bmpH = (capturedBitmap?.height ?: 1440).coerceAtLeast(1)
            val bmpAspect = bmpW.toFloat() / bmpH.toFloat()
            val stageAspect = stageWidthPx / stageHeightPx

            // Fit exact bitmap aspect ratio inside stage without cropping
            val (imageWidthPx, imageHeightPx) = if (stageAspect > bmpAspect) {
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
            val screenScaleFactor = (min(imageWidthPx, imageHeightPx) / 390f).coerceAtLeast(0.25f)
            val scaleRatio = screenScaleFactor / density.density

            val currentTextOverlays by rememberUpdatedState(uiState.textOverlays)

            // Exact Bitmap Coordinate Space Box
            Box(
                modifier = Modifier
                    .size(width = imageWidthDp, height = imageHeightDp)
                    .clip(RoundedCornerShape(14.dp))
            ) {
                if (capturedBitmap != null) {
                    Image(
                        bitmap = capturedBitmap.asImageBitmap(),
                        contentDescription = "Captured frame for annotation",
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Gesture Detector Layer for Freehand Sketching OR Tap-to-Place Text
                val currentActiveTool by rememberUpdatedState(uiState.activeTool)
                val currentEditingId by rememberUpdatedState(uiState.activeEditingTextId)

                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(uiState.activeTool, uiState.activeEditingTextId) {
                            if (currentActiveTool == ActiveAnnotationTool.SKETCH) {
                                detectDragGestures(
                                    onDragStart = { offset ->
                                        liveDragPoints.clear()
                                        liveDragPoints.add(
                                            NormalizedPoint(
                                                x = (offset.x / size.width).coerceIn(0f, 1f),
                                                y = (offset.y / size.height).coerceIn(0f, 1f)
                                            )
                                        )
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        liveDragPoints.add(
                                            NormalizedPoint(
                                                x = (change.position.x / size.width).coerceIn(0f, 1f),
                                                y = (change.position.y / size.height).coerceIn(0f, 1f)
                                            )
                                        )
                                    },
                                    onDragEnd = {
                                        if (liveDragPoints.isNotEmpty()) {
                                            onAddSketchStroke(liveDragPoints.toList())
                                            liveDragPoints.clear()
                                        }
                                    },
                                    onDragCancel = {
                                        liveDragPoints.clear()
                                    }
                                )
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
                                    }
                                )
                            }
                        }
                        .testTag("sketch_drawing_surface")
                ) {
                    // Draw committed strokes
                    uiState.strokes.forEach { stroke ->
                        drawSketchStrokeOnCanvas(stroke)
                    }

                    // Draw live in-progress stroke
                    if (liveDragPoints.isNotEmpty()) {
                        val tempStroke = SketchStroke(
                            id = "live_preview",
                            points = liveDragPoints,
                            colorArgb = uiState.currentBrushColorArgb,
                            strokeWidthDp = uiState.currentBrushWidthDp,
                            brushType = uiState.currentBrushType
                        )
                        drawSketchStrokeOnCanvas(tempStroke)
                    }
                }

                // 3. Direct On-Image Text Overlays (Centered at exact normalizedX, normalizedY of the image, with Auto-Lift when editing low badges)
                uiState.textOverlays.forEach { item ->
                    val isCurrentlyEditing = uiState.activeEditingTextId == item.id
                    val isBeingDragged = uiState.draggingTextId == item.id
                    var badgeSize by remember(item.id) { mutableStateOf(IntSize.Zero) }
                    var actionRowSize by remember(item.id) { mutableStateOf(IntSize.Zero) }

                    // Auto-lift text above keyboard when actively editing a badge placed in the lower half of the photo
                    val targetNormalizedY = if (isCurrentlyEditing && !isBeingDragged && item.normalizedY > 0.54f) {
                        0.32f
                    } else {
                        item.normalizedY
                    }
                    val effectiveNormalizedY by animateFloatAsState(
                        targetValue = targetNormalizedY.coerceIn(0.02f, 0.98f),
                        animationSpec = tween(durationMillis = if (isBeingDragged) 0 else 200),
                        label = "text_badge_y_${item.id}"
                    )

                    val centerXPx = item.normalizedX.coerceIn(0.02f, 0.98f) * imageWidthPx
                    val centerYPx = effectiveNormalizedY * imageHeightPx
                    val maxBadgeWidthDp = with(density) { (imageWidthPx * 0.78f).toDp() }

                    val dragScale by animateFloatAsState(
                        targetValue = if (isBeingDragged && uiState.isDraggingOverTrash) 0.82f else 1f,
                        animationSpec = tween(durationMillis = 150),
                        label = "badge_drag_scale_${item.id}"
                    )

                    // Text Badge Box (100% identical geometry during editing, after Done, and on Save)
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .offset {
                                IntOffset(
                                    x = (centerXPx - badgeSize.width / 2f).roundToInt(),
                                    y = (centerYPx - badgeSize.height / 2f).roundToInt()
                                )
                            }
                            .graphicsLayer(
                                scaleX = dragScale,
                                scaleY = dragScale,
                                alpha = if (isBeingDragged && uiState.isDraggingOverTrash) 0.7f else 1f
                            )
                            .widthIn(max = maxBadgeWidthDp)
                            .onSizeChanged { badgeSize = it }
                            .pointerInput(item.id, imageWidthPx, imageHeightPx) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    var didTransform = false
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
                                                onScaleTextOverlay(item.id, zoomChange)
                                            }
                                            if (accumulatedMovePx > 4f && panChange != Offset.Zero) {
                                                didTransform = true
                                                val dx = panChange.x / imageWidthPx
                                                val dy = panChange.y / imageHeightPx
                                                onMoveTextOverlay(item.id, dx, dy)
                                                val latest = currentTextOverlays.find { it.id == item.id } ?: item
                                                val nextX = (latest.normalizedX + dx).coerceIn(0.02f, 0.98f)
                                                val nextY = (latest.normalizedY + dy).coerceIn(0.02f, 0.98f)
                                                val overTrash = nextY < 0.16f && nextX in 0.30f..0.70f
                                                onUpdateTextDragState(item.id, overTrash)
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

                                    if (didTransform) {
                                        onCompleteTextDrag(item.id)
                                    }
                                }
                            }
                    ) {
                        if (isCurrentlyEditing) {
                            DirectOnImageTextField(
                                item = item,
                                scaleRatio = scaleRatio,
                                fontScale = density.fontScale,
                                focusRequester = focusRequester,
                                onValueChange = onUpdateActiveText,
                                onDone = {
                                    keyboardController?.hide()
                                    onFinishTextEditing()
                                }
                            )
                        } else if (item.text.isNotBlank()) {
                            CommittedTextBadgeOnImage(
                                item = item,
                                scaleRatio = scaleRatio,
                                fontScale = density.fontScale,
                                onClick = { onFocusTextOverlay(item.id) }
                            )
                        }
                    }

                    // Independent Floating Done / Delete Row positioned below the active badge without affecting badgeSize
                    if (isCurrentlyEditing && !isBeingDragged) {
                        val gapPx = with(density) { 6.dp.toPx() }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .onSizeChanged { actionRowSize = it }
                                .offset {
                                    IntOffset(
                                        x = (centerXPx - actionRowSize.width / 2f).roundToInt(),
                                        y = (centerYPx + badgeSize.height / 2f + gapPx).roundToInt()
                                    )
                                }
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = ShutterAmber,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable {
                                        keyboardController?.hide()
                                        onFinishTextEditing()
                                    }
                                    .testTag("done_text_editing_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = stringResource(R.string.done_editing_text),
                                        tint = Color(0xFF140B00),
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = stringResource(R.string.done_editing_text),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF140B00)
                                    )
                                }
                            }

                            if (item.text.isNotEmpty()) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color(0xCC1E222D),
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .clickable { onDeleteTextOverlay(item.id) }
                                        .testTag("clear_active_text_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Remove text layer",
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 3b. Animated Drag-to-Trash Drop Zone at top-center of image box while dragging a text badge
                androidx.compose.animation.AnimatedVisibility(
                    visible = uiState.draggingTextId != null,
                    enter = fadeIn(tween(140)),
                    exit = fadeOut(tween(140)),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp)
                ) {
                    val trashScale by animateFloatAsState(
                        targetValue = if (uiState.isDraggingOverTrash) 1.15f else 1f,
                        animationSpec = tween(140),
                        label = "trash_zone_scale"
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (uiState.isDraggingOverTrash) CoralAlert else Color(0xD9161922),
                        border = androidx.compose.foundation.BorderStroke(
                            width = 1.5.dp,
                            color = if (uiState.isDraggingOverTrash) Color.White else CoralAlert.copy(alpha = 0.85f)
                        ),
                        modifier = Modifier
                            .graphicsLayer(
                                scaleX = trashScale,
                                scaleY = trashScale
                            )
                            .testTag("drag_to_trash_zone")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "Drop here to delete text",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (uiState.isDraggingOverTrash) "Release to Delete" else "Drag Here to Delete",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            // 4. Optional Floating Mode Hint Banner at Top of Captured Frame (hidden by default)
            if (settings.showWorkflowHints && uiState.draggingTextId == null) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color(0xCC12151E),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (uiState.activeTool == ActiveAnnotationTool.TEXT) ShutterAmber else StudioCyan
                    ),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = when {
                                uiState.activeEditingTextId != null -> Icons.Default.Keyboard
                                uiState.activeTool == ActiveAnnotationTool.TEXT -> Icons.Default.TextFields
                                uiState.activeTool == ActiveAnnotationTool.SKETCH -> Icons.Default.Brush
                                else -> Icons.Default.Check
                            },
                            contentDescription = null,
                            tint = if (uiState.activeTool == ActiveAnnotationTool.TEXT) ShutterAmber else StudioCyan,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = when {
                                uiState.activeEditingTextId != null ->
                                    "Typing directly on photo • Drag or pinch badge"
                                uiState.activeTool == ActiveAnnotationTool.TEXT ->
                                    "Tap anywhere on photo to type text • Drag or pinch text"
                                uiState.activeTool == ActiveAnnotationTool.SKETCH ->
                                    "Draw freehand on photo • ${stringResource(uiState.currentBrushType.labelRes())}"
                                else ->
                                    "Choose annotation tool below"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }
                }
            }

            // 5. Saved Confirmation Toast Banner on Canvas
            androidx.compose.animation.AnimatedVisibility(
                visible = uiState.lastSavedMessage != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 16.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color(0xF0112A28),
                    border = androidx.compose.foundation.BorderStroke(1.5.dp, MintSuccess),
                    modifier = Modifier
                        .clickable { onDismissSavedMessage() }
                        .testTag("saved_confirmation_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = MintSuccess,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = uiState.lastSavedMessage.orEmpty(),
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White
                        )
                    }
                }
            }
        }

        // 3. Bottom Contextual Tool Dock (Text Styling Strip OR Freehand Brush Dock + Mode Switcher)
        StudioBottomToolDock(
            uiState = uiState,
            onSelectTool = { tool ->
                if (tool != ActiveAnnotationTool.TEXT) {
                    keyboardController?.hide()
                }
                onSelectTool(tool)
            },
            onAddNewText = {
                onAddNewTextAt(0.5f, 0.42f)
            },
            onDoneTextEditing = {
                keyboardController?.hide()
                onFinishTextEditing()
            },
            onSelectTextColor = onSelectTextColor,
            onSelectTextBgStyle = onSelectTextBgStyle,
            onSelectTextFont = onSelectTextFont,
            onChangeTextSize = onChangeTextSize,
            onSelectBrushType = onSelectBrushType,
            onSelectBrushColor = onSelectBrushColor,
            onChangeBrushWidth = onChangeBrushWidth
        )
    }
}

@Composable
private fun DirectOnImageTextField(
    item: TextOverlayItem,
    scaleRatio: Float,
    fontScale: Float,
    focusRequester: FocusRequester,
    onValueChange: (String) -> Unit,
    onDone: () -> Unit
) {
    val textColor = when (item.bgStyle) {
        TextBgStyle.SOLID_BANNER -> {
            if (item.colorArgb == 0xFFFFFFFF.toInt() || item.colorArgb == 0xFFFFE600.toInt()) {
                Color(0xFF12141C)
            } else {
                Color.White
            }
        }
        else -> Color(item.colorArgb)
    }

    val containerBg = when (item.bgStyle) {
        TextBgStyle.TRANSLUCENT_PILL -> Color(0xBF0E1118)
        TextBgStyle.SOLID_BANNER -> Color(item.colorArgb)
        TextBgStyle.OUTLINE_SHADOW -> Color(0x40000000)
        TextBgStyle.TECHNICAL_STAMP -> Color(0x990A0C12)
    }

    val radiusDp = when (item.bgStyle) {
        TextBgStyle.TECHNICAL_STAMP -> (4f * scaleRatio).dp
        TextBgStyle.SOLID_BANNER -> (12f * scaleRatio).dp
        else -> (18f * scaleRatio).dp
    }
    val borderShape = RoundedCornerShape(radiusDp)
    val scaledFontSp = ((item.fontSizeSp * scaleRatio) / fontScale.coerceAtLeast(0.5f)).coerceAtLeast(11f)
    val padHDp = (14f * scaleRatio).dp
    val padVDp = (8f * scaleRatio).dp

    Box(
        modifier = Modifier
            .shadow(8.dp, borderShape)
            .clip(borderShape)
            .background(containerBg)
            .border(
                width = 1.5.dp,
                color = ShutterAmber,
                shape = borderShape
            )
            .padding(horizontal = padHDp, vertical = padVDp)
    ) {
        BasicTextField(
            value = item.text,
            onValueChange = onValueChange,
            textStyle = TextStyle(
                fontFamily = item.fontOption.toComposeFontFamily(),
                fontWeight = FontWeight.Bold,
                fontSize = scaledFontSp.sp,
                color = textColor,
                textAlign = TextAlign.Center,
                shadow = if (item.bgStyle == TextBgStyle.OUTLINE_SHADOW) {
                    Shadow(
                        color = Color.Black,
                        offset = Offset(2f, 3f),
                        blurRadius = 8f
                    )
                } else {
                    null
                }
            ),
            cursorBrush = SolidColor(ShutterAmber),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
            decorationBox = { innerTextField ->
                Box(contentAlignment = Alignment.Center) {
                    if (item.text.isEmpty()) {
                        Text(
                            text = stringResource(R.string.placeholder_type_on_photo),
                            style = TextStyle(
                                fontFamily = item.fontOption.toComposeFontFamily(),
                                fontWeight = FontWeight.Medium,
                                fontSize = (scaledFontSp * 0.85f).coerceAtLeast(11f).sp,
                                color = textColor.copy(alpha = 0.55f),
                                textAlign = TextAlign.Center
                            )
                        )
                    }
                    innerTextField()
                }
            },
            modifier = Modifier
                .focusRequester(focusRequester)
                .testTag("on_image_text_input")
        )
    }
}

@Composable
private fun CommittedTextBadgeOnImage(
    item: TextOverlayItem,
    scaleRatio: Float,
    fontScale: Float,
    onClick: () -> Unit
) {
    val textColor = when (item.bgStyle) {
        TextBgStyle.SOLID_BANNER -> {
            if (item.colorArgb == 0xFFFFFFFF.toInt() || item.colorArgb == 0xFFFFE600.toInt()) {
                Color(0xFF12141C)
            } else {
                Color.White
            }
        }
        else -> Color(item.colorArgb)
    }

    val containerBg = when (item.bgStyle) {
        TextBgStyle.TRANSLUCENT_PILL -> Color(0xBF0E1118)
        TextBgStyle.SOLID_BANNER -> Color(item.colorArgb)
        TextBgStyle.OUTLINE_SHADOW -> Color.Transparent
        TextBgStyle.TECHNICAL_STAMP -> Color(0x990A0C12)
    }

    val radiusDp = when (item.bgStyle) {
        TextBgStyle.TECHNICAL_STAMP -> (4f * scaleRatio).dp
        TextBgStyle.SOLID_BANNER -> (12f * scaleRatio).dp
        else -> (18f * scaleRatio).dp
    }
    val shape = RoundedCornerShape(radiusDp)
    val scaledFontSp = ((item.fontSizeSp * scaleRatio) / fontScale.coerceAtLeast(0.5f)).coerceAtLeast(11f)
    val padHDp = (14f * scaleRatio).dp
    val padVDp = (8f * scaleRatio).dp

    Box(
        modifier = Modifier
            .clip(shape)
            .background(containerBg)
            .then(
                when (item.bgStyle) {
                    TextBgStyle.TRANSLUCENT_PILL -> Modifier.border(
                        (1f * scaleRatio).coerceAtLeast(0.8f).dp,
                        Color(item.colorArgb).copy(alpha = 0.55f),
                        shape
                    )
                    TextBgStyle.TECHNICAL_STAMP -> Modifier.border(
                        (2f * scaleRatio).coerceAtLeast(1.2f).dp,
                        Color(item.colorArgb),
                        shape
                    )
                    else -> Modifier
                }
            )
            .clickable(onClick = onClick)
            .padding(horizontal = padHDp, vertical = padVDp)
            .testTag("committed_text_badge_${item.id}")
    ) {
        Text(
            text = item.text,
            style = TextStyle(
                fontFamily = item.fontOption.toComposeFontFamily(),
                fontWeight = FontWeight.Bold,
                fontSize = scaledFontSp.sp,
                color = textColor,
                textAlign = TextAlign.Center,
                shadow = if (item.bgStyle == TextBgStyle.OUTLINE_SHADOW) {
                    Shadow(
                        color = Color.Black,
                        offset = Offset(2f, 3f),
                        blurRadius = 8f
                    )
                } else {
                    null
                }
            )
        )
    }
}

@Composable
private fun StudioTopBar(
    canUndo: Boolean,
    canRedo: Boolean,
    hasAnnotations: Boolean,
    isSaving: Boolean,
    onRetake: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onClearAll: () -> Unit,
    onOpenSettings: () -> Unit,
    onShare: () -> Unit,
    onSave: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left: Camera button (omits "Retake" text so user can seamlessly take next photo or return to viewfinder)
        StudioRoundIconButton(
            icon = Icons.Default.CameraAlt,
            contentDescription = stringResource(R.string.capture_photo),
            enabled = true,
            highlightBorder = true,
            testTag = "retake_photo_button",
            onClick = onRetake
        )

        // Center & Right: Consistently styled round icon buttons + Amber Save icon button
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StudioRoundIconButton(
                icon = Icons.AutoMirrored.Filled.Undo,
                contentDescription = stringResource(R.string.undo_action),
                enabled = canUndo,
                testTag = "undo_button",
                onClick = onUndo
            )
            StudioRoundIconButton(
                icon = Icons.AutoMirrored.Filled.Redo,
                contentDescription = stringResource(R.string.redo_action),
                enabled = canRedo,
                testTag = "redo_button",
                onClick = onRedo
            )
            StudioRoundIconButton(
                icon = Icons.Default.DeleteSweep,
                contentDescription = stringResource(R.string.clear_annotations),
                enabled = hasAnnotations,
                testTag = "clear_annotations_button",
                onClick = onClearAll
            )
            StudioRoundIconButton(
                icon = Icons.Default.Share,
                contentDescription = stringResource(R.string.share_annotated_photo),
                enabled = true,
                testTag = "share_snap_button",
                onClick = onShare
            )
            StudioRoundIconButton(
                icon = Icons.Default.Settings,
                contentDescription = stringResource(R.string.open_settings),
                enabled = true,
                testTag = "editor_settings_button",
                onClick = onOpenSettings
            )

            // Prominent Amber Round Save Icon Button (no truncated "S" text)
            Box(
                modifier = Modifier
                    .requiredSize(42.dp)
                    .clip(CircleShape)
                    .background(
                        color = if (isSaving) ShutterAmber.copy(alpha = 0.6f) else ShutterAmber,
                        shape = CircleShape
                    )
                    .border(
                        width = 1.dp,
                        color = ShutterAmber,
                        shape = CircleShape
                    )
                    .clickable(enabled = !isSaving, onClick = onSave)
                    .testTag("save_snap_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Download,
                    contentDescription = stringResource(R.string.save_annotated_photo),
                    tint = Color(0xFF140B00),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun StudioRoundIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    enabled: Boolean,
    testTag: String,
    highlightBorder: Boolean = false,
    onClick: () -> Unit
) {
    val borderColor = when {
        highlightBorder -> ShutterAmber.copy(alpha = 0.7f)
        enabled -> Color.White.copy(alpha = 0.22f)
        else -> Color.White.copy(alpha = 0.08f)
    }
    Box(
        modifier = Modifier
            .requiredSize(42.dp)
            .clip(CircleShape)
            .background(ObsidianSurface, CircleShape)
            .border(
                width = 1.dp,
                color = borderColor,
                shape = CircleShape
            )
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) Color.White else Color.White.copy(alpha = 0.28f),
            modifier = Modifier.size(19.dp)
        )
    }
}

@Composable
private fun StudioBottomToolDock(
    uiState: EditorUiState,
    onSelectTool: (ActiveAnnotationTool) -> Unit,
    onAddNewText: () -> Unit,
    onDoneTextEditing: () -> Unit,
    onSelectTextColor: (Int) -> Unit,
    onSelectTextBgStyle: (TextBgStyle) -> Unit,
    onSelectTextFont: (TextFontOption) -> Unit,
    onChangeTextSize: (Float) -> Unit,
    onSelectBrushType: (BrushType) -> Unit,
    onSelectBrushColor: (Int) -> Unit,
    onChangeBrushWidth: (Float) -> Unit
) {
    Surface(
        color = ObsidianSurface,
        tonalElevation = 8.dp,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Contextual Sub-Panel: Text Styling Controls OR Freehand Sketch Brush Controls
            when (uiState.activeTool) {
                ActiveAnnotationTool.TEXT -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 640.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Row 1: Font & Badge Style Chips + Add Text button
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = ObsidianElevated,
                                border = androidx.compose.foundation.BorderStroke(1.dp, ShutterAmber),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable(onClick = onAddNewText)
                                    .testTag("add_another_text_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = null,
                                        tint = ShutterAmber,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Add Text",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = ShutterAmber
                                    )
                                }
                            }

                            TextBgStyle.entries.forEach { bg ->
                                val selected = uiState.currentTextBgStyle == bg
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectTextBgStyle(bg) },
                                    label = { Text(stringResource(bg.labelRes()), fontSize = 12.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = ShutterAmber,
                                        selectedLabelColor = Color(0xFF140B00)
                                    ),
                                    modifier = Modifier.testTag("editor_text_bg_${bg.name.lowercase()}")
                                )
                            }

                            TextFontOption.entries.forEach { fontOpt ->
                                val selected = uiState.currentTextFont == fontOpt
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectTextFont(fontOpt) },
                                    label = {
                                        Text(
                                            text = stringResource(fontOpt.labelRes()),
                                            fontFamily = fontOpt.toComposeFontFamily(),
                                            fontSize = 12.sp
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = StudioCyan,
                                        selectedLabelColor = Color(0xFF001E2C)
                                    ),
                                    modifier = Modifier.testTag("editor_text_font_${fontOpt.name.lowercase()}")
                                )
                            }
                        }

                        // Row 2: Color Swatches & Size Slider
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                ColorSwatchRow(
                                    selectedColorArgb = uiState.currentTextColorArgb,
                                    onSelectColor = onSelectTextColor,
                                    tagPrefix = "editor_text_color"
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.width(120.dp)
                            ) {
                                Text(
                                    text = "${uiState.currentTextSizeSp.roundToInt()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ShutterAmber
                                )
                                Slider(
                                    value = uiState.currentTextSizeSp,
                                    onValueChange = onChangeTextSize,
                                    valueRange = 14f..48f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = ShutterAmber,
                                        activeTrackColor = ShutterAmber
                                    ),
                                    modifier = Modifier.testTag("editor_text_size_slider")
                                )
                            }
                        }
                    }
                }

                ActiveAnnotationTool.SKETCH -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 640.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Row 1: Brush Types (Pen, Highlighter, Arrow, Neon)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            BrushType.entries.forEach { brush ->
                                val selected = uiState.currentBrushType == brush
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectBrushType(brush) },
                                    label = { Text(stringResource(brush.labelRes()), fontSize = 12.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = StudioCyan,
                                        selectedLabelColor = Color(0xFF001E2C)
                                    ),
                                    modifier = Modifier.testTag("editor_brush_type_${brush.name.lowercase()}")
                                )
                            }
                        }

                        // Row 2: Brush Colors & Stroke Width Slider
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                ColorSwatchRow(
                                    selectedColorArgb = uiState.currentBrushColorArgb,
                                    onSelectColor = onSelectBrushColor,
                                    tagPrefix = "editor_brush_color"
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.width(120.dp)
                            ) {
                                Text(
                                    text = "${uiState.currentBrushWidthDp.roundToInt()}dp",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StudioCyan
                                )
                                Slider(
                                    value = uiState.currentBrushWidthDp,
                                    onValueChange = onChangeBrushWidth,
                                    valueRange = 2f..22f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = StudioCyan,
                                        activeTrackColor = StudioCyan
                                    ),
                                    modifier = Modifier.testTag("editor_brush_width_slider")
                                )
                            }
                        }
                    }
                }

                ActiveAnnotationTool.NONE -> Unit
            }

            if (uiState.activeTool != ActiveAnnotationTool.NONE) {
                Spacer(modifier = Modifier.height(10.dp))
            }

            // Primary Mode Switcher Pill Bar: Instant Text (Aa) vs Freehand Sketch (Brush)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(ObsidianElevated)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val isTextActive = uiState.activeTool == ActiveAnnotationTool.TEXT
                val isSketchActive = uiState.activeTool == ActiveAnnotationTool.SKETCH

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isTextActive) ShutterAmber else Color.Transparent)
                        .clickable { onSelectTool(ActiveAnnotationTool.TEXT) }
                        .testTag("mode_tab_text"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.TextFields,
                            contentDescription = null,
                            tint = if (isTextActive) Color(0xFF140B00) else Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Direct Text (Aa)",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isTextActive) Color(0xFF140B00) else Color.White
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSketchActive) StudioCyan else Color.Transparent)
                        .clickable { onSelectTool(ActiveAnnotationTool.SKETCH) }
                        .testTag("mode_tab_sketch"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Brush,
                            contentDescription = null,
                            tint = if (isSketchActive) Color(0xFF001E2C) else Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Freehand Sketch",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isSketchActive) Color(0xFF001E2C) else Color.White
                        )
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawSketchStrokeOnCanvas(stroke: SketchStroke) {
    if (stroke.points.isEmpty()) return
    val w = size.width
    val h = size.height
    val scaleFactor = min(w, h) / 390f
    val strokePx = (stroke.strokeWidthDp * scaleFactor).coerceAtLeast(3f)
    val baseColor = Color(stroke.colorArgb)

    when (stroke.brushType) {
        BrushType.INK_PEN -> {
            drawSmoothComposePath(
                points = stroke.points,
                w = w,
                h = h,
                color = baseColor,
                strokeWidth = strokePx,
                cap = StrokeCap.Round
            )
        }
        BrushType.HIGHLIGHTER -> {
            drawSmoothComposePath(
                points = stroke.points,
                w = w,
                h = h,
                color = baseColor.copy(alpha = 0.44f),
                strokeWidth = strokePx * 2.4f,
                cap = StrokeCap.Square
            )
        }
        BrushType.NEON_GLOW -> {
            drawSmoothComposePath(
                points = stroke.points,
                w = w,
                h = h,
                color = baseColor.copy(alpha = 0.35f),
                strokeWidth = strokePx * 2.8f,
                cap = StrokeCap.Round
            )
            drawSmoothComposePath(
                points = stroke.points,
                w = w,
                h = h,
                color = Color.White,
                strokeWidth = strokePx * 0.7f,
                cap = StrokeCap.Round
            )
        }
        BrushType.ARROW_CALLOUT -> {
            val first = stroke.points.first()
            val last = stroke.points.last()
            val start = Offset(first.x * w, first.y * h)
            val end = Offset(last.x * w, last.y * h)
            drawLine(
                color = baseColor,
                start = start,
                end = end,
                strokeWidth = strokePx * 1.2f,
                cap = StrokeCap.Round
            )
            val angle = atan2((end.y - start.y).toDouble(), (end.x - start.x).toDouble())
            val headLen = strokePx * 4.5f
            val wingAngle = Math.toRadians(28.0)
            val p1 = Offset(
                x = end.x - (headLen * cos(angle - wingAngle)).toFloat(),
                y = end.y - (headLen * sin(angle - wingAngle)).toFloat()
            )
            val p2 = Offset(
                x = end.x - (headLen * cos(angle + wingAngle)).toFloat(),
                y = end.y - (headLen * sin(angle + wingAngle)).toFloat()
            )
            drawLine(
                color = baseColor,
                start = end,
                end = p1,
                strokeWidth = strokePx * 1.2f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = baseColor,
                start = end,
                end = p2,
                strokeWidth = strokePx * 1.2f,
                cap = StrokeCap.Round
            )
        }
    }
}

private fun DrawScope.drawSmoothComposePath(
    points: List<NormalizedPoint>,
    w: Float,
    h: Float,
    color: Color,
    strokeWidth: Float,
    cap: StrokeCap
) {
    if (points.size == 1) {
        val pt = points.first()
        drawCircle(
            color = color,
            radius = strokeWidth / 2f,
            center = Offset(pt.x * w, pt.y * h)
        )
        return
    }
    val path = Path()
    val first = points.first()
    path.moveTo(first.x * w, first.y * h)
    for (i in 1 until points.size) {
        val prev = points[i - 1]
        val curr = points[i]
        val midX = ((prev.x + curr.x) / 2f) * w
        val midY = ((prev.y + curr.y) / 2f) * h
        path.quadraticTo(prev.x * w, prev.y * h, midX, midY)
    }
    val last = points.last()
    path.lineTo(last.x * w, last.y * h)
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = strokeWidth, cap = cap, join = StrokeJoin.Round)
    )
}
