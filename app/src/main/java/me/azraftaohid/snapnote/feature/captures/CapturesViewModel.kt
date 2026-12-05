package me.azraftaohid.snapnote.feature.captures

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import me.azraftaohid.snapnote.core.common.AppResult
import me.azraftaohid.snapnote.core.common.ApplicationScope
import me.azraftaohid.snapnote.core.common.IoDispatcher
import me.azraftaohid.snapnote.core.data.DraftRepository
import me.azraftaohid.snapnote.core.data.SnapRepository
import me.azraftaohid.snapnote.core.rendering.TimestampFormatter
import me.azraftaohid.snapnote.core.storage.SnapFileStore
import javax.inject.Inject

@HiltViewModel
class CapturesViewModel
    @Inject
    constructor(
        private val snapRepository: SnapRepository,
        private val draftRepository: DraftRepository,
        private val snapFileStore: SnapFileStore,
        private val timestampFormatter: TimestampFormatter,
        @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
        @param:ApplicationScope private val appScope: CoroutineScope,
    ) : ViewModel() {
        private val deleteMutex = Mutex()
        private var openSnapJob: Job? = null
        private var deleteTriggerCounter: Long = 0L

        private val _uiState = MutableStateFlow(CapturesUiState())
        val uiState: StateFlow<CapturesUiState> = _uiState.asStateFlow()

        init {
            viewModelScope.launch {
                snapRepository.snaps.collect { snaps ->
                    val cards =
                        snaps.map { snap ->
                            CaptureCardUiModel(
                                id = snap.id,
                                renderFile = snapFileStore.resolveSnapFile(snap.renderFile),
                                renderFileName = snap.renderFile,
                                createdAtMillis = snap.createdAtMillis,
                                formattedTimestamp = timestampFormatter.format(snap.createdAtMillis),
                                caption = snap.caption,
                                textLayerCount = snap.annotations.textOverlays.size,
                                strokeCount = snap.annotations.strokes.size,
                            )
                        }
                    _uiState.update { state ->
                        state.copy(
                            snaps = cards,
                            isSnapsLoaded = true,
                        )
                    }
                }
            }
        }

        fun onScreenClosed() {
            openSnapJob?.cancel()
            openSnapJob = null
            onCommitDelete()
            _uiState.update { state ->
                state.copy(
                    openingSnapId = null,
                    snackbarEvent = null,
                )
            }
        }

        fun onOpenSnap(snapId: String) {
            val currentState = _uiState.value
            if (currentState.openingSnapId == snapId) return
            if (currentState.pendingDelete?.snapId == snapId) return

            onCommitDelete()

            openSnapJob?.cancel()
            _uiState.update { it.copy(openingSnapId = snapId, snackbarEvent = null) }

            openSnapJob =
                viewModelScope.launch {
                    val snap = (snapRepository.getSnap(snapId) as? AppResult.Success)?.value
                    val draft =
                        if (snap != null) {
                            (draftRepository.createDraftFromSnap(snap) as? AppResult.Success)?.value
                        } else {
                            null
                        }

                    if (_uiState.value.pendingDelete?.snapId == snapId) {
                        if (draft != null) {
                            draftRepository.deleteDraft(draft.id)
                        }
                        _uiState.update { it.copy(openingSnapId = null) }
                        return@launch
                    }

                    if (draft != null) {
                        _uiState.update {
                            it.copy(
                                openingSnapId = null,
                                pendingOpenStudio =
                                    CapturesOpenStudioEvent(
                                        draftId = draft.id,
                                        snapId = snapId,
                                    ),
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                openingSnapId = null,
                                snackbarEvent = CapturesSnackbarEvent.OPEN_SNAP_FAILED,
                            )
                        }
                    }
                }
        }

        fun onOpenStudioHandled() {
            _uiState.update { it.copy(pendingOpenStudio = null) }
        }

        fun onShareSnap(snapId: String) {
            val item = _uiState.value.snaps.find { it.id == snapId } ?: return
            viewModelScope.launch {
                val file =
                    withContext(ioDispatcher) {
                        snapFileStore.resolveSnapFile(item.renderFileName).takeIf { it.isFile }
                    }
                if (file == null) {
                    _uiState.update { it.copy(snackbarEvent = CapturesSnackbarEvent.SHARE_FAILED) }
                } else {
                    _uiState.update {
                        it.copy(
                            pendingShareRequest =
                                CapturesShareRequest(
                                    filePath = file.path,
                                    caption = item.caption,
                                ),
                        )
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
                    snackbarEvent = CapturesSnackbarEvent.SHARE_FAILED,
                )
            }
        }

        fun onRequestDeleteSnap(snapId: String) {
            if (_uiState.value.openingSnapId == snapId) {
                openSnapJob?.cancel()
                openSnapJob = null
            }
            val previousPendingId = _uiState.value.pendingDelete?.snapId
            deleteTriggerCounter += 1L
            val token = deleteTriggerCounter
            _uiState.update { state ->
                state.copy(
                    pendingDelete = CapturesPendingDelete(snapId = snapId, triggerToken = token),
                    openingSnapId = if (state.openingSnapId == snapId) null else state.openingSnapId,
                )
            }
            appScope.launch(ioDispatcher) {
                deleteMutex.withLock {
                    if (previousPendingId != null && previousPendingId != snapId) {
                        snapRepository.finalizePendingDelete(previousPendingId)
                    }
                    val result = snapRepository.markPendingDelete(snapId)
                    if (result is AppResult.Error) {
                        _uiState.update { state ->
                            if (state.pendingDelete?.snapId == snapId) {
                                state.copy(
                                    pendingDelete = null,
                                    snackbarEvent = CapturesSnackbarEvent.DELETE_FAILED,
                                )
                            } else {
                                state
                            }
                        }
                    }
                }
            }
        }

        fun onUndoDelete() {
            val targetId = _uiState.value.pendingDelete?.snapId ?: return
            _uiState.update { it.copy(pendingDelete = null) }
            appScope.launch(ioDispatcher) {
                deleteMutex.withLock {
                    snapRepository.undoPendingDelete(targetId)
                }
            }
        }

        fun onCommitDelete() {
            val targetId = _uiState.value.pendingDelete?.snapId ?: return
            _uiState.update { it.copy(pendingDelete = null) }
            appScope.launch(ioDispatcher) {
                deleteMutex.withLock {
                    snapRepository.finalizePendingDelete(targetId)
                }
            }
        }

        fun onSnackbarHandled() {
            _uiState.update { it.copy(snackbarEvent = null) }
        }

        override fun onCleared() {
            onCommitDelete()
            super.onCleared()
        }
    }
