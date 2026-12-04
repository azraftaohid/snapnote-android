package me.azraftaohid.snapnote.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import me.azraftaohid.snapnote.R
import me.azraftaohid.snapnote.core.model.ActiveAnnotationTool
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.NormalizedPoint
import me.azraftaohid.snapnote.core.model.PostCaptureBehavior
import me.azraftaohid.snapnote.core.model.SavedSnapItem
import me.azraftaohid.snapnote.core.model.SketchStroke
import me.azraftaohid.snapnote.core.model.SnapNoteSettings
import me.azraftaohid.snapnote.core.model.TextBgStyle
import me.azraftaohid.snapnote.core.model.TextFontOption
import me.azraftaohid.snapnote.core.model.TextOverlayItem
import me.azraftaohid.snapnote.data.SnapNoteRepository
import java.util.UUID
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class WorkspaceStage {
    CAMERA_VIEWFINDER,
    RECENT_CAPTURES,
    ANNOTATION_STUDIO
}

data class EditorHistorySnapshot(
    val strokes: List<SketchStroke>,
    val textOverlays: List<TextOverlayItem>
)

data class EditorUiState(
    val stage: WorkspaceStage = WorkspaceStage.CAMERA_VIEWFINDER,
    val annotationOriginStage: WorkspaceStage = WorkspaceStage.CAMERA_VIEWFINDER,
    val capturedBitmap: Bitmap? = null,
    val editingSavedSnapId: String? = null,
    val activeTool: ActiveAnnotationTool = ActiveAnnotationTool.TEXT,
    val textOverlays: List<TextOverlayItem> = emptyList(),
    val activeEditingTextId: String? = null,
    val draggingTextId: String? = null,
    val isDraggingOverTrash: Boolean = false,
    val keyboardRequestToken: Int = 0,
    val strokes: List<SketchStroke> = emptyList(),
    val undoStack: List<EditorHistorySnapshot> = emptyList(),
    val redoStack: List<EditorHistorySnapshot> = emptyList(),
    val currentTextColorArgb: Int = 0xFFFFFFFF.toInt(),
    val currentTextBgStyle: TextBgStyle = TextBgStyle.TRANSLUCENT_PILL,
    val currentTextFont: TextFontOption = TextFontOption.DISPLAY_GROTESK,
    val currentTextSizeSp: Float = 24f,
    val currentBrushType: BrushType = BrushType.INK_PEN,
    val currentBrushColorArgb: Int = 0xFFFF8A2B.toInt(),
    val currentBrushWidthDp: Float = 6f,
    val isSaving: Boolean = false,
    val lastSavedMessage: String? = null,
    val lastSavedSnap: SavedSnapItem? = null,
    // Hoisted viewfinder session state so navigating to Recent Captures preserves controls
    val lensFacing: Int = CameraSelector.LENS_FACING_BACK,
    val flashMode: Int = ImageCapture.FLASH_MODE_OFF,
    val zoomRatio: Float = 1f,
    val hasRequestedCameraPermission: Boolean = false,
    // Safe deletion, scroll-reset & async open guards for Recent Captures
    val pendingDeleteSnap: SavedSnapItem? = null,
    val openingSnapId: String? = null,
    val galleryErrorMessage: String? = null,
    val pendingGalleryScrollToTop: Boolean = false
)

