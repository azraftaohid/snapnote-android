package me.azraftaohid.snapnote.feature.studio

import me.azraftaohid.snapnote.core.model.ActiveAnnotationTool
import me.azraftaohid.snapnote.core.model.AnnotationDoc
import me.azraftaohid.snapnote.core.model.NormalizedPoint
import me.azraftaohid.snapnote.core.model.SketchStroke
import me.azraftaohid.snapnote.core.model.TextOverlayItem
import me.azraftaohid.snapnote.core.rendering.AnnotationRenderSpec
import java.util.UUID

internal data class CommitTextReduction(
    val nextState: StudioUiState,
    val resolvedTool: ActiveAnnotationTool,
    val docChanged: Boolean,
)

internal data class UndoRedoReduction(
    val nextState: StudioUiState,
    val changed: Boolean,
)

internal data class CompleteDragReduction(
    val nextState: StudioUiState,
    val deleted: Boolean,
    val clearedActiveEditing: Boolean,
)

internal fun applyDocEdit(
    state: StudioUiState,
    pushHistory: Boolean,
    maxHistory: Int,
    transform: (AnnotationDoc) -> AnnotationDoc,
): Pair<StudioUiState, Boolean> {
    val nextDoc = transform(state.doc)
    if (nextDoc == state.doc) return state to false
    val nextUndo =
        if (pushHistory) {
            (state.undoStack + state.doc).takeLast(maxHistory)
        } else {
            state.undoStack
        }
    val nextRedo = if (pushHistory) emptyList() else state.redoStack
    return state.copy(
        doc = nextDoc,
        undoStack = nextUndo,
        redoStack = nextRedo,
        savedBannerVisible = false,
    ) to true
}

internal fun reduceSelectTextTool(state: StudioUiState): Triple<StudioUiState, TextOverlayItem?, Boolean> {
    val existing = state.doc.textOverlays
    return if (existing.isEmpty()) {
        val newItem =
            TextOverlayItem(
                id = UUID.randomUUID().toString(),
                text = "",
                normalizedX = 0.5f,
                normalizedY = 0.42f,
                colorArgb = state.pendingTextColorArgb,
                fontSizeSp = state.pendingTextSizeSp,
                bgStyle = state.pendingTextBgStyle,
                fontOption = state.pendingTextFont,
            )
        val nextState =
            state.copy(
                activeTool = ActiveAnnotationTool.TEXT,
                doc = state.doc.copy(textOverlays = listOf(newItem)),
                activeEditingTextId = newItem.id,
                savedBannerVisible = false,
                keyboardRequestToken = state.keyboardRequestToken + 1,
            )
        Triple(nextState, newItem, true)
    } else {
        Triple(state.copy(activeTool = ActiveAnnotationTool.TEXT), null, false)
    }
}

internal fun reduceAddNewTextAt(
    state: StudioUiState,
    normalizedX: Float,
    normalizedY: Float,
): Triple<StudioUiState, AnnotationDoc, TextOverlayItem> {
    val cleanedDoc = state.doc.normalizedForDirtyCheck()
    val newItem =
        TextOverlayItem(
            id = UUID.randomUUID().toString(),
            text = "",
            normalizedX =
                normalizedX.coerceIn(
                    AnnotationRenderSpec.MIN_NORMALIZED_COORD,
                    AnnotationRenderSpec.MAX_NORMALIZED_COORD,
                ),
            normalizedY =
                normalizedY.coerceIn(
                    AnnotationRenderSpec.MIN_NORMALIZED_COORD,
                    AnnotationRenderSpec.MAX_NORMALIZED_COORD,
                ),
            colorArgb = state.pendingTextColorArgb,
            fontSizeSp = state.pendingTextSizeSp,
            bgStyle = state.pendingTextBgStyle,
            fontOption = state.pendingTextFont,
        )
    val nextState =
        state.copy(
            activeTool = ActiveAnnotationTool.TEXT,
            doc = cleanedDoc.copy(textOverlays = cleanedDoc.textOverlays + newItem),
            activeEditingTextId = newItem.id,
            savedBannerVisible = false,
            keyboardRequestToken = state.keyboardRequestToken + 1,
        )
    return Triple(nextState, cleanedDoc, newItem)
}

