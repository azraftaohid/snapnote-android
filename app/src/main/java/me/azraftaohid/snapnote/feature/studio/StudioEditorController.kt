package me.azraftaohid.snapnote.feature.studio

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import me.azraftaohid.snapnote.core.model.ActiveAnnotationTool
import me.azraftaohid.snapnote.core.model.AnnotationDoc
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.NormalizedPoint
import me.azraftaohid.snapnote.core.model.TextBgStyle
import me.azraftaohid.snapnote.core.model.TextFontOption
import me.azraftaohid.snapnote.core.rendering.AnnotationRenderSpec
import me.azraftaohid.snapnote.core.rendering.AnnotationRenderer

/**
 * Main-thread coordinator for Studio annotation state transitions, undo/redo history,
 * and text/sketch editing interactions.
 */
internal class StudioEditorController(
    private val savedStateHandle: SavedStateHandle,
    private val uiState: MutableStateFlow<StudioUiState>,
    private val persistenceController: StudioPersistenceController,
    private val annotationRenderer: AnnotationRenderer,
) {
    // All mutable history/transform fields below are strictly read and written on the Main thread.
    private var preEditTextDocSnapshot: AnnotationDoc? = null
    private var transformStartDoc: AnnotationDoc? = null
    private var hasPushedTransformSnapshot: Boolean = false
    private var hasPushedTextSizeSliderSnapshot: Boolean = false

    fun applyInitializedSession(initialized: InitializedSessionState) {
        preEditTextDocSnapshot = initialized.preEditTextDocSnapshot
        savedStateHandle[StudioViewModel.KEY_INITIALIZED] = true
        savedStateHandle[StudioViewModel.KEY_ACTIVE_TOOL] = initialized.resolvedTool.name
        savedStateHandle[StudioViewModel.KEY_ACTIVE_EDITING_TEXT_ID] = initialized.resolvedEditingId
        savedStateHandle[StudioViewModel.KEY_SAVED_SNAP_ID] = initialized.resolvedSavedSnapId
        uiState.update { initialized.uiState }
    }

    fun selectTool(tool: ActiveAnnotationTool) {
        if (uiState.value.isSaving) return
        if (tool == ActiveAnnotationTool.TEXT) {
            var didCreateNew = false
            uiState.update { state ->
                val (nextState, createdItem, created) = reduceSelectTextTool(state)
                if (created && createdItem != null) {
                    didCreateNew = true
                    preEditTextDocSnapshot = state.doc
                    savedStateHandle[StudioViewModel.KEY_ACTIVE_EDITING_TEXT_ID] = createdItem.id
                }
                savedStateHandle[StudioViewModel.KEY_ACTIVE_TOOL] = ActiveAnnotationTool.TEXT.name
                nextState
            }
            if (didCreateNew) {
                hasPushedTextSizeSliderSnapshot = false
            }
        } else {
            commitActiveTextIfNeeded(nextTool = tool)
        }
    }

    fun addNewTextAt(
        normalizedX: Float,
        normalizedY: Float,
    ) {
        if (uiState.value.isSaving) return
        commitActiveTextIfNeeded(nextTool = ActiveAnnotationTool.TEXT)
        uiState.update { state ->
            val (nextState, cleanedDoc, newItem) = reduceAddNewTextAt(state, normalizedX, normalizedY)
            preEditTextDocSnapshot = cleanedDoc
            hasPushedTextSizeSliderSnapshot = false
            savedStateHandle[StudioViewModel.KEY_ACTIVE_TOOL] = ActiveAnnotationTool.TEXT.name
            savedStateHandle[StudioViewModel.KEY_ACTIVE_EDITING_TEXT_ID] = newItem.id
            nextState
        }
    }

    fun focusTextOverlay(id: String) {
        if (uiState.value.isSaving) return
        if (uiState.value.activeTool == ActiveAnnotationTool.SKETCH) return
        if (uiState.value.activeEditingTextId == id) return
        commitActiveTextIfNeeded(nextTool = ActiveAnnotationTool.TEXT)
        uiState.update { state ->
            val (nextState, focused) = reduceFocusTextOverlay(state, id)
            if (!focused) return@update state
            preEditTextDocSnapshot = state.doc
            hasPushedTextSizeSliderSnapshot = false
            savedStateHandle[StudioViewModel.KEY_ACTIVE_TOOL] = ActiveAnnotationTool.TEXT.name
            savedStateHandle[StudioViewModel.KEY_ACTIVE_EDITING_TEXT_ID] = id
            nextState
        }
    }

    fun updateActiveText(newText: String) {
        if (uiState.value.isSaving) return
        var docChanged = false
        uiState.update { state ->
            if (state.activeEditingTextId == null) {
                preEditTextDocSnapshot = state.doc
            }
            val (nextState, createdId, changed) = reduceUpdateActiveText(state, newText)
            if (createdId != null) {
                savedStateHandle[StudioViewModel.KEY_ACTIVE_EDITING_TEXT_ID] = createdId
            }
            docChanged = changed
            nextState
        }
        if (docChanged) {
            persistenceController.scheduleAutosave()
        }
    }

    fun commitActiveTextIfNeeded(nextTool: ActiveAnnotationTool?) {
        var docChanged = false
        uiState.update { state ->
            val snapshotBeforeEdit = preEditTextDocSnapshot
            preEditTextDocSnapshot = null
            hasPushedTextSizeSliderSnapshot = false
            val reduction =
                reduceCommitActiveText(
                    state = state,
                    nextTool = nextTool,
                    snapshotBeforeEdit = snapshotBeforeEdit,
                    maxHistory = StudioViewModel.MAX_UNDO_HISTORY,
                )
            savedStateHandle[StudioViewModel.KEY_ACTIVE_TOOL] = reduction.resolvedTool.name
            savedStateHandle[StudioViewModel.KEY_ACTIVE_EDITING_TEXT_ID] = null
            docChanged = reduction.docChanged
            reduction.nextState
        }
        if (docChanged) {
            persistenceController.scheduleAutosave()
        }
    }

    fun deleteTextOverlay(id: String) {
        if (uiState.value.isSaving) return
        val changed =
            applyEdit(pushHistory = true) { doc ->
                doc.copy(textOverlays = doc.textOverlays.filterNot { it.id == id })
            }
        uiState.update { state ->
            val nextEditing = if (state.activeEditingTextId == id) null else state.activeEditingTextId
            if (nextEditing == null) {
                preEditTextDocSnapshot = null
                savedStateHandle[StudioViewModel.KEY_ACTIVE_EDITING_TEXT_ID] = null
            }
            state.copy(
                activeEditingTextId = nextEditing,
                draggingTextId = if (state.draggingTextId == id) null else state.draggingTextId,
                isDraggingOverTrash = false,
            )
        }
        if (changed) {
            persistenceController.scheduleAutosave()
        }
    }

    fun beginTextTransform(id: String) {
        val state = uiState.value
        if (state.isSaving) return
        if (state.activeTool == ActiveAnnotationTool.SKETCH) return
        if (state.doc.textOverlays.none { it.id == id }) return
        transformStartDoc = state.doc
        hasPushedTransformSnapshot = false
    }

    fun moveTextOverlay(
        id: String,
        deltaNormalizedX: Float,
        deltaNormalizedY: Float,
    ) {
        if (uiState.value.isSaving) return
        if (uiState.value.activeTool == ActiveAnnotationTool.SKETCH) return
        ensureTransformHistoryPushed()
        val changed =
            applyEdit(pushHistory = false) { doc ->
                reduceMoveTextOverlay(doc, id, deltaNormalizedX, deltaNormalizedY)
            }
        if (changed) {
            syncPreEditSnapshotIfEditing(id)
            persistenceController.scheduleAutosave()
        }
    }

    fun scaleTextOverlay(
        id: String,
        zoomFactor: Float,
    ) {
        if (uiState.value.isSaving) return
        if (uiState.value.activeTool == ActiveAnnotationTool.SKETCH) return
        if (zoomFactor == 1f) return
        ensureTransformHistoryPushed()
        var updatedSizeSp: Float? = null
        val changed =
            applyEdit(pushHistory = false) { doc ->
                val (nextDoc, newSize) = reduceScaleTextOverlay(doc, id, zoomFactor)
                updatedSizeSp = newSize
                nextDoc
            }
        val newSize = updatedSizeSp
        if (newSize != null && uiState.value.activeEditingTextId == id) {
            uiState.update { it.copy(pendingTextSizeSp = newSize) }
        }
        if (changed) {
            syncPreEditSnapshotIfEditing(id)
            persistenceController.scheduleAutosave()
        }
    }

    fun updateTextDragState(
        id: String?,
        isOverTrash: Boolean,
    ) {
        uiState.update { state ->
            state.copy(
                draggingTextId = id,
                isDraggingOverTrash = id != null && isOverTrash,
            )
        }
    }

    fun completeTextDrag(id: String) {
        var deleted = false
        uiState.update { state ->
            val reduction =
                reduceCompleteTextDrag(
                    state = state,
                    id = id,
                    hasPushedTransformSnapshot = hasPushedTransformSnapshot,
                    maxHistory = StudioViewModel.MAX_UNDO_HISTORY,
                )
            if (reduction.deleted && reduction.clearedActiveEditing) {
                preEditTextDocSnapshot = null
                savedStateHandle[StudioViewModel.KEY_ACTIVE_EDITING_TEXT_ID] = null
            }
            deleted = reduction.deleted
            reduction.nextState
        }
        transformStartDoc = null
        hasPushedTransformSnapshot = false
        if (deleted) {
            persistenceController.scheduleAutosave()
        }
    }

    fun cancelTextDrag(id: String) {
        uiState.update { state ->
            if (state.draggingTextId == id || state.isDraggingOverTrash) {
                state.copy(draggingTextId = null, isDraggingOverTrash = false)
            } else {
                state
            }
        }
        transformStartDoc = null
        hasPushedTransformSnapshot = false
    }

    fun selectTextColor(colorArgb: Int) {
        if (uiState.value.isSaving) return
        val editingId = uiState.value.activeEditingTextId
        if (editingId == null) {
            uiState.update { it.copy(pendingTextColorArgb = colorArgb) }
            return
        }
        val changed = applyEdit(pushHistory = true) { reduceTextColorDoc(it, editingId, colorArgb) }
        uiState.update { it.copy(pendingTextColorArgb = colorArgb) }
        if (changed) {
            syncPreEditSnapshotIfEditing(editingId)
            persistenceController.scheduleAutosave()
        }
    }

    fun selectTextBgStyle(style: TextBgStyle) {
        if (uiState.value.isSaving) return
        val editingId = uiState.value.activeEditingTextId
        if (editingId == null) {
            uiState.update { it.copy(pendingTextBgStyle = style) }
            return
        }
        val changed = applyEdit(pushHistory = true) { reduceTextBgStyleDoc(it, editingId, style) }
        uiState.update { it.copy(pendingTextBgStyle = style) }
        if (changed) {
            syncPreEditSnapshotIfEditing(editingId)
            persistenceController.scheduleAutosave()
        }
    }

    fun selectTextFont(font: TextFontOption) {
        if (uiState.value.isSaving) return
        val editingId = uiState.value.activeEditingTextId
        if (editingId == null) {
            uiState.update { it.copy(pendingTextFont = font) }
            return
        }
        val changed = applyEdit(pushHistory = true) { reduceTextFontDoc(it, editingId, font) }
        uiState.update { it.copy(pendingTextFont = font) }
        if (changed) {
            syncPreEditSnapshotIfEditing(editingId)
            persistenceController.scheduleAutosave()
        }
    }

    fun changeTextSize(sizeSp: Float) {
        if (uiState.value.isSaving) return
        val clamped =
            sizeSp.coerceIn(
                AnnotationRenderSpec.TEXT_MIN_FONT_SIZE_SP,
                AnnotationRenderSpec.TEXT_MAX_FONT_SIZE_SP,
            )
        val editingId = uiState.value.activeEditingTextId
        if (editingId == null) {
            uiState.update { it.copy(pendingTextSizeSp = clamped) }
            return
        }
        val pushHistory = !hasPushedTextSizeSliderSnapshot
        val changed = applyEdit(pushHistory = pushHistory) { reduceTextSizeDoc(it, editingId, clamped) }
        if (changed) {
            hasPushedTextSizeSliderSnapshot = true
            syncPreEditSnapshotIfEditing(editingId)
            persistenceController.scheduleAutosave()
        }
        uiState.update { it.copy(pendingTextSizeSp = clamped) }
    }

    fun onTextSizeChangeFinished() {
        hasPushedTextSizeSliderSnapshot = false
    }

    fun selectBrushType(brushType: BrushType) {
        if (uiState.value.isSaving) return
        if (uiState.value.activeEditingTextId != null) {
            commitActiveTextIfNeeded(nextTool = ActiveAnnotationTool.SKETCH)
        }
        savedStateHandle[StudioViewModel.KEY_ACTIVE_TOOL] = ActiveAnnotationTool.SKETCH.name
        uiState.update { it.copy(brushType = brushType, activeTool = ActiveAnnotationTool.SKETCH) }
    }

    fun selectBrushColor(colorArgb: Int) {
        if (uiState.value.isSaving) return
        uiState.update { it.copy(brushColorArgb = colorArgb) }
    }

    fun changeBrushWidth(widthDp: Float) {
        if (uiState.value.isSaving) return
        uiState.update {
            it.copy(
                brushWidthDp =
                    widthDp.coerceIn(
                        AnnotationRenderSpec.BRUSH_MIN_WIDTH_DP,
                        AnnotationRenderSpec.BRUSH_MAX_WIDTH_DP,
                    ),
            )
        }
    }

    fun addSketchStroke(
        points: List<NormalizedPoint>,
        canvasWidthPx: Float,
        canvasHeightPx: Float,
    ) {
        if (uiState.value.isSaving || points.isEmpty()) return
        val state = uiState.value
        if (state.brushType == BrushType.ARROW_CALLOUT &&
            !annotationRenderer.isArrowLongEnough(points, canvasWidthPx, canvasHeightPx)
        ) {
            return
        }
        val newStroke = buildNewSketchStroke(state, points)
        val changed = applyEdit(pushHistory = true) { doc -> doc.copy(strokes = doc.strokes + newStroke) }
        if (changed) {
            persistenceController.scheduleAutosave()
        }
    }

    fun undo() {
        if (uiState.value.isSaving) return
        var changed = false
        uiState.update { state ->
            val reduction = reduceUndo(state, preEditTextDocSnapshot, StudioViewModel.MAX_UNDO_HISTORY)
            if (reduction.changed) {
                preEditTextDocSnapshot = null
                savedStateHandle[StudioViewModel.KEY_ACTIVE_EDITING_TEXT_ID] = null
                changed = true
            }
            reduction.nextState
        }
        if (changed) {
            persistenceController.scheduleAutosave()
        }
    }

    fun redo() {
        if (uiState.value.isSaving) return
        var changed = false
        uiState.update { state ->
            val reduction = reduceRedo(state, StudioViewModel.MAX_UNDO_HISTORY)
            if (reduction.changed) {
                preEditTextDocSnapshot = null
                savedStateHandle[StudioViewModel.KEY_ACTIVE_EDITING_TEXT_ID] = null
                changed = true
            }
            reduction.nextState
        }
        if (changed) {
            persistenceController.scheduleAutosave()
        }
    }

    fun clearAllAnnotations() {
        if (uiState.value.isSaving) return
        val changed =
            applyEdit(pushHistory = true) { doc ->
                if (doc.strokes.isEmpty() && doc.textOverlays.isEmpty()) doc else AnnotationDoc()
            }
        if (changed) {
            preEditTextDocSnapshot = null
            savedStateHandle[StudioViewModel.KEY_ACTIVE_EDITING_TEXT_ID] = null
            uiState.update { it.copy(activeEditingTextId = null) }
            persistenceController.scheduleAutosave()
        }
    }

    private fun applyEdit(
        pushHistory: Boolean,
        transform: (AnnotationDoc) -> AnnotationDoc,
    ): Boolean {
        var changed = false
        uiState.update { state ->
            val (nextState, didChange) =
                applyDocEdit(
                    state = state,
                    pushHistory = pushHistory,
                    maxHistory = StudioViewModel.MAX_UNDO_HISTORY,
                    transform = transform,
                )
            changed = didChange
            nextState
        }
        return changed
    }

    private fun ensureTransformHistoryPushed() {
        if (hasPushedTransformSnapshot) return
        val snapshot = transformStartDoc ?: uiState.value.doc
        hasPushedTransformSnapshot = true
        uiState.update { state ->
            state.copy(
                undoStack = (state.undoStack + snapshot).takeLast(StudioViewModel.MAX_UNDO_HISTORY),
                redoStack = emptyList(),
            )
        }
    }

    private fun syncPreEditSnapshotIfEditing(overlayId: String) {
        val state = uiState.value
        if (state.activeEditingTextId == overlayId && preEditTextDocSnapshot != null) {
            preEditTextDocSnapshot = state.doc
        }
    }
}
