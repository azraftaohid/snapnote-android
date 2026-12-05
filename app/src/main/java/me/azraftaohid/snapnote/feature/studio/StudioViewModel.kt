package me.azraftaohid.snapnote.feature.studio

import android.graphics.Bitmap
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.azraftaohid.snapnote.core.common.AppResult
import me.azraftaohid.snapnote.core.common.ApplicationScope
import me.azraftaohid.snapnote.core.common.IoDispatcher
import me.azraftaohid.snapnote.core.data.DraftRepository
import me.azraftaohid.snapnote.core.data.SettingsRepository
import me.azraftaohid.snapnote.core.data.SnapRepository
import me.azraftaohid.snapnote.core.media.BoundedBitmapDecoder
import me.azraftaohid.snapnote.core.media.MediaStoreExporter
import me.azraftaohid.snapnote.core.model.ActiveAnnotationTool
import me.azraftaohid.snapnote.core.model.AnnotationDoc
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.CameraAspectRatio
import me.azraftaohid.snapnote.core.model.Draft
import me.azraftaohid.snapnote.core.model.NormalizedPoint
import me.azraftaohid.snapnote.core.model.PostCaptureBehavior
import me.azraftaohid.snapnote.core.model.SketchStroke
import me.azraftaohid.snapnote.core.model.Snap
import me.azraftaohid.snapnote.core.model.SnapNoteSettings
import me.azraftaohid.snapnote.core.model.TextBgStyle
import me.azraftaohid.snapnote.core.model.TextFontOption
import me.azraftaohid.snapnote.core.model.TextOverlayItem
import me.azraftaohid.snapnote.core.rendering.AnnotationRenderSpec
import me.azraftaohid.snapnote.core.rendering.AnnotationRenderer
import me.azraftaohid.snapnote.core.rendering.TimestampFormatter
import me.azraftaohid.snapnote.core.storage.SnapFileStore
import me.azraftaohid.snapnote.navigation.StudioKey
import java.io.File
import java.util.UUID

