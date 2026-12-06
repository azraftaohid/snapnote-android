package me.azraftaohid.snapnote.feature.studio

import android.graphics.Bitmap
import androidx.lifecycle.SavedStateHandle
import me.azraftaohid.snapnote.core.model.ActiveAnnotationTool
import me.azraftaohid.snapnote.core.model.AnnotationDoc
import me.azraftaohid.snapnote.core.model.Draft
import me.azraftaohid.snapnote.core.model.PostCaptureBehavior
import me.azraftaohid.snapnote.core.model.Snap
import me.azraftaohid.snapnote.core.model.SnapNoteSettings
import me.azraftaohid.snapnote.core.model.TextOverlayItem
import java.util.UUID

internal data class InitializedSessionState(
    val uiState: StudioUiState,
    val preEditTextDocSnapshot: AnnotationDoc?,
    val resolvedTool: ActiveAnnotationTool,
    val resolvedEditingId: String?,
    val resolvedSavedSnapId: String?,
)

internal fun buildLoadedDraftSessionState(
    currentState: StudioUiState,
    draft: Draft,
    existingSnap: Snap?,
    bitmap: Bitmap,
    formattedStamp: String,
    settings: SnapNoteSettings,
    wasInitialized: Boolean,
    savedStateHandle: SavedStateHandle,
): InitializedSessionState {
    val savedDoc = existingSnap?.annotations?.normalizedForDirtyCheck() ?: AnnotationDoc()
    var resolvedDoc = draft.annotations
    var resolvedTool: ActiveAnnotationTool
    var resolvedEditingId: String? = null
    var preEditSnapshot: AnnotationDoc? = null
    var keyboardToken = currentState.keyboardRequestToken

    if (wasInitialized) {
        resolvedTool = restoreSavedTool(savedStateHandle, defaultTool = inferDefaultTool(resolvedDoc))
        val savedEditingId = savedStateHandle.get<String>(StudioViewModel.KEY_ACTIVE_EDITING_TEXT_ID)
        resolvedEditingId = savedEditingId?.takeIf { id -> resolvedDoc.textOverlays.any { it.id == id } }
        if (resolvedEditingId != null) {
            preEditSnapshot = resolvedDoc
        }
    } else if (existingSnap != null || resolvedDoc.textOverlays.isNotEmpty() || resolvedDoc.strokes.isNotEmpty()) {
        resolvedTool = inferDefaultTool(resolvedDoc)
        resolvedEditingId = null
    } else {
        when (settings.postCaptureBehavior) {
            PostCaptureBehavior.INSTANT_TEXT -> {
                val firstText =
                    TextOverlayItem(
                        id = UUID.randomUUID().toString(),
                        text = "",
                        normalizedX = 0.5f,
                        normalizedY = 0.40f,
                        colorArgb = settings.defaultTextColorArgb,
                        fontSizeSp = settings.defaultTextSizeSp,
                        bgStyle = settings.defaultTextBgStyle,
                        fontOption = settings.defaultTextFont,
                    )
                preEditSnapshot = resolvedDoc
                resolvedDoc = resolvedDoc.copy(textOverlays = listOf(firstText))
                resolvedEditingId = firstText.id
                resolvedTool = ActiveAnnotationTool.TEXT
                keyboardToken += 1
            }

            PostCaptureBehavior.FREEHAND_SKETCH -> {
                resolvedTool = ActiveAnnotationTool.SKETCH
            }

            PostCaptureBehavior.ASK_EVERY_TIME -> {
                resolvedTool = ActiveAnnotationTool.NONE
            }
        }
    }

    val resolvedSavedSnapId = existingSnap?.id ?: draft.snapId
    val editingOverlay = resolvedEditingId?.let { id -> resolvedDoc.textOverlays.find { it.id == id } }
    val nextState =
        currentState.copy(
            draftId = draft.id,
            savedSnapId = resolvedSavedSnapId,
            baseBitmap = bitmap,
            createdAtMillis = draft.createdAtMillis,
            formattedTimestamp = formattedStamp,
            isLoading = false,
            doc = resolvedDoc,
            lastSavedDoc = savedDoc,
            activeTool = resolvedTool,
            activeEditingTextId = resolvedEditingId,
            keyboardRequestToken = keyboardToken,
            pendingTextColorArgb = editingOverlay?.colorArgb ?: settings.defaultTextColorArgb,
            pendingTextBgStyle = editingOverlay?.bgStyle ?: settings.defaultTextBgStyle,
            pendingTextFont = editingOverlay?.fontOption ?: settings.defaultTextFont,
            pendingTextSizeSp = editingOverlay?.fontSizeSp ?: settings.defaultTextSizeSp,
            brushType = settings.defaultBrushType,
            brushColorArgb = settings.defaultBrushColorArgb,
            brushWidthDp = settings.defaultBrushWidthDp,
            settings = settings,
        )
    return InitializedSessionState(
        uiState = nextState,
        preEditTextDocSnapshot = preEditSnapshot,
        resolvedTool = resolvedTool,
        resolvedEditingId = resolvedEditingId,
        resolvedSavedSnapId = resolvedSavedSnapId,
    )
}