internal fun reduceFocusTextOverlay(
    state: StudioUiState,
    id: String,
): Pair<StudioUiState, Boolean> {
    val target = state.doc.textOverlays.find { it.id == id } ?: return state to false
    val nextState =
        state.copy(
            activeTool = ActiveAnnotationTool.TEXT,
            activeEditingTextId = id,
            pendingTextColorArgb = target.colorArgb,
            pendingTextBgStyle = target.bgStyle,
            pendingTextFont = target.fontOption,
            pendingTextSizeSp = target.fontSizeSp,
            keyboardRequestToken = state.keyboardRequestToken + 1,
        )
    return nextState to true
}

internal fun reduceUpdateActiveText(
    state: StudioUiState,
    newText: String,
): Triple<StudioUiState, String?, Boolean> {
    val targetId = state.activeEditingTextId
    return if (targetId == null) {
        val created =
            TextOverlayItem(
                id = UUID.randomUUID().toString(),
                text = newText,
                normalizedX = 0.5f,
                normalizedY = 0.42f,
                colorArgb = state.pendingTextColorArgb,
                fontSizeSp = state.pendingTextSizeSp,
                bgStyle = state.pendingTextBgStyle,
                fontOption = state.pendingTextFont,
            )
        val nextState =
            state.copy(
                doc = state.doc.copy(textOverlays = state.doc.textOverlays + created),
                activeEditingTextId = created.id,
                savedBannerVisible = false,
            )
        Triple(nextState, created.id, true)
    } else {
        val updatedOverlays =
            state.doc.textOverlays.map { item ->
                if (item.id == targetId) item.copy(text = newText) else item
            }
        val docChanged = updatedOverlays != state.doc.textOverlays
        val nextState =
            state.copy(
                doc = state.doc.copy(textOverlays = updatedOverlays),
                savedBannerVisible = if (docChanged) false else state.savedBannerVisible,
            )
        Triple(nextState, null, docChanged)
    }
}

internal fun reduceCommitActiveText(
    state: StudioUiState,
    nextTool: ActiveAnnotationTool?,
    snapshotBeforeEdit: AnnotationDoc?,
    maxHistory: Int,
): CommitTextReduction {
    val resolvedTool = nextTool ?: state.activeTool
    val cleanedDoc = state.doc.normalizedForDirtyCheck()
    val shouldPushHistory =
        snapshotBeforeEdit != null && cleanedDoc != snapshotBeforeEdit.normalizedForDirtyCheck()
    val docChanged = cleanedDoc != state.doc || shouldPushHistory

    val nextUndo =
        if (shouldPushHistory) {
            (state.undoStack + snapshotBeforeEdit.normalizedForDirtyCheck()).takeLast(maxHistory)
        } else {
            state.undoStack
        }
    val nextRedo = if (shouldPushHistory) emptyList() else state.redoStack

    val nextState =
        state.copy(
            activeTool = resolvedTool,
            doc = cleanedDoc,
            activeEditingTextId = null,
            undoStack = nextUndo,
            redoStack = nextRedo,
            savedBannerVisible = if (docChanged) false else state.savedBannerVisible,
        )
    return CommitTextReduction(
        nextState = nextState,
        resolvedTool = resolvedTool,
        docChanged = docChanged,
    )
}