@HiltViewModel(assistedFactory = StudioViewModel.Factory::class)
class StudioViewModel
    @AssistedInject
    constructor(
        @Assisted val key: StudioKey,
        private val savedStateHandle: SavedStateHandle,
        private val draftRepository: DraftRepository,
        private val snapRepository: SnapRepository,
        private val settingsRepository: SettingsRepository,
        private val snapFileStore: SnapFileStore,
        private val boundedBitmapDecoder: BoundedBitmapDecoder,
        private val mediaStoreExporter: MediaStoreExporter,
        private val annotationRenderer: AnnotationRenderer,
        private val timestampFormatter: TimestampFormatter,
        @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
        @param:ApplicationScope private val appScope: CoroutineScope,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(key: StudioKey): StudioViewModel
        }

        private var activeDraftId: String = savedStateHandle.get<String>(KEY_DRAFT_ID) ?: key.draftId
        private var currentDraftBaseFile: String? = null
        private var currentSavedRenderFile: String? = null
        private var draftDeletedAfterSave: Boolean = false
        private var isSessionActive: Boolean = true

        private var autosaveJob: Job? = null
        private var saveJob: Job? = null
        private var shareJob: Job? = null
        private var hasPendingAutosave: Boolean = false
        private var autosaveRevision: Long = 0L

        private var preEditTextDocSnapshot: AnnotationDoc? = null
        private var transformStartDoc: AnnotationDoc? = null
        private var hasPushedTransformSnapshot: Boolean = false
        private var hasPushedTextSizeSliderSnapshot: Boolean = false

        private val _uiState =
            MutableStateFlow(
                StudioUiState(
                    draftId = activeDraftId,
                    savedSnapId = savedStateHandle.get<String>(KEY_SAVED_SNAP_ID) ?: key.snapId,
                    isLoading = true,
                ),
            )
        val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

        init {
            savedStateHandle[KEY_DRAFT_ID] = activeDraftId
            if (key.snapId != null && !savedStateHandle.contains(KEY_SAVED_SNAP_ID)) {
                savedStateHandle[KEY_SAVED_SNAP_ID] = key.snapId
            }

            viewModelScope.launch {
                settingsRepository.settings.collect { settings ->
                    _uiState.update { it.copy(settings = settings) }
                }
            }

            viewModelScope.launch {
                loadInitialSession()
            }
        }

        private suspend fun loadInitialSession() {
            val wasInitialized = savedStateHandle.get<Boolean>(KEY_INITIALIZED) ?: false
            val savedSnapId = savedStateHandle.get<String>(KEY_SAVED_SNAP_ID) ?: key.snapId
            val settings = settingsRepository.settings.first()

            val draftResult = draftRepository.getDraft(activeDraftId)
            val draft = (draftResult as? AppResult.Success)?.value

            if (draft != null) {
                val baseFile = snapFileStore.resolveDraftFile(draft.baseFile)
                val decoded = decodeEditingBitmap(baseFile)
                if (decoded == null) {
                    emitLoadFailure()
                    return
                }
                val existingSnap =
                    (draft.snapId ?: savedSnapId)?.let { id ->
                        (snapRepository.getSnap(id) as? AppResult.Success)?.value
                    }
                applyLoadedDraft(
                    draft = draft,
                    existingSnap = existingSnap,
                    bitmap = decoded,
                    settings = settings,
                    wasInitialized = wasInitialized,
                )
                return
            }

            if (savedSnapId != null) {
                val existingSnap = (snapRepository.getSnap(savedSnapId) as? AppResult.Success)?.value
                if (existingSnap != null) {
                    val baseFile = snapFileStore.resolveSnapFile(existingSnap.baseFile)
                    val decoded = decodeEditingBitmap(baseFile)
                    if (decoded != null) {
                        draftDeletedAfterSave = true
                        currentSavedRenderFile = existingSnap.renderFile
                        applyLoadedSnap(
                            snap = existingSnap,
                            bitmap = decoded,
                            settings = settings,
                            wasInitialized = wasInitialized,
                        )
                        return
                    }
                }
            }

            emitLoadFailure()
        }

        private suspend fun decodeEditingBitmap(file: File): Bitmap? =
            when (
                val result =
                    boundedBitmapDecoder.decodeFile(
                        file = file,
                        aspectRatio = CameraAspectRatio.FULL,
                    )
            ) {
                is AppResult.Success -> result.value.bitmap
                is AppResult.Error -> null
            }

        private fun applyLoadedDraft(
            draft: Draft,
            existingSnap: Snap?,
            bitmap: Bitmap,
            settings: SnapNoteSettings,
            wasInitialized: Boolean,
        ) {
            currentDraftBaseFile = draft.baseFile
            currentSavedRenderFile = existingSnap?.renderFile
            draftDeletedAfterSave = false

            val savedDoc = existingSnap?.annotations?.normalizedForDirtyCheck() ?: AnnotationDoc()
            val formattedStamp = timestampFormatter.format(draft.createdAtMillis)
            var resolvedDoc = draft.annotations
            var resolvedTool: ActiveAnnotationTool
            var resolvedEditingId: String? = null
            var keyboardToken = _uiState.value.keyboardRequestToken

            if (wasInitialized) {
                resolvedTool = restoreSavedTool(defaultTool = inferDefaultTool(resolvedDoc))
                val savedEditingId = savedStateHandle.get<String>(KEY_ACTIVE_EDITING_TEXT_ID)
                resolvedEditingId = savedEditingId?.takeIf { id -> resolvedDoc.textOverlays.any { it.id == id } }
                if (resolvedEditingId != null) {
                    preEditTextDocSnapshot = resolvedDoc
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
                        preEditTextDocSnapshot = resolvedDoc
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

            savedStateHandle[KEY_INITIALIZED] = true
            savedStateHandle[KEY_ACTIVE_TOOL] = resolvedTool.name
            savedStateHandle[KEY_ACTIVE_EDITING_TEXT_ID] = resolvedEditingId
            savedStateHandle[KEY_SAVED_SNAP_ID] = existingSnap?.id ?: draft.snapId

            val editingOverlay = resolvedEditingId?.let { id -> resolvedDoc.textOverlays.find { it.id == id } }
            _uiState.update { state ->
                state.copy(
                    draftId = draft.id,
                    savedSnapId = existingSnap?.id ?: draft.snapId,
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
            }
        }

        private fun applyLoadedSnap(
            snap: Snap,
            bitmap: Bitmap,
            settings: SnapNoteSettings,
            wasInitialized: Boolean,
        ) {
            val formattedStamp = timestampFormatter.format(snap.createdAtMillis)
            val restoredTool =
                if (wasInitialized) {
                    restoreSavedTool(defaultTool = inferDefaultTool(snap.annotations))
                } else {
                    inferDefaultTool(snap.annotations)
                }
            val savedEditingId =
                if (wasInitialized) {
                    savedStateHandle
                        .get<String>(KEY_ACTIVE_EDITING_TEXT_ID)
                        ?.takeIf { id -> snap.annotations.textOverlays.any { it.id == id } }
                } else {
                    null
                }
            if (savedEditingId != null) {
                preEditTextDocSnapshot = snap.annotations
            }

            savedStateHandle[KEY_INITIALIZED] = true
            savedStateHandle[KEY_ACTIVE_TOOL] = restoredTool.name
            savedStateHandle[KEY_ACTIVE_EDITING_TEXT_ID] = savedEditingId
            savedStateHandle[KEY_SAVED_SNAP_ID] = snap.id

            val editingOverlay = savedEditingId?.let { id -> snap.annotations.textOverlays.find { it.id == id } }
            _uiState.update { state ->
                state.copy(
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
            }
        }

        private fun emitLoadFailure() {
            _uiState.update {
                it.copy(
                    isLoading = false,
                    snackbarEvent = StudioSnackbarEvent.LOAD_FAILED,
                    pendingNavigation = StudioNavigationEvent.POP_BACK,
                )
            }
        }

        private fun inferDefaultTool(doc: AnnotationDoc): ActiveAnnotationTool =
            when {
                doc.textOverlays.isNotEmpty() -> ActiveAnnotationTool.TEXT
                doc.strokes.isNotEmpty() -> ActiveAnnotationTool.SKETCH
                else -> ActiveAnnotationTool.TEXT
            }

        private fun restoreSavedTool(defaultTool: ActiveAnnotationTool): ActiveAnnotationTool =
            savedStateHandle
                .get<String>(KEY_ACTIVE_TOOL)
                ?.let { name -> runCatching { ActiveAnnotationTool.valueOf(name) }.getOrNull() }
                ?: defaultTool

        fun onSelectTool(tool: ActiveAnnotationTool) {
            if (_uiState.value.isSaving) return
            if (tool == ActiveAnnotationTool.TEXT) {
                var didCreateNew = false
                _uiState.update { state ->
                    val existing = state.doc.textOverlays
                    if (existing.isEmpty()) {
                        didCreateNew = true
                        preEditTextDocSnapshot = state.doc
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
                        savedStateHandle[KEY_ACTIVE_TOOL] = ActiveAnnotationTool.TEXT.name
                        savedStateHandle[KEY_ACTIVE_EDITING_TEXT_ID] = newItem.id
                        state.copy(
                            activeTool = ActiveAnnotationTool.TEXT,
                            doc = state.doc.copy(textOverlays = listOf(newItem)),
                            activeEditingTextId = newItem.id,
                            keyboardRequestToken = state.keyboardRequestToken + 1,
                        )
                    } else {
                        savedStateHandle[KEY_ACTIVE_TOOL] = ActiveAnnotationTool.TEXT.name
                        state.copy(activeTool = ActiveAnnotationTool.TEXT)
                    }
                }
                if (didCreateNew) {
                    hasPushedTextSizeSliderSnapshot = false
                }
            } else {
                commitActiveTextIfNeeded(nextTool = tool)
            }
        }

        fun onAddNewTextAt(
            normalizedX: Float = 0.5f,
            normalizedY: Float = 0.42f,
        ) {
            if (_uiState.value.isSaving) return
            commitActiveTextIfNeeded(nextTool = ActiveAnnotationTool.TEXT)
            _uiState.update { state ->
                val cleanedDoc = state.doc.normalizedForDirtyCheck()
                preEditTextDocSnapshot = cleanedDoc
                hasPushedTextSizeSliderSnapshot = false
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
                savedStateHandle[KEY_ACTIVE_TOOL] = ActiveAnnotationTool.TEXT.name
                savedStateHandle[KEY_ACTIVE_EDITING_TEXT_ID] = newItem.id
                state.copy(
                    activeTool = ActiveAnnotationTool.TEXT,
                    doc = cleanedDoc.copy(textOverlays = cleanedDoc.textOverlays + newItem),
                    activeEditingTextId = newItem.id,
                    keyboardRequestToken = state.keyboardRequestToken + 1,
                )
            }
        }

        fun onFocusTextOverlay(id: String) {
            if (_uiState.value.isSaving) return
            if (_uiState.value.activeTool == ActiveAnnotationTool.SKETCH) return
            if (_uiState.value.activeEditingTextId == id) return
            commitActiveTextIfNeeded(nextTool = ActiveAnnotationTool.TEXT)
            _uiState.update { state ->
                val target = state.doc.textOverlays.find { it.id == id } ?: return@update state
                preEditTextDocSnapshot = state.doc
                hasPushedTextSizeSliderSnapshot = false
                savedStateHandle[KEY_ACTIVE_TOOL] = ActiveAnnotationTool.TEXT.name
                savedStateHandle[KEY_ACTIVE_EDITING_TEXT_ID] = id
                state.copy(
                    activeTool = ActiveAnnotationTool.TEXT,
                    activeEditingTextId = id,
                    pendingTextColorArgb = target.colorArgb,
                    pendingTextBgStyle = target.bgStyle,
                    pendingTextFont = target.fontOption,
                    pendingTextSizeSp = target.fontSizeSp,
                    keyboardRequestToken = state.keyboardRequestToken + 1,
                )
            }
        }

        fun onUpdateActiveText(newText: String) {
            if (_uiState.value.isSaving) return
            var docChanged = false
            _uiState.update { state ->
                val targetId = state.activeEditingTextId
                if (targetId == null) {
                    preEditTextDocSnapshot = state.doc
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
                    savedStateHandle[KEY_ACTIVE_EDITING_TEXT_ID] = created.id
                    docChanged = true
                    state.copy(
                        doc = state.doc.copy(textOverlays = state.doc.textOverlays + created),
                        activeEditingTextId = created.id,
                    )
                } else {
                    val updatedOverlays =
                        state.doc.textOverlays.map { item ->
                            if (item.id == targetId) item.copy(text = newText) else item
                        }
                    if (updatedOverlays != state.doc.textOverlays) {
                        docChanged = true
                    }
                    state.copy(doc = state.doc.copy(textOverlays = updatedOverlays))
                }
            }
            if (docChanged) {
                scheduleAutosave()
            }
        }

        fun onFinishTextEditing() {
            commitActiveTextIfNeeded(nextTool = null)
        }

        private fun commitActiveTextIfNeeded(nextTool: ActiveAnnotationTool?) {
            var docChanged = false
            _uiState.update { state ->
                val resolvedTool = nextTool ?: state.activeTool
                savedStateHandle[KEY_ACTIVE_TOOL] = resolvedTool.name
                savedStateHandle[KEY_ACTIVE_EDITING_TEXT_ID] = null
                hasPushedTextSizeSliderSnapshot = false

                val cleanedDoc = state.doc.normalizedForDirtyCheck()
                val snapshotBeforeEdit = preEditTextDocSnapshot
                preEditTextDocSnapshot = null

                val shouldPushHistory =
                    snapshotBeforeEdit != null && cleanedDoc != snapshotBeforeEdit.normalizedForDirtyCheck()

                if (cleanedDoc != state.doc || shouldPushHistory) {
                    docChanged = true
                }

                val nextUndo =
                    if (shouldPushHistory) {
                        (state.undoStack + snapshotBeforeEdit.normalizedForDirtyCheck()).takeLast(MAX_UNDO_HISTORY)
                    } else {
                        state.undoStack
                    }
                val nextRedo = if (shouldPushHistory) emptyList() else state.redoStack

                state.copy(
                    activeTool = resolvedTool,
                    doc = cleanedDoc,
                    activeEditingTextId = null,
                    undoStack = nextUndo,
                    redoStack = nextRedo,
                )
            }
            if (docChanged) {
                scheduleAutosave()
            }
        }

        fun onDeleteTextOverlay(id: String) {
            if (_uiState.value.isSaving) return
            val changed =
                applyEdit(pushHistory = true) { doc ->
                    doc.copy(textOverlays = doc.textOverlays.filterNot { it.id == id })
                }
            _uiState.update { state ->
                val nextEditing = if (state.activeEditingTextId == id) null else state.activeEditingTextId
                if (nextEditing == null) {
                    preEditTextDocSnapshot = null
                    savedStateHandle[KEY_ACTIVE_EDITING_TEXT_ID] = null
                }
                state.copy(
                    activeEditingTextId = nextEditing,
                    draggingTextId = if (state.draggingTextId == id) null else state.draggingTextId,
                    isDraggingOverTrash = false,
                )
            }
            if (changed) {
                scheduleAutosave()
            }
        }

        fun onBeginTextTransform(id: String) {
            val state = _uiState.value
            if (state.isSaving) return
            if (state.activeTool == ActiveAnnotationTool.SKETCH) return
            if (state.doc.textOverlays.none { it.id == id }) return
            transformStartDoc = state.doc
            hasPushedTransformSnapshot = false
        }

        fun onMoveTextOverlay(
            id: String,
            deltaNormalizedX: Float,
            deltaNormalizedY: Float,
        ) {
            if (_uiState.value.isSaving) return
            if (_uiState.value.activeTool == ActiveAnnotationTool.SKETCH) return
            ensureTransformHistoryPushed()
            val changed =
                applyEdit(pushHistory = false) { doc ->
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
                }
            if (changed) {
                syncPreEditSnapshotIfEditing(id)
                scheduleAutosave()
            }
        }

        fun onScaleTextOverlay(
            id: String,
            zoomFactor: Float,
        ) {
            if (_uiState.value.isSaving) return
            if (_uiState.value.activeTool == ActiveAnnotationTool.SKETCH) return
            if (zoomFactor == 1f) return
            ensureTransformHistoryPushed()
            var updatedSizeSp: Float? = null
            val changed =
                applyEdit(pushHistory = false) { doc ->
                    doc.copy(
                        textOverlays =
                            doc.textOverlays.map { item ->
                                if (item.id == id) {
                                    val newSize =
                                        (item.fontSizeSp * zoomFactor).coerceIn(
                                            AnnotationRenderSpec.TEXT_MIN_FONT_SIZE_SP,
                                            AnnotationRenderSpec.TEXT_MAX_FONT_SIZE_SP,
                                        )
                                    updatedSizeSp = newSize
                                    item.copy(fontSizeSp = newSize)
                                } else {
                                    item
                                }
                            },
                    )
                }
            val newSize = updatedSizeSp
            if (newSize != null && _uiState.value.activeEditingTextId == id) {
                _uiState.update { it.copy(pendingTextSizeSp = newSize) }
            }
            if (changed) {
                syncPreEditSnapshotIfEditing(id)
                scheduleAutosave()
            }
        }

        fun onUpdateTextDragState(
            id: String?,
            isOverTrash: Boolean,
        ) {
            _uiState.update { state ->
                state.copy(
                    draggingTextId = id,
                    isDraggingOverTrash = id != null && isOverTrash,
                )
            }
        }

        fun onCompleteTextDrag(id: String) {
            var deleted = false
            _uiState.update { state ->
                if (state.draggingTextId == id && state.isDraggingOverTrash) {
                    deleted = true
                    val remaining = state.doc.textOverlays.filterNot { it.id == id }
                    val nextEditing = if (state.activeEditingTextId == id) null else state.activeEditingTextId
                    if (nextEditing == null) {
                        preEditTextDocSnapshot = null
                        savedStateHandle[KEY_ACTIVE_EDITING_TEXT_ID] = null
                    }
                    val nextUndo =
                        if (!hasPushedTransformSnapshot) {
                            (state.undoStack + state.doc).takeLast(MAX_UNDO_HISTORY)
                        } else {
                            state.undoStack
                        }
                    state.copy(
                        doc = state.doc.copy(textOverlays = remaining),
                        activeEditingTextId = nextEditing,
                        draggingTextId = null,
                        isDraggingOverTrash = false,
                        undoStack = nextUndo,
                        redoStack = emptyList(),
                    )
                } else {
                    state.copy(
                        draggingTextId = null,
                        isDraggingOverTrash = false,
                    )
                }
            }
            transformStartDoc = null
            hasPushedTransformSnapshot = false
            if (deleted) {
                scheduleAutosave()
            }
        }

        fun onCancelTextDrag(id: String) {
            _uiState.update { state ->
                if (state.draggingTextId == id || state.isDraggingOverTrash) {
                    state.copy(draggingTextId = null, isDraggingOverTrash = false)
                } else {
                    state
                }
            }
            transformStartDoc = null
            hasPushedTransformSnapshot = false
        }

        fun onSelectTextColor(colorArgb: Int) {
            if (_uiState.value.isSaving) return
            val editingId = _uiState.value.activeEditingTextId
            if (editingId == null) {
                _uiState.update { it.copy(pendingTextColorArgb = colorArgb) }
                return
            }
            val changed =
                applyEdit(pushHistory = true) { doc ->
                    doc.copy(
                        textOverlays =
                            doc.textOverlays.map { item ->
                                if (item.id == editingId) item.copy(colorArgb = colorArgb) else item
                            },
                    )
                }
            _uiState.update { it.copy(pendingTextColorArgb = colorArgb) }
            if (changed) {
                syncPreEditSnapshotIfEditing(editingId)
                scheduleAutosave()
            }
        }

        fun onSelectTextBgStyle(style: TextBgStyle) {
            if (_uiState.value.isSaving) return
            val editingId = _uiState.value.activeEditingTextId
            if (editingId == null) {
                _uiState.update { it.copy(pendingTextBgStyle = style) }
                return
            }
            val changed =
                applyEdit(pushHistory = true) { doc ->
                    doc.copy(
                        textOverlays =
                            doc.textOverlays.map { item ->
                                if (item.id == editingId) item.copy(bgStyle = style) else item
                            },
                    )
                }
            _uiState.update { it.copy(pendingTextBgStyle = style) }
            if (changed) {
                syncPreEditSnapshotIfEditing(editingId)
                scheduleAutosave()
            }
        }

        fun onSelectTextFont(font: TextFontOption) {
            if (_uiState.value.isSaving) return
            val editingId = _uiState.value.activeEditingTextId
            if (editingId == null) {
                _uiState.update { it.copy(pendingTextFont = font) }
                return
            }
            val changed =
                applyEdit(pushHistory = true) { doc ->
                    doc.copy(
                        textOverlays =
                            doc.textOverlays.map { item ->
                                if (item.id == editingId) item.copy(fontOption = font) else item
                            },
                    )
                }
            _uiState.update { it.copy(pendingTextFont = font) }
            if (changed) {
                syncPreEditSnapshotIfEditing(editingId)
                scheduleAutosave()
            }
        }

        fun onChangeTextSize(sizeSp: Float) {
            if (_uiState.value.isSaving) return
            val clamped =
                sizeSp.coerceIn(
                    AnnotationRenderSpec.TEXT_MIN_FONT_SIZE_SP,
                    AnnotationRenderSpec.TEXT_MAX_FONT_SIZE_SP,
                )
            val editingId = _uiState.value.activeEditingTextId
            if (editingId == null) {
                _uiState.update { it.copy(pendingTextSizeSp = clamped) }
                return
            }
            val pushHistory = !hasPushedTextSizeSliderSnapshot
            val changed =
                applyEdit(pushHistory = pushHistory) { doc ->
                    doc.copy(
                        textOverlays =
                            doc.textOverlays.map { item ->
                                if (item.id == editingId) item.copy(fontSizeSp = clamped) else item
                            },
                    )
                }
            if (changed) {
                hasPushedTextSizeSliderSnapshot = true
                syncPreEditSnapshotIfEditing(editingId)
                scheduleAutosave()
            }
            _uiState.update { it.copy(pendingTextSizeSp = clamped) }
        }

        fun onTextSizeChangeFinished() {
            hasPushedTextSizeSliderSnapshot = false
        }

        fun onSelectBrushType(brushType: BrushType) {
            if (_uiState.value.isSaving) return
            if (_uiState.value.activeEditingTextId != null) {
                commitActiveTextIfNeeded(nextTool = ActiveAnnotationTool.SKETCH)
            }
            savedStateHandle[KEY_ACTIVE_TOOL] = ActiveAnnotationTool.SKETCH.name
            _uiState.update {
                it.copy(
                    brushType = brushType,
                    activeTool = ActiveAnnotationTool.SKETCH,
                )
            }
        }

        fun onSelectBrushColor(colorArgb: Int) {
            if (_uiState.value.isSaving) return
            _uiState.update { it.copy(brushColorArgb = colorArgb) }
        }

        fun onChangeBrushWidth(widthDp: Float) {
            if (_uiState.value.isSaving) return
            _uiState.update {
                it.copy(
                    brushWidthDp =
                        widthDp.coerceIn(
                            AnnotationRenderSpec.BRUSH_MIN_WIDTH_DP,
                            AnnotationRenderSpec.BRUSH_MAX_WIDTH_DP,
                        ),
                )
            }
        }

        fun onAddSketchStroke(
            points: List<NormalizedPoint>,
            canvasWidthPx: Float,
            canvasHeightPx: Float,
        ) {
            if (_uiState.value.isSaving) return
            if (points.isEmpty()) return
            val state = _uiState.value
            if (state.brushType == BrushType.ARROW_CALLOUT &&
                !annotationRenderer.isArrowLongEnough(points, canvasWidthPx, canvasHeightPx)
            ) {
                return
            }
            val newStroke =
                SketchStroke(
                    id = UUID.randomUUID().toString(),
                    points = points,
                    colorArgb = state.brushColorArgb,
                    strokeWidthDp = state.brushWidthDp,
                    brushType = state.brushType,
                )
            val changed =
                applyEdit(pushHistory = true) { doc ->
                    doc.copy(strokes = doc.strokes + newStroke)
                }
            if (changed) {
                scheduleAutosave()
            }
        }

        fun onUndo() {
            if (_uiState.value.isSaving) return
            var changed = false
            _uiState.update { state ->
                val preEdit = preEditTextDocSnapshot
                if (state.activeEditingTextId != null && preEdit != null && state.doc != preEdit) {
                    preEditTextDocSnapshot = null
                    savedStateHandle[KEY_ACTIVE_EDITING_TEXT_ID] = null
                    changed = true
                    state.copy(
                        doc = preEdit,
                        activeEditingTextId = null,
                        redoStack = (state.redoStack + state.doc.normalizedForDirtyCheck()).takeLast(MAX_UNDO_HISTORY),
                    )
                } else {
                    val previous = state.undoStack.lastOrNull() ?: return@update state
                    preEditTextDocSnapshot = null
                    savedStateHandle[KEY_ACTIVE_EDITING_TEXT_ID] = null
                    changed = true
                    state.copy(
                        doc = previous,
                        activeEditingTextId = null,
                        undoStack = state.undoStack.dropLast(1),
                        redoStack = (state.redoStack + state.doc.normalizedForDirtyCheck()).takeLast(MAX_UNDO_HISTORY),
                    )
                }
            }
            if (changed) {
                scheduleAutosave()
            }
        }

        fun onRedo() {
            if (_uiState.value.isSaving) return
            var changed = false
            _uiState.update { state ->
                val next = state.redoStack.lastOrNull() ?: return@update state
                preEditTextDocSnapshot = null
                savedStateHandle[KEY_ACTIVE_EDITING_TEXT_ID] = null
                changed = true
                state.copy(
                    doc = next,
                    activeEditingTextId = null,
                    undoStack = (state.undoStack + state.doc.normalizedForDirtyCheck()).takeLast(MAX_UNDO_HISTORY),
                    redoStack = state.redoStack.dropLast(1),
                )
            }
            if (changed) {
                scheduleAutosave()
            }
        }

        fun onClearAllAnnotations() {
            if (_uiState.value.isSaving) return
            val changed =
                applyEdit(pushHistory = true) { doc ->
                    if (doc.strokes.isEmpty() && doc.textOverlays.isEmpty()) {
                        doc
                    } else {
                        AnnotationDoc()
                    }
                }
            if (changed) {
                preEditTextDocSnapshot = null
                savedStateHandle[KEY_ACTIVE_EDITING_TEXT_ID] = null
                _uiState.update { it.copy(activeEditingTextId = null) }
                scheduleAutosave()
            }
        }

        fun onSaveSnap() {
            val current = _uiState.value
            if (current.isSaving || current.isLoading) return
            val baseBitmap = current.baseBitmap ?: return

            if (current.activeEditingTextId != null) {
                commitActiveTextIfNeeded(nextTool = null)
            }

            val snapshotState = _uiState.value
            val capturedDraftId = activeDraftId
            val capturedDraftBaseFile = currentDraftBaseFile
            val docToSave = snapshotState.doc.normalizedForDirtyCheck()
            val stampText = snapshotState.visibleStampText
            val isNewSnap = snapshotState.savedSnapId == null
            val existingSnapId = snapshotState.savedSnapId
            val createdAtMillis = snapshotState.createdAtMillis

            autosaveJob?.cancel()
            autosaveJob = null
            hasPendingAutosave = false

            _uiState.update {
                it.copy(
                    isSaving = true,
                    activeEditingTextId = null,
                    savedBannerVisible = false,
                )
            }

            saveJob =
                viewModelScope.launch {
                    try {
                        val saveResult =
                            withContext(ioDispatcher) {
                                renderAndPersistSnap(
                                    baseBitmap = baseBitmap,
                                    doc = docToSave,
                                    stampText = stampText,
                                    existingSnapId = existingSnapId,
                                    draftBaseFile = capturedDraftBaseFile,
                                    createdAtMillis = createdAtMillis,
                                )
                            }

                        if (!isSessionActive || capturedDraftId != activeDraftId) {
                            return@launch
                        }

                        when (saveResult) {
                            is AppResult.Success -> {
                                val savedSnap = saveResult.value
                                currentSavedRenderFile = savedSnap.renderFile
                                draftDeletedAfterSave = true
                                savedStateHandle[KEY_SAVED_SNAP_ID] = savedSnap.id
                                draftRepository.deleteDraft(capturedDraftId)

                                val exportResult =
                                    mediaStoreExporter.exportJpeg(
                                        displayName = savedSnap.renderFile,
                                        existingGalleryUri = savedSnap.galleryUri,
                                        writer = { out ->
                                            val renderFile = snapFileStore.resolveSnapFile(savedSnap.renderFile)
                                            renderFile.inputStream().use { input -> input.copyTo(out) }
                                        },
                                    )

                                val saveConfirmation =
                                    when (exportResult) {
                                        is AppResult.Success -> {
                                            val exportedUri = exportResult.value
                                            if (exportedUri != savedSnap.galleryUri) {
                                                snapRepository.updateGalleryUri(savedSnap.id, exportedUri)
                                            }
                                            StudioSaveConfirmation.SAVED_TO_GALLERY
                                        }

                                        is AppResult.Error -> {
                                            StudioSaveConfirmation.SAVED_IN_APP_ONLY
                                        }
                                    }

                                if (!isSessionActive || capturedDraftId != activeDraftId) {
                                    return@launch
                                }

                                _uiState.update { state ->
                                    state.copy(
                                        isSaving = false,
                                        savedSnapId = savedSnap.id,
                                        lastSavedDoc = docToSave,
                                        savedBannerVisible = true,
                                        saveConfirmation = saveConfirmation,
                                        pendingSnapSavedNotification = isNewSnap,
                                    )
                                }
                            }

                            is AppResult.Error -> {
                                _uiState.update { state ->
                                    state.copy(
                                        isSaving = false,
                                        snackbarEvent = StudioSnackbarEvent.SAVE_FAILED,
                                    )
                                }
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                        if (isSessionActive && capturedDraftId == activeDraftId) {
                            _uiState.update { state ->
                                state.copy(
                                    isSaving = false,
                                    snackbarEvent = StudioSnackbarEvent.SAVE_FAILED,
                                )
                            }
                        }
                    }
                }
        }

        private suspend fun renderAndPersistSnap(
            baseBitmap: Bitmap,
            doc: AnnotationDoc,
            stampText: String?,
            existingSnapId: String?,
            draftBaseFile: String?,
            createdAtMillis: Long,
        ): AppResult<Snap> {
            val rendered =
                try {
                    annotationRenderer.renderToBitmap(
                        baseBitmap = baseBitmap,
                        doc = doc,
                        stamp = stampText,
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    return AppResult.Error(t)
                }

            return try {
                val draftSourceFile =
                    draftBaseFile
                        ?.let { runCatching { snapFileStore.resolveDraftFile(it) }.getOrNull() }
                        ?.takeIf { it.isFile }

                snapRepository.saveSnap(
                    snapId = existingSnapId,
                    baseFileWriter = { out ->
                        if (draftSourceFile != null && draftSourceFile.isFile) {
                            draftSourceFile.inputStream().use { input -> input.copyTo(out) }
                        } else {
                            check(baseBitmap.compress(Bitmap.CompressFormat.JPEG, BASE_JPEG_QUALITY, out)) {
                                "Failed to encode base JPEG"
                            }
                        }
                    },
                    renderFileWriter = { out ->
                        check(rendered.compress(Bitmap.CompressFormat.JPEG, RENDER_JPEG_QUALITY, out)) {
                            "Failed to encode rendered JPEG"
                        }
                    },
                    width = rendered.width,
                    height = rendered.height,
                    caption = buildSnapCaption(doc),
                    annotations = doc,
                    createdAtMillis = createdAtMillis,
                )
            } finally {
                if (!rendered.isRecycled) {
                    rendered.recycle()
                }
            }
        }

        fun onShareSnap() {
            val current = _uiState.value
            if (current.isSaving || current.isSharing || current.isLoading) return
            val baseBitmap = current.baseBitmap ?: return

            if (current.activeEditingTextId != null) {
                commitActiveTextIfNeeded(nextTool = null)
            }

            val snapshotState = _uiState.value
            val capturedDraftId = activeDraftId
            val docToShare = snapshotState.doc.normalizedForDirtyCheck()
            val stampText = snapshotState.visibleStampText
            val savedRenderFile = currentSavedRenderFile
            val canReuseSavedRender =
                !snapshotState.isDirty &&
                    snapshotState.savedSnapId != null &&
                    savedRenderFile != null

            _uiState.update { it.copy(isSharing = true) }
            shareJob =
                viewModelScope.launch {
                    try {
                        val sharedFile =
                            withContext(ioDispatcher) {
                                if (canReuseSavedRender) {
                                    val candidate = snapFileStore.resolveSnapFile(savedRenderFile)
                                    if (candidate.isFile) {
                                        return@withContext candidate
                                    }
                                }
                                val rendered =
                                    annotationRenderer.renderToBitmap(
                                        baseBitmap = baseBitmap,
                                        doc = docToShare,
                                        stamp = stampText,
                                    )
                                try {
                                    snapFileStore.writeSharedFile { out ->
                                        check(rendered.compress(Bitmap.CompressFormat.JPEG, RENDER_JPEG_QUALITY, out)) {
                                            "Failed to write shared JPEG"
                                        }
                                    }
                                } finally {
                                    if (!rendered.isRecycled) {
                                        rendered.recycle()
                                    }
                                }
                            }

                        if (!isSessionActive || capturedDraftId != activeDraftId) return@launch
                        _uiState.update { state ->
                            state.copy(
                                isSharing = false,
                                pendingShareRequest =
                                    StudioShareRequest(
                                        filePath = sharedFile.path,
                                        caption = buildSnapCaption(docToShare),
                                    ),
                            )
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                        if (isSessionActive && capturedDraftId == activeDraftId) {
                            _uiState.update {
                                it.copy(
                                    isSharing = false,
                                    snackbarEvent = StudioSnackbarEvent.SHARE_FAILED,
                                )
                            }
                        }
                    }
                }
        }

        fun onShareHandled() {
            _uiState.update { it.copy(pendingShareRequest = null) }
        }

        fun onShareFailed() {
            _uiState.update {
                it.copy(
                    pendingShareRequest = null,
                    snackbarEvent = StudioSnackbarEvent.SHARE_FAILED,
                )
            }
        }

        fun onBackPressed() {
            val state = _uiState.value
            if (state.isSaving) return
            if (state.showDiscardDialog) {
                onKeepEditing()
                return
            }
            if (state.activeEditingTextId != null) {
                onFinishTextEditing()
                return
            }
            if (state.isDirty) {
                _uiState.update {
                    it.copy(
                        showDiscardDialog = true,
                        pendingExitTarget = StudioExitTarget.BACK,
                    )
                }
            } else {
                cleanupUnusedDraftIfNeeded()
                _uiState.update { it.copy(pendingNavigation = StudioNavigationEvent.POP_BACK) }
            }
        }

        fun onRetakeClicked() {
            val state = _uiState.value
            if (state.isSaving) return
            if (state.isDirty) {
                _uiState.update {
                    it.copy(
                        showDiscardDialog = true,
                        pendingExitTarget = StudioExitTarget.RETAKE,
                    )
                }
            } else {
                cleanupUnusedDraftIfNeeded()
                _uiState.update { it.copy(pendingNavigation = StudioNavigationEvent.POP_TO_CAMERA) }
            }
        }

        fun onConfirmDiscard() {
            val state = _uiState.value
            if (state.isSaving) return
            val target = state.pendingExitTarget ?: StudioExitTarget.BACK
            autosaveJob?.cancel()
            autosaveJob = null
            hasPendingAutosave = false

            val draftIdToDelete = activeDraftId
            if (!draftDeletedAfterSave) {
                appScope.launch(ioDispatcher) {
                    draftRepository.deleteDraft(draftIdToDelete)
                }
            }

            _uiState.update {
                it.copy(
                    showDiscardDialog = false,
                    pendingExitTarget = null,
                    activeEditingTextId = null,
                    pendingNavigation =
                        when (target) {
                            StudioExitTarget.BACK -> StudioNavigationEvent.POP_BACK
                            StudioExitTarget.RETAKE -> StudioNavigationEvent.POP_TO_CAMERA
                        },
                )
            }
        }

        fun onKeepEditing() {
            _uiState.update {
                it.copy(
                    showDiscardDialog = false,
                    pendingExitTarget = null,
                )
            }
        }

        fun onNavigationHandled() {
            _uiState.update { it.copy(pendingNavigation = null) }
        }

        fun onSnapSavedNotificationHandled() {
            _uiState.update { it.copy(pendingSnapSavedNotification = null) }
        }

        fun onDismissSavedBanner() {
            _uiState.update { it.copy(savedBannerVisible = false) }
        }

        fun onSnackbarHandled() {
            _uiState.update { it.copy(snackbarEvent = null) }
        }

        /**
         * Flushes any pending debounced draft autosave immediately on lifecycle ON_STOP so
         * rapid backgrounding or process death never drops recent strokes or text edits.
         */
        fun onStop() {
            if (!hasPendingAutosave) return
            val state = _uiState.value
            if (state.isLoading || state.isSaving || state.pendingNavigation != null) return

            autosaveJob?.cancel()
            autosaveJob = null
            val revisionToFlush = autosaveRevision
            val snapshotDoc = state.doc.normalizedForDirtyCheck()
            val draftIdToSave = activeDraftId
            val savedSnapId = state.savedSnapId
            val needsRecreatedDraft = draftDeletedAfterSave

            hasPendingAutosave = false
            appScope.launch(ioDispatcher) {
                persistDraftAnnotations(
                    draftId = draftIdToSave,
                    savedSnapId = savedSnapId,
                    recreateIfDeleted = needsRecreatedDraft,
                    doc = snapshotDoc,
                    revision = revisionToFlush,
                )
            }
        }

        private fun scheduleAutosave() {
            val state = _uiState.value
            if (state.isLoading || state.isSaving) return
            autosaveRevision += 1
            val targetRevision = autosaveRevision
            hasPendingAutosave = true
            autosaveJob?.cancel()
            autosaveJob =
                viewModelScope.launch {
                    delay(AUTOSAVE_DEBOUNCE_MS)
                    val latest = _uiState.value
                    if (!isSessionActive || latest.isSaving || latest.pendingNavigation != null) {
                        return@launch
                    }
                    val snapshotDoc = latest.doc.normalizedForDirtyCheck()
                    val draftIdToSave = activeDraftId
                    val savedSnapId = latest.savedSnapId
                    val needsRecreatedDraft = draftDeletedAfterSave
                    persistDraftAnnotations(
                        draftId = draftIdToSave,
                        savedSnapId = savedSnapId,
                        recreateIfDeleted = needsRecreatedDraft,
                        doc = snapshotDoc,
                        revision = targetRevision,
                    )
                }
        }

        private suspend fun persistDraftAnnotations(
            draftId: String,
            savedSnapId: String?,
            recreateIfDeleted: Boolean,
            doc: AnnotationDoc,
            revision: Long,
        ) {
            if (recreateIfDeleted && savedSnapId != null) {
                val snap = (snapRepository.getSnap(savedSnapId) as? AppResult.Success)?.value
                if (snap != null) {
                    val created = (draftRepository.createDraftFromSnap(snap) as? AppResult.Success)?.value
                    if (created != null) {
                        activeDraftId = created.id
                        currentDraftBaseFile = created.baseFile
                        draftDeletedAfterSave = false
                        savedStateHandle[KEY_DRAFT_ID] = created.id
                        _uiState.update { it.copy(draftId = created.id) }
                        draftRepository.autosaveAnnotations(created.id, doc)
                    }
                }
            } else if (!recreateIfDeleted) {
                draftRepository.autosaveAnnotations(draftId, doc)
            }
            if (autosaveRevision == revision) {
                hasPendingAutosave = false
            }
        }

        private fun cleanupUnusedDraftIfNeeded() {
            autosaveJob?.cancel()
            autosaveJob = null
            hasPendingAutosave = false
            val draftIdToDelete = activeDraftId
            if (!draftDeletedAfterSave) {
                appScope.launch(ioDispatcher) {
                    draftRepository.deleteDraft(draftIdToDelete)
                }
            }
        }

        private fun applyEdit(
            pushHistory: Boolean,
            transform: (AnnotationDoc) -> AnnotationDoc,
        ): Boolean {
            var changed = false
            _uiState.update { state ->
                val nextDoc = transform(state.doc)
                if (nextDoc == state.doc) return@update state
                changed = true
                val nextUndo =
                    if (pushHistory) {
                        (state.undoStack + state.doc).takeLast(MAX_UNDO_HISTORY)
                    } else {
                        state.undoStack
                    }
                val nextRedo = if (pushHistory) emptyList() else state.redoStack
                state.copy(
                    doc = nextDoc,
                    undoStack = nextUndo,
                    redoStack = nextRedo,
                )
            }
            return changed
        }

        private fun ensureTransformHistoryPushed() {
            if (hasPushedTransformSnapshot) return
            val snapshot = transformStartDoc ?: _uiState.value.doc
            hasPushedTransformSnapshot = true
            _uiState.update { state ->
                state.copy(
                    undoStack = (state.undoStack + snapshot).takeLast(MAX_UNDO_HISTORY),
                    redoStack = emptyList(),
                )
            }
        }

        private fun syncPreEditSnapshotIfEditing(overlayId: String) {
            val state = _uiState.value
            if (state.activeEditingTextId == overlayId && preEditTextDocSnapshot != null) {
                preEditTextDocSnapshot = state.doc
            }
        }

        private fun buildSnapCaption(doc: AnnotationDoc): String {
            val nonEmptyTexts = doc.textOverlays.filter { it.text.isNotBlank() }
            return when {
                nonEmptyTexts.isNotEmpty() -> nonEmptyTexts.joinToString(" • ") { it.text.trim() }
                doc.strokes.isNotEmpty() ->
                    "Freehand sketch (${doc.strokes.size} stroke${if (doc.strokes.size == 1) "" else "s"})"
                else -> "Captured frame"
            }
        }

        override fun onCleared() {
            isSessionActive = false
            autosaveJob?.cancel()
            saveJob?.cancel()
            shareJob?.cancel()
            val bitmapToRelease = _uiState.value.baseBitmap
            _uiState.update { it.copy(baseBitmap = null) }
            if (bitmapToRelease != null && !bitmapToRelease.isRecycled) {
                bitmapToRelease.recycle()
            }
            super.onCleared()
        }

        companion object {
            const val MAX_UNDO_HISTORY: Int = 50
            const val AUTOSAVE_DEBOUNCE_MS: Long = 400L

            private const val BASE_JPEG_QUALITY = 92
            private const val RENDER_JPEG_QUALITY = 94

            internal const val KEY_DRAFT_ID = "studio_active_draft_id"
            internal const val KEY_SAVED_SNAP_ID = "studio_saved_snap_id"
            internal const val KEY_ACTIVE_TOOL = "studio_active_tool"
            internal const val KEY_ACTIVE_EDITING_TEXT_ID = "studio_active_editing_text_id"
            internal const val KEY_INITIALIZED = "studio_initialized"
        }
    }
