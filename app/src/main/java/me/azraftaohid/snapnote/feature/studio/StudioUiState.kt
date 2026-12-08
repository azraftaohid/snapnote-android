package me.azraftaohid.snapnote.feature.studio

import android.graphics.Bitmap
import me.azraftaohid.snapnote.core.model.ActiveAnnotationTool
import me.azraftaohid.snapnote.core.model.AnnotationDoc
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.SnapNoteSettings
import me.azraftaohid.snapnote.core.model.TextBgStyle
import me.azraftaohid.snapnote.core.model.TextFontOption

enum class StudioExitTarget {
    BACK,
    RETAKE,
}

enum class StudioNavigationEvent {
    POP_BACK,
    POP_TO_CAMERA,
}

enum class StudioSnackbarEvent {
    LOAD_FAILED,
    SAVE_FAILED,
    DRAFT_SAVE_FAILED,
    SHARE_FAILED,
}

enum class StudioSaveConfirmation {
    SAVED_TO_GALLERY,
    SAVED_IN_APP_ONLY,
}

data class StudioShareRequest(
    val filePath: String,
    val caption: String,
)

fun AnnotationDoc.normalizedForDirtyCheck(): AnnotationDoc = copy(textOverlays = textOverlays.filter { it.text.isNotBlank() })

data class StudioUiState(
    val draftId: String = "",
    val savedSnapId: String? = null,
    val baseBitmap: Bitmap? = null,
    val createdAtMillis: Long = 0L,
    val formattedTimestamp: String? = null,
    val isLoading: Boolean = true,
    val doc: AnnotationDoc = AnnotationDoc(),
    val lastSavedDoc: AnnotationDoc = AnnotationDoc(),
    val activeTool: ActiveAnnotationTool = ActiveAnnotationTool.TEXT,
    val activeEditingTextId: String? = null,
    val draggingTextId: String? = null,
    val isDraggingOverTrash: Boolean = false,
    val keyboardRequestToken: Int = 0,
    val undoStack: List<AnnotationDoc> = emptyList(),
    val redoStack: List<AnnotationDoc> = emptyList(),
    val pendingTextColorArgb: Int = 0xFFFFFFFF.toInt(),
    val pendingTextBgStyle: TextBgStyle = TextBgStyle.TRANSLUCENT_PILL,
    val pendingTextFont: TextFontOption = TextFontOption.DISPLAY_GROTESK,
    val pendingTextSizeSp: Float = 24f,
    val brushType: BrushType = BrushType.INK_PEN,
    val brushColorArgb: Int = 0xFFFF8A2B.toInt(),
    val brushWidthDp: Float = 6f,
    val settings: SnapNoteSettings = SnapNoteSettings(),
    val isSaving: Boolean = false,
    val isSharing: Boolean = false,
    val showDiscardDialog: Boolean = false,
    val pendingExitTarget: StudioExitTarget? = null,
    val savedBannerVisible: Boolean = false,
    val saveConfirmation: StudioSaveConfirmation = StudioSaveConfirmation.SAVED_TO_GALLERY,
    val snackbarEvent: StudioSnackbarEvent? = null,
    val pendingShareRequest: StudioShareRequest? = null,
    val pendingNavigation: StudioNavigationEvent? = null,
    val pendingSnapSavedNotification: Boolean? = null,
) {
    val isDirty: Boolean
        get() = doc.normalizedForDirtyCheck() != lastSavedDoc.normalizedForDirtyCheck()

    val canUndo: Boolean
        get() = undoStack.isNotEmpty() && !isSaving

    val canRedo: Boolean
        get() = redoStack.isNotEmpty() && !isSaving

    val hasAnnotations: Boolean
        get() = doc.strokes.isNotEmpty() || doc.textOverlays.any { it.text.isNotBlank() }

    val visibleStampText: String?
        get() = if (settings.autoStampTimestamp) formattedTimestamp else null
}