internal fun buildLoadedSnapSessionState(
    currentState: StudioUiState,
    activeDraftId: String,
    snap: Snap,
    bitmap: Bitmap,
    formattedStamp: String,
    settings: SnapNoteSettings,
    wasInitialized: Boolean,
    savedStateHandle: SavedStateHandle,
): InitializedSessionState {
    val restoredTool =
        if (wasInitialized) {
            restoreSavedTool(savedStateHandle, defaultTool = inferDefaultTool(snap.annotations))
        } else {
            inferDefaultTool(snap.annotations)
        }
    val savedEditingId =
        if (wasInitialized) {
            savedStateHandle
                .get<String>(StudioViewModel.KEY_ACTIVE_EDITING_TEXT_ID)
                ?.takeIf { id -> snap.annotations.textOverlays.any { it.id == id } }
        } else {
            null
        }
    val preEditSnapshot = if (savedEditingId != null) snap.annotations else null

    val editingOverlay = savedEditingId?.let { id -> snap.annotations.textOverlays.find { it.id == id } }
    val nextState =
        currentState.copy(
            draftId = activeDraftId,
            savedSnapId = snap.id,
            baseBitmap = bitmap,
            createdAtMillis = snap.createdAtMillis,
            formattedTimestamp = formattedStamp,
            isLoading = false,
            doc = snap.annotations,
            lastSavedDoc = snap.annotations.normalizedForDirtyCheck(),
            activeTool = restoredTool,
            activeEditingTextId = savedEditingId,
            pendingTextColorArgb = editingOverlay?.colorArgb ?: settings.defaultTextColorArgb,
            pendingTextBgStyle = editingOverlay?.bgStyle ?: settings.defaultTextBgStyle,
            pendingTextFont = editingOverlay?.fontOption ?: settings.defaultTextFont,
            pendingTextSizeSp = editingOverlay?.fontSizeSp ?: settings.defaultTextSizeSp,
            brushType = settings.defaultBrushType,
            brushColorArgb = settings.defaultBrushColorArgb,
            brushWidthDp = settings.defaultBrushWidthDp,
            settings = settings,
        )
    return InitializedSessionState(
        uiState = nextState,
        preEditTextDocSnapshot = preEditSnapshot,
        resolvedTool = restoredTool,
        resolvedEditingId = savedEditingId,
        resolvedSavedSnapId = snap.id,
    )
}

internal fun inferDefaultTool(doc: AnnotationDoc): ActiveAnnotationTool =
    when {
        doc.textOverlays.isNotEmpty() -> ActiveAnnotationTool.TEXT
        doc.strokes.isNotEmpty() -> ActiveAnnotationTool.SKETCH
        else -> ActiveAnnotationTool.TEXT
    }

internal fun restoreSavedTool(
    savedStateHandle: SavedStateHandle,
    defaultTool: ActiveAnnotationTool,
): ActiveAnnotationTool =
    savedStateHandle
        .get<String>(StudioViewModel.KEY_ACTIVE_TOOL)
        ?.let { name -> runCatching { ActiveAnnotationTool.valueOf(name) }.getOrNull() }
        ?: defaultTool