internal fun reduceMoveTextOverlay(
    doc: AnnotationDoc,
    id: String,
    deltaNormalizedX: Float,
    deltaNormalizedY: Float,
): AnnotationDoc =
    doc.copy(
        textOverlays =
            doc.textOverlays.map { item ->
                if (item.id == id) {
                    item.copy(
                        normalizedX =
                            (item.normalizedX + deltaNormalizedX).coerceIn(
                                AnnotationRenderSpec.MIN_NORMALIZED_COORD,
                                AnnotationRenderSpec.MAX_NORMALIZED_COORD,
                            ),
                        normalizedY =
                            (item.normalizedY + deltaNormalizedY).coerceIn(
                                AnnotationRenderSpec.MIN_NORMALIZED_COORD,
                                AnnotationRenderSpec.MAX_NORMALIZED_COORD,
                            ),
                    )
                } else {
                    item
                }
            },
    )

internal fun reduceCompleteTextDrag(
    state: StudioUiState,
    id: String,
    hasPushedTransformSnapshot: Boolean,
    maxHistory: Int,
): CompleteDragReduction {
    if (state.draggingTextId == id && state.isDraggingOverTrash) {
        val remaining = state.doc.textOverlays.filterNot { it.id == id }
        val nextEditing = if (state.activeEditingTextId == id) null else state.activeEditingTextId
        val nextUndo =
            if (!hasPushedTransformSnapshot) {
                (state.undoStack + state.doc).takeLast(maxHistory)
            } else {
                state.undoStack
            }
        val nextState =
            state.copy(
                doc = state.doc.copy(textOverlays = remaining),
                activeEditingTextId = nextEditing,
                draggingTextId = null,
                isDraggingOverTrash = false,
                undoStack = nextUndo,
                redoStack = emptyList(),
                savedBannerVisible = false,
            )
        return CompleteDragReduction(
            nextState = nextState,
            deleted = true,
            clearedActiveEditing = nextEditing == null,
        )
    }
    return CompleteDragReduction(
        nextState =
            state.copy(
                draggingTextId = null,
                isDraggingOverTrash = false,
            ),
        deleted = false,
        clearedActiveEditing = false,
    )
}

internal fun reduceUndo(
    state: StudioUiState,
    preEditSnapshot: AnnotationDoc?,
    maxHistory: Int,
): UndoRedoReduction {
    if (state.activeEditingTextId != null && preEditSnapshot != null && state.doc != preEditSnapshot) {
        return UndoRedoReduction(
            nextState =
                state.copy(
                    doc = preEditSnapshot,
                    activeEditingTextId = null,
                    redoStack = (state.redoStack + state.doc.normalizedForDirtyCheck()).takeLast(maxHistory),
                    savedBannerVisible = false,
                ),
            changed = true,
        )
    }
    val previous = state.undoStack.lastOrNull() ?: return UndoRedoReduction(state, changed = false)
    return UndoRedoReduction(
        nextState =
            state.copy(
                doc = previous,
                activeEditingTextId = null,
                undoStack = state.undoStack.dropLast(1),
                redoStack = (state.redoStack + state.doc.normalizedForDirtyCheck()).takeLast(maxHistory),
                savedBannerVisible = false,
            ),
        changed = true,
    )
}

internal fun reduceRedo(
    state: StudioUiState,
    maxHistory: Int,
): UndoRedoReduction {
    val next = state.redoStack.lastOrNull() ?: return UndoRedoReduction(state, changed = false)
    return UndoRedoReduction(
        nextState =
            state.copy(
                doc = next,
                activeEditingTextId = null,
                undoStack = (state.undoStack + state.doc.normalizedForDirtyCheck()).takeLast(maxHistory),
                redoStack = state.redoStack.dropLast(1),
                savedBannerVisible = false,
            ),
        changed = true,
    )
}

internal fun buildNewSketchStroke(
    state: StudioUiState,
    points: List<NormalizedPoint>,
): SketchStroke =
    SketchStroke(
        id = UUID.randomUUID().toString(),
        points = points,
        colorArgb = state.brushColorArgb,
        strokeWidthDp = state.brushWidthDp,
        brushType = state.brushType,
    )