@HiltViewModel
class SnapNoteViewModel @Inject constructor(
    application: Application,
    private val repository: SnapNoteRepository,
) : AndroidViewModel(application) {

    private var openSnapJob: Job? = null

    val settingsState: StateFlow<SnapNoteSettings> = repository.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SnapNoteSettings()
    )

    val savedSnaps: StateFlow<List<SavedSnapItem>> = repository.savedSnaps
    val isSnapsLoaded: StateFlow<Boolean> = repository.isSnapsLoaded

    private val _uiState = MutableStateFlow(EditorUiState())
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    val studioSampleBitmap: Bitmap by lazy {
        repository.loadStudioSampleBitmap()
    }

    fun getCachedThumbnail(filePath: String): Bitmap? {
        return repository.getCachedThumbnail(filePath)
    }

    suspend fun loadThumbnail(filePath: String): Bitmap? {
        return repository.getThumbnailBitmap(filePath)
    }

    fun onFrameCaptured(bitmap: Bitmap) {
        val currentSettings = settingsState.value
        val behavior = currentSettings.postCaptureBehavior

        val initialTextList: List<TextOverlayItem>
        val initialEditingId: String?
        val initialTool: ActiveAnnotationTool
        val nextKeyboardToken = _uiState.value.keyboardRequestToken + 1

        when (behavior) {
            PostCaptureBehavior.INSTANT_TEXT -> {
                val firstText = TextOverlayItem(
                    id = UUID.randomUUID().toString(),
                    text = "",
                    normalizedX = 0.5f,
                    normalizedY = 0.40f,
                    colorArgb = currentSettings.defaultTextColorArgb,
                    fontSizeSp = currentSettings.defaultTextSizeSp,
                    bgStyle = currentSettings.defaultTextBgStyle,
                    fontOption = currentSettings.defaultTextFont
                )
                initialTextList = listOf(firstText)
                initialEditingId = firstText.id
                initialTool = ActiveAnnotationTool.TEXT
            }
            PostCaptureBehavior.FREEHAND_SKETCH -> {
                initialTextList = emptyList()
                initialEditingId = null
                initialTool = ActiveAnnotationTool.SKETCH
            }
            PostCaptureBehavior.ASK_EVERY_TIME -> {
                initialTextList = emptyList()
                initialEditingId = null
                initialTool = ActiveAnnotationTool.NONE
            }
        }

        _uiState.update { state ->
            state.copy(
                stage = WorkspaceStage.ANNOTATION_STUDIO,
                annotationOriginStage = WorkspaceStage.CAMERA_VIEWFINDER,
                capturedBitmap = bitmap,
                editingSavedSnapId = null,
                activeTool = initialTool,
                textOverlays = initialTextList,
                activeEditingTextId = initialEditingId,
                draggingTextId = null,
                isDraggingOverTrash = false,
                keyboardRequestToken = if (behavior == PostCaptureBehavior.INSTANT_TEXT) nextKeyboardToken else state.keyboardRequestToken,
                strokes = emptyList(),
                undoStack = emptyList(),
                redoStack = emptyList(),
                currentTextColorArgb = currentSettings.defaultTextColorArgb,
                currentTextBgStyle = currentSettings.defaultTextBgStyle,
                currentTextFont = currentSettings.defaultTextFont,
                currentTextSizeSp = currentSettings.defaultTextSizeSp,
                currentBrushType = currentSettings.defaultBrushType,
                currentBrushColorArgb = currentSettings.defaultBrushColorArgb,
                currentBrushWidthDp = currentSettings.defaultBrushWidthDp,
                lastSavedMessage = null
            )
        }
    }

    fun captureStudioSampleFrame() {
        onFrameCaptured(studioSampleBitmap.copy(Bitmap.Config.ARGB_8888, false))
    }

    fun importPhotoFromUri(uri: Uri) {
        viewModelScope.launch {
            val decoded = repository.decodeUriWithExifAndSampling(uri)
            if (decoded != null) {
                onFrameCaptured(decoded)
            } else {
                captureStudioSampleFrame()
            }
        }
    }

    fun openRecentCaptures() {
        _uiState.update { state ->
            state.copy(
                stage = WorkspaceStage.RECENT_CAPTURES,
                activeEditingTextId = null,
                galleryErrorMessage = null
            )
        }
    }

    fun closeRecentCaptures() {
        openSnapJob?.cancel()
        openSnapJob = null
        commitPendingDelete()
        _uiState.update { state ->
            state.copy(
                stage = WorkspaceStage.CAMERA_VIEWFINDER,
                openingSnapId = null,
                galleryErrorMessage = null
            )
        }
    }

    fun loadSavedSnapIntoEditor(item: SavedSnapItem) {
        val currentState = _uiState.value
        if (currentState.openingSnapId == item.id) return
        if (currentState.pendingDeleteSnap?.id == item.id) return

        // Commit any pending deletion of a different snap before leaving the gallery
        commitPendingDelete()

        openSnapJob?.cancel()
        _uiState.update { it.copy(openingSnapId = item.id, galleryErrorMessage = null) }

        openSnapJob = viewModelScope.launch {
            val baseBitmap = repository.loadBaseBitmapForSnap(item)
            if (_uiState.value.pendingDeleteSnap?.id == item.id) {
                _uiState.update { it.copy(openingSnapId = null) }
                return@launch
            }
            if (baseBitmap != null) {
                val currentSettings = settingsState.value
                val restoredTexts = item.textOverlays
                val restoredStrokes = item.strokes
                val initialTool = when {
                    restoredTexts.isNotEmpty() -> ActiveAnnotationTool.TEXT
                    restoredStrokes.isNotEmpty() -> ActiveAnnotationTool.SKETCH
                    else -> ActiveAnnotationTool.TEXT
                }
                val lastText = restoredTexts.lastOrNull()
                _uiState.update { state ->
                    state.copy(
                        stage = WorkspaceStage.ANNOTATION_STUDIO,
                        annotationOriginStage = WorkspaceStage.RECENT_CAPTURES,
                        capturedBitmap = baseBitmap,
                        editingSavedSnapId = item.id,
                        openingSnapId = null,
                        activeTool = initialTool,
                        textOverlays = restoredTexts,
                        activeEditingTextId = null,
                        draggingTextId = null,
                        isDraggingOverTrash = false,
                        strokes = restoredStrokes,
                        undoStack = emptyList(),
                        redoStack = emptyList(),
                        currentTextColorArgb = lastText?.colorArgb ?: currentSettings.defaultTextColorArgb,
                        currentTextBgStyle = lastText?.bgStyle ?: currentSettings.defaultTextBgStyle,
                        currentTextFont = lastText?.fontOption ?: currentSettings.defaultTextFont,
                        currentTextSizeSp = lastText?.fontSizeSp ?: currentSettings.defaultTextSizeSp,
                        currentBrushType = currentSettings.defaultBrushType,
                        currentBrushColorArgb = currentSettings.defaultBrushColorArgb,
                        currentBrushWidthDp = currentSettings.defaultBrushWidthDp,
                        lastSavedMessage = null
                    )
                }
            } else {
                val errMsg = getApplication<Application>().getString(R.string.error_open_snap_failed)
                _uiState.update { state ->
                    state.copy(
                        openingSnapId = null,
                        galleryErrorMessage = errMsg
                    )
                }
            }
        }
    }

    /**
     * System Back from Annotation Studio returns to the origin stage (Recent Captures if opened
     * from gallery, or Camera Viewfinder if freshly captured).
     */
    fun returnFromAnnotationStudio() {
        _uiState.update { state ->
            val targetStage = state.annotationOriginStage
            state.copy(
                stage = targetStage,
                activeEditingTextId = null,
                draggingTextId = null,
                isDraggingOverTrash = false,
                lastSavedMessage = null
            )
        }
    }

    /**
     * Camera action button in Annotation Studio always jumps straight back to the Camera Viewfinder.
     */
    fun returnToCamera() {
        _uiState.update { state ->
            state.copy(
                stage = WorkspaceStage.CAMERA_VIEWFINDER,
                annotationOriginStage = WorkspaceStage.CAMERA_VIEWFINDER,
                activeEditingTextId = null,
                draggingTextId = null,
                isDraggingOverTrash = false,
                lastSavedMessage = null
            )
        }
    }

    fun requestDeleteSnap(item: SavedSnapItem) {
        if (_uiState.value.openingSnapId == item.id) {
            openSnapJob?.cancel()
            openSnapJob = null
        }
        val previousPending = _uiState.value.pendingDeleteSnap
        if (previousPending != null && previousPending.id != item.id) {
            repository.deleteSavedSnap(previousPending.id)
        }
        _uiState.update { state ->
            state.copy(
                pendingDeleteSnap = item,
                openingSnapId = if (state.openingSnapId == item.id) null else state.openingSnapId
            )
        }
    }

    fun undoPendingDelete() {
        _uiState.update { it.copy(pendingDeleteSnap = null) }
    }

    fun commitPendingDelete() {
        val target = _uiState.value.pendingDeleteSnap ?: return
        _uiState.update { it.copy(pendingDeleteSnap = null) }
        repository.deleteSavedSnap(target.id)
    }

    fun dismissGalleryError() {
        _uiState.update { it.copy(galleryErrorMessage = null) }
    }

    fun consumeGalleryScrollToTop() {
        _uiState.update { it.copy(pendingGalleryScrollToTop = false) }
    }

    fun toggleCameraLens() {
        _uiState.update { state ->
            val nextLens = if (state.lensFacing == CameraSelector.LENS_FACING_BACK) {
                CameraSelector.LENS_FACING_FRONT
            } else {
                CameraSelector.LENS_FACING_BACK
            }
            state.copy(lensFacing = nextLens)
        }
    }

    fun cycleFlashMode() {
        _uiState.update { state ->
            val nextFlash = when (state.flashMode) {
                ImageCapture.FLASH_MODE_OFF -> ImageCapture.FLASH_MODE_ON
                ImageCapture.FLASH_MODE_ON -> ImageCapture.FLASH_MODE_AUTO
                else -> ImageCapture.FLASH_MODE_OFF
            }
            state.copy(flashMode = nextFlash)
        }
    }

    fun setZoomRatio(zoom: Float) {
        _uiState.update { it.copy(zoomRatio = zoom.coerceIn(1f, 4f)) }
    }

    fun markCameraPermissionRequested() {
        _uiState.update { it.copy(hasRequestedCameraPermission = true) }
    }

    fun selectTool(tool: ActiveAnnotationTool) {
        _uiState.update { state ->
            if (tool == ActiveAnnotationTool.TEXT) {
                val existing = state.textOverlays
                if (existing.isEmpty()) {
                    val newItem = TextOverlayItem(
                        id = UUID.randomUUID().toString(),
                        text = "",
                        normalizedX = 0.5f,
                        normalizedY = 0.42f,
                        colorArgb = state.currentTextColorArgb,
                        fontSizeSp = state.currentTextSizeSp,
                        bgStyle = state.currentTextBgStyle,
                        fontOption = state.currentTextFont
                    )
                    state.copy(
                        activeTool = ActiveAnnotationTool.TEXT,
                        textOverlays = listOf(newItem),
                        activeEditingTextId = newItem.id,
                        keyboardRequestToken = state.keyboardRequestToken + 1
                    )
                } else {
                    val targetId = state.activeEditingTextId ?: existing.last().id
                    val targetItem = existing.find { it.id == targetId } ?: existing.last()
                    state.copy(
                        activeTool = ActiveAnnotationTool.TEXT,
                        activeEditingTextId = targetItem.id,
                        currentTextColorArgb = targetItem.colorArgb,
                        currentTextBgStyle = targetItem.bgStyle,
                        currentTextFont = targetItem.fontOption,
                        currentTextSizeSp = targetItem.fontSizeSp,
                        keyboardRequestToken = state.keyboardRequestToken + 1
                    )
                }
            } else {
                val cleanedTexts = state.textOverlays.filter { it.text.isNotBlank() }
                state.copy(
                    activeTool = tool,
                    textOverlays = cleanedTexts,
                    activeEditingTextId = null
                )
            }
        }
    }

    fun addNewTextOverlayAt(normalizedX: Float = 0.5f, normalizedY: Float = 0.42f) {
        _uiState.update { state ->
            val snapshot = EditorHistorySnapshot(
                strokes = state.strokes,
                textOverlays = state.textOverlays.filter { it.text.isNotBlank() }
            )
            val cleaned = state.textOverlays.filter { it.text.isNotBlank() }
            val newItem = TextOverlayItem(
                id = UUID.randomUUID().toString(),
                text = "",
                normalizedX = normalizedX.coerceIn(0.02f, 0.98f),
                normalizedY = normalizedY.coerceIn(0.02f, 0.98f),
                colorArgb = state.currentTextColorArgb,
                fontSizeSp = state.currentTextSizeSp,
                bgStyle = state.currentTextBgStyle,
                fontOption = state.currentTextFont
            )
            state.copy(
                activeTool = ActiveAnnotationTool.TEXT,
                textOverlays = cleaned + newItem,
                activeEditingTextId = newItem.id,
                undoStack = state.undoStack + snapshot,
                redoStack = emptyList(),
                keyboardRequestToken = state.keyboardRequestToken + 1
            )
        }
    }

    fun focusExistingTextOverlay(id: String) {
        _uiState.update { state ->
            val target = state.textOverlays.find { it.id == id } ?: return@update state
            state.copy(
                activeTool = ActiveAnnotationTool.TEXT,
                activeEditingTextId = id,
                currentTextColorArgb = target.colorArgb,
                currentTextBgStyle = target.bgStyle,
                currentTextFont = target.fontOption,
                currentTextSizeSp = target.fontSizeSp,
                keyboardRequestToken = state.keyboardRequestToken + 1
            )
        }
    }

    fun updateActiveTextContent(newText: String) {
        _uiState.update { state ->
            val targetId = state.activeEditingTextId
            if (targetId == null) {
                val created = TextOverlayItem(
                    id = UUID.randomUUID().toString(),
                    text = newText,
                    normalizedX = 0.5f,
                    normalizedY = 0.42f,
                    colorArgb = state.currentTextColorArgb,
                    fontSizeSp = state.currentTextSizeSp,
                    bgStyle = state.currentTextBgStyle,
                    fontOption = state.currentTextFont
                )
                state.copy(
                    textOverlays = state.textOverlays + created,
                    activeEditingTextId = created.id
                )
            } else {
                state.copy(
                    textOverlays = state.textOverlays.map { item ->
                        if (item.id == targetId) item.copy(text = newText) else item
                    }
                )
            }
        }
    }

    fun finishActiveTextEditing() {
        _uiState.update { state ->
            val cleaned = state.textOverlays.filter { it.text.isNotBlank() }
            state.copy(
                textOverlays = cleaned,
                activeEditingTextId = null
            )
        }
    }

    fun deleteTextOverlay(id: String) {
        _uiState.update { state ->
            val snapshot = EditorHistorySnapshot(state.strokes, state.textOverlays)
            val remaining = state.textOverlays.filterNot { it.id == id }
            state.copy(
                textOverlays = remaining,
                activeEditingTextId = if (state.activeEditingTextId == id) null else state.activeEditingTextId,
                draggingTextId = if (state.draggingTextId == id) null else state.draggingTextId,
                isDraggingOverTrash = false,
                undoStack = state.undoStack + snapshot,
                redoStack = emptyList()
            )
        }
    }

    fun moveTextOverlay(id: String, deltaNormalizedX: Float, deltaNormalizedY: Float) {
        _uiState.update { state ->
            state.copy(
                textOverlays = state.textOverlays.map { item ->
                    if (item.id == id) {
                        item.copy(
                            normalizedX = (item.normalizedX + deltaNormalizedX).coerceIn(0.02f, 0.98f),
                            normalizedY = (item.normalizedY + deltaNormalizedY).coerceIn(0.02f, 0.98f)
                        )
                    } else {
                        item
                    }
                }
            )
        }
    }

    fun scaleTextOverlay(id: String, zoomFactor: Float) {
        if (zoomFactor == 1f) return
        _uiState.update { state ->
            var updatedSizeSp = state.currentTextSizeSp
            val updatedList = state.textOverlays.map { item ->
                if (item.id == id) {
                    val newSize = (item.fontSizeSp * zoomFactor).coerceIn(14f, 48f)
                    updatedSizeSp = newSize
                    item.copy(fontSizeSp = newSize)
                } else {
                    item
                }
            }
            state.copy(
                textOverlays = updatedList,
                currentTextSizeSp = updatedSizeSp
            )
        }
    }

    fun updateTextDragState(id: String?, isOverTrash: Boolean) {
        _uiState.update { state ->
            state.copy(
                draggingTextId = id,
                isDraggingOverTrash = isOverTrash
            )
        }
    }

    fun completeTextDrag(id: String) {
        _uiState.update { state ->
            if (state.draggingTextId == id && state.isDraggingOverTrash) {
                val snapshot = EditorHistorySnapshot(state.strokes, state.textOverlays)
                val remaining = state.textOverlays.filterNot { it.id == id }
                state.copy(
                    textOverlays = remaining,
                    activeEditingTextId = if (state.activeEditingTextId == id) null else state.activeEditingTextId,
                    draggingTextId = null,
                    isDraggingOverTrash = false,
                    undoStack = state.undoStack + snapshot,
                    redoStack = emptyList()
                )
            } else {
                state.copy(
                    draggingTextId = null,
                    isDraggingOverTrash = false
                )
            }
        }
    }

    fun setTextColor(colorArgb: Int) {
        _uiState.update { state ->
            val targetId = state.activeEditingTextId ?: state.textOverlays.lastOrNull()?.id
            state.copy(
                currentTextColorArgb = colorArgb,
                textOverlays = state.textOverlays.map {
                    if (it.id == targetId) it.copy(colorArgb = colorArgb) else it
                }
            )
        }
    }

    fun setTextBgStyle(style: TextBgStyle) {
        _uiState.update { state ->
            val targetId = state.activeEditingTextId ?: state.textOverlays.lastOrNull()?.id
            state.copy(
                currentTextBgStyle = style,
                textOverlays = state.textOverlays.map {
                    if (it.id == targetId) it.copy(bgStyle = style) else it
                }
            )
        }
    }

    fun setTextFontOption(font: TextFontOption) {
        _uiState.update { state ->
            val targetId = state.activeEditingTextId ?: state.textOverlays.lastOrNull()?.id
            state.copy(
                currentTextFont = font,
                textOverlays = state.textOverlays.map {
                    if (it.id == targetId) it.copy(fontOption = font) else it
                }
            )
        }
    }

    fun setTextSizeSp(sizeSp: Float) {
        val clamped = sizeSp.coerceIn(14f, 48f)
        _uiState.update { state ->
            val targetId = state.activeEditingTextId ?: state.textOverlays.lastOrNull()?.id
            state.copy(
                currentTextSizeSp = clamped,
                textOverlays = state.textOverlays.map {
                    if (it.id == targetId) it.copy(fontSizeSp = clamped) else it
                }
            )
        }
    }

    fun setBrushType(brushType: BrushType) {
        _uiState.update { it.copy(currentBrushType = brushType, activeTool = ActiveAnnotationTool.SKETCH) }
    }

    fun setBrushColor(colorArgb: Int) {
        _uiState.update { it.copy(currentBrushColorArgb = colorArgb) }
    }

    fun setBrushWidthDp(widthDp: Float) {
        _uiState.update { it.copy(currentBrushWidthDp = widthDp.coerceIn(2f, 24f)) }
    }

    fun addSketchStroke(points: List<NormalizedPoint>) {
        if (points.isEmpty()) return
        _uiState.update { state ->
            val snapshot = EditorHistorySnapshot(
                strokes = state.strokes,
                textOverlays = state.textOverlays
            )
            val newStroke = SketchStroke(
                id = UUID.randomUUID().toString(),
                points = points,
                colorArgb = state.currentBrushColorArgb,
                strokeWidthDp = state.currentBrushWidthDp,
                brushType = state.currentBrushType
            )
            state.copy(
                strokes = state.strokes + newStroke,
                undoStack = state.undoStack + snapshot,
                redoStack = emptyList()
            )
        }
    }

    fun undo() {
        _uiState.update { state ->
            val previous = state.undoStack.lastOrNull() ?: return@update state
            val currentSnapshot = EditorHistorySnapshot(state.strokes, state.textOverlays)
            state.copy(
                strokes = previous.strokes,
                textOverlays = previous.textOverlays,
                activeEditingTextId = null,
                undoStack = state.undoStack.dropLast(1),
                redoStack = state.redoStack + currentSnapshot
            )
        }
    }

    fun redo() {
        _uiState.update { state ->
            val next = state.redoStack.lastOrNull() ?: return@update state
            val currentSnapshot = EditorHistorySnapshot(state.strokes, state.textOverlays)
            state.copy(
                strokes = next.strokes,
                textOverlays = next.textOverlays,
                activeEditingTextId = null,
                undoStack = state.undoStack + currentSnapshot,
                redoStack = state.redoStack.dropLast(1)
            )
        }
    }

    fun clearAllAnnotations() {
        _uiState.update { state ->
            if (state.strokes.isEmpty() && state.textOverlays.isEmpty()) return@update state
            val snapshot = EditorHistorySnapshot(state.strokes, state.textOverlays)
            state.copy(
                strokes = emptyList(),
                textOverlays = emptyList(),
                activeEditingTextId = null,
                undoStack = state.undoStack + snapshot,
                redoStack = emptyList()
            )
        }
    }

    fun saveAnnotatedSnap(onSaved: (SavedSnapItem) -> Unit = {}) {
        val state = _uiState.value
        val baseBitmap = state.capturedBitmap ?: return
        if (state.isSaving) return
        val isNewSnap = state.editingSavedSnapId == null

        _uiState.update { it.copy(isSaving = true, activeEditingTextId = null) }
        viewModelScope.launch {
            val validTexts = state.textOverlays.filter { it.text.isNotBlank() }
            val savedItem = repository.renderAndSaveSnap(
                baseBitmap = baseBitmap,
                strokes = state.strokes,
                textOverlays = validTexts,
                stampTimestamp = settingsState.value.autoStampTimestamp,
                existingSnapId = state.editingSavedSnapId
            )
            _uiState.update {
                it.copy(
                    isSaving = false,
                    editingSavedSnapId = savedItem.id,
                    pendingGalleryScrollToTop = it.pendingGalleryScrollToTop || isNewSnap,
                    lastSavedMessage = "Saved to Gallery & SnapNote Studio",
                    lastSavedSnap = savedItem
                )
            }
            onSaved(savedItem)
        }
    }

    fun saveAndShareAnnotatedSnap(onShareIntentReady: (android.content.Intent) -> Unit) {
        saveAnnotatedSnap { savedItem ->
            repository.createShareIntent(savedItem)?.let(onShareIntentReady)
        }
    }

    fun shareExistingSnap(item: SavedSnapItem, onShareIntentReady: (android.content.Intent) -> Unit) {
        repository.createShareIntent(item)?.let(onShareIntentReady)
    }

    fun dismissSavedMessage() {
        _uiState.update { it.copy(lastSavedMessage = null) }
    }

    fun cyclePostCaptureBehaviorQuickly() {
        val current = settingsState.value.postCaptureBehavior
        val next = when (current) {
            PostCaptureBehavior.INSTANT_TEXT -> PostCaptureBehavior.FREEHAND_SKETCH
            PostCaptureBehavior.FREEHAND_SKETCH -> PostCaptureBehavior.ASK_EVERY_TIME
            PostCaptureBehavior.ASK_EVERY_TIME -> PostCaptureBehavior.INSTANT_TEXT
        }
        viewModelScope.launch {
            repository.updatePostCaptureBehavior(next)
        }
    }

    fun cycleCameraAspectRatio() {
        val next = settingsState.value.cameraAspectRatio.next()
        viewModelScope.launch {
            repository.updateCameraAspectRatio(next)
        }
    }

    override fun onCleared() {
        super.onCleared()
        commitPendingDelete()
    }
}
