package me.azraftaohid.snapnote.feature.studio

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.azraftaohid.snapnote.core.common.ApplicationScope
import me.azraftaohid.snapnote.core.common.IoDispatcher
import me.azraftaohid.snapnote.core.data.DraftRepository
import me.azraftaohid.snapnote.core.data.SettingsRepository
import me.azraftaohid.snapnote.core.data.SnapRepository
import me.azraftaohid.snapnote.core.media.BoundedBitmapDecoder
import me.azraftaohid.snapnote.core.media.MediaStoreExporter
import me.azraftaohid.snapnote.core.model.ActiveAnnotationTool
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.NormalizedPoint
import me.azraftaohid.snapnote.core.model.TextBgStyle
import me.azraftaohid.snapnote.core.model.TextFontOption
import me.azraftaohid.snapnote.core.rendering.AnnotationRenderer
import me.azraftaohid.snapnote.core.rendering.SnapCaptionFormatter
import me.azraftaohid.snapnote.core.rendering.TimestampFormatter
import me.azraftaohid.snapnote.core.storage.SnapFileStore
import me.azraftaohid.snapnote.navigation.StudioKey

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
        private val snapCaptionFormatter: SnapCaptionFormatter,
        @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
        @param:ApplicationScope private val appScope: CoroutineScope,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(key: StudioKey): StudioViewModel
        }

        private val initialDraftId: String = savedStateHandle.get<String>(KEY_DRAFT_ID) ?: key.draftId

        private val _uiState =
            MutableStateFlow(
                StudioUiState(
                    draftId = initialDraftId,
                    savedSnapId = savedStateHandle.get<String>(KEY_SAVED_SNAP_ID) ?: key.snapId,
                    isLoading = true,
                ),
            )
        val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

        private val persistenceController =
            StudioPersistenceController(
                keySnapId = key.snapId,
                savedStateHandle = savedStateHandle,
                settingsRepository = settingsRepository,
                draftWriteQueue =
                    StudioDraftWriteQueue(
                        draftRepository = draftRepository,
                        snapRepository = snapRepository,
                        ioDispatcher = ioDispatcher,
                        appScope = appScope,
                    ),
                mediaCoordinator =
                    StudioMediaCoordinator(
                        draftRepository = draftRepository,
                        snapRepository = snapRepository,
                        snapFileStore = snapFileStore,
                        boundedBitmapDecoder = boundedBitmapDecoder,
                        mediaStoreExporter = mediaStoreExporter,
                        annotationRenderer = annotationRenderer,
                        timestampFormatter = timestampFormatter,
                        snapCaptionFormatter = snapCaptionFormatter,
                        ioDispatcher = ioDispatcher,
                    ),
                ioDispatcher = ioDispatcher,
                viewModelScope = viewModelScope,
                uiState = _uiState,
                initialDraftId = initialDraftId,
            )

        private val editorController =
            StudioEditorController(
                savedStateHandle = savedStateHandle,
                uiState = _uiState,
                persistenceController = persistenceController,
                annotationRenderer = annotationRenderer,
            )

        init {
            savedStateHandle[KEY_DRAFT_ID] = initialDraftId
            if (key.snapId != null && !savedStateHandle.contains(KEY_SAVED_SNAP_ID)) {
                savedStateHandle[KEY_SAVED_SNAP_ID] = key.snapId
            }

            persistenceController.start()

            viewModelScope.launch {
                settingsRepository.settings.collect { settings ->
                    _uiState.update { it.copy(settings = settings) }
                }
            }

            viewModelScope.launch {
                persistenceController.loadInitialSession { initialized ->
                    editorController.applyInitializedSession(initialized)
                }
            }
        }

        fun onSelectTool(tool: ActiveAnnotationTool) = editorController.selectTool(tool)

        fun onAddNewTextAt(
            normalizedX: Float = 0.5f,
            normalizedY: Float = 0.42f,
        ) = editorController.addNewTextAt(normalizedX, normalizedY)

        fun onFocusTextOverlay(id: String) = editorController.focusTextOverlay(id)

        fun onUpdateActiveText(newText: String) = editorController.updateActiveText(newText)

        fun onFinishTextEditing() = editorController.commitActiveTextIfNeeded(nextTool = null)

        fun onDeleteTextOverlay(id: String) = editorController.deleteTextOverlay(id)

        fun onBeginTextTransform(id: String) = editorController.beginTextTransform(id)

        fun onMoveTextOverlay(
            id: String,
            deltaNormalizedX: Float,
            deltaNormalizedY: Float,
        ) = editorController.moveTextOverlay(id, deltaNormalizedX, deltaNormalizedY)

        fun onScaleTextOverlay(
            id: String,
            zoomFactor: Float,
        ) = editorController.scaleTextOverlay(id, zoomFactor)

        fun onUpdateTextDragState(
            id: String?,
            isOverTrash: Boolean,
        ) = editorController.updateTextDragState(id, isOverTrash)

        fun onCompleteTextDrag(id: String) = editorController.completeTextDrag(id)

        fun onCancelTextDrag(id: String) = editorController.cancelTextDrag(id)

        fun onSelectTextColor(colorArgb: Int) = editorController.selectTextColor(colorArgb)

        fun onSelectTextBgStyle(style: TextBgStyle) = editorController.selectTextBgStyle(style)

        fun onSelectTextFont(font: TextFontOption) = editorController.selectTextFont(font)

        fun onChangeTextSize(sizeSp: Float) = editorController.changeTextSize(sizeSp)

        fun onTextSizeChangeFinished() = editorController.onTextSizeChangeFinished()

        fun onSelectBrushType(brushType: BrushType) = editorController.selectBrushType(brushType)

        fun onSelectBrushColor(colorArgb: Int) = editorController.selectBrushColor(colorArgb)

        fun onChangeBrushWidth(widthDp: Float) = editorController.changeBrushWidth(widthDp)

        fun onAddSketchStroke(
            points: List<NormalizedPoint>,
            canvasWidthPx: Float,
            canvasHeightPx: Float,
        ) = editorController.addSketchStroke(points, canvasWidthPx, canvasHeightPx)

        fun onUndo() = editorController.undo()

        fun onRedo() = editorController.redo()

        fun onClearAllAnnotations() = editorController.clearAllAnnotations()

        fun onSaveSnap() =
            persistenceController.launchSave {
                editorController.commitActiveTextIfNeeded(nextTool = null)
            }

        fun onShareSnap() =
            persistenceController.launchShare {
                editorController.commitActiveTextIfNeeded(nextTool = null)
            }

        fun onShareHandled() {
            _uiState.update { it.copy(pendingShareRequest = null) }
        }

        fun onShareFailed() {
            _uiState.update {
                it.copy(pendingShareRequest = null, snackbarEvent = StudioSnackbarEvent.SHARE_FAILED)
            }
        }

        fun onBackPressed() {
            val state = _uiState.value
            if (state.isSaving || state.isSharing) return
            if (state.showDiscardDialog) {
                onKeepEditing()
                return
            }
            if (state.activeEditingTextId != null) {
                onFinishTextEditing()
                return
            }
            if (state.isDirty) {
                _uiState.update { it.copy(showDiscardDialog = true, pendingExitTarget = StudioExitTarget.BACK) }
            } else {
                persistenceController.cleanupUnusedDraftIfNeeded()
                _uiState.update { it.copy(pendingNavigation = StudioNavigationEvent.POP_BACK) }
            }
        }

        fun onRetakeClicked() {
            val state = _uiState.value
            if (state.isSaving || state.isSharing) return
            if (state.isDirty) {
                _uiState.update { it.copy(showDiscardDialog = true, pendingExitTarget = StudioExitTarget.RETAKE) }
            } else {
                persistenceController.cleanupUnusedDraftIfNeeded()
                _uiState.update { it.copy(pendingNavigation = StudioNavigationEvent.POP_TO_CAMERA) }
            }
        }

        fun onConfirmDiscard() {
            val state = _uiState.value
            if (state.isSaving || state.isSharing) return
            val target = state.pendingExitTarget ?: StudioExitTarget.BACK
            persistenceController.cleanupUnusedDraftIfNeeded()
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
            _uiState.update { it.copy(showDiscardDialog = false, pendingExitTarget = null) }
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
        fun onStop() = persistenceController.flushOnStop()

        override fun onCleared() {
            persistenceController.close()
            _uiState.update { it.copy(baseBitmap = null) }
            super.onCleared()
        }

        companion object {
            const val MAX_UNDO_HISTORY: Int = 50
            const val AUTOSAVE_DEBOUNCE_MS: Long = 400L

            internal const val KEY_DRAFT_ID = "studio_active_draft_id"
            internal const val KEY_SAVED_SNAP_ID = "studio_saved_snap_id"
            internal const val KEY_ACTIVE_TOOL = "studio_active_tool"
            internal const val KEY_ACTIVE_EDITING_TEXT_ID = "studio_active_editing_text_id"
            internal const val KEY_INITIALIZED = "studio_initialized"
        }
    }
