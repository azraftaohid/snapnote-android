package me.azraftaohid.snapnote.feature.captures

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.azraftaohid.snapnote.core.common.AppResult
import me.azraftaohid.snapnote.core.common.ApplicationScope
import me.azraftaohid.snapnote.core.common.IoDispatcher
import me.azraftaohid.snapnote.core.data.DraftRepository
import me.azraftaohid.snapnote.core.data.SnapRepository
import me.azraftaohid.snapnote.core.rendering.TimestampFormatter
import me.azraftaohid.snapnote.core.storage.SnapFileStore
import java.util.concurrent.atomic.AtomicLong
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
        private val savedStateHandle: SavedStateHandle,
    ) : ViewModel() {
        private sealed interface DeleteCommand {
            data class RequestDelete(
                val snapId: String,
                val previousPendingId: String?,
            ) : DeleteCommand

            data class UndoDelete(
                val snapId: String,
            ) : DeleteCommand

            data class CommitDelete(
                val snapId: String,
            ) : DeleteCommand
        }

        private val deleteCommands = Channel<DeleteCommand>(Channel.UNLIMITED)
        private val deleteTriggerCounter = AtomicLong(0L)
        private var openSnapJob: Job? = null

        private val _uiState =
            MutableStateFlow(
                CapturesUiState(
                    selectedFilter = restoreEnum(KEY_SELECTED_FILTER, CapturesFilter.ALL),
                    viewMode = restoreEnum(KEY_VIEW_MODE, CapturesViewMode.GRID),
                ),
            )
        val uiState: StateFlow<CapturesUiState> = _uiState.asStateFlow()

        init {
            appScope.launch(ioDispatcher) {
                for (command in deleteCommands) {
                    processDeleteCommand(command)
                }
            }

            viewModelScope.launch {
                snapRepository.snaps.collect { snaps ->
                    val cards =
                        withContext(ioDispatcher) {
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

        private suspend fun processDeleteCommand(command: DeleteCommand) {
            when (command) {
                is DeleteCommand.RequestDelete -> {
                    if (command.previousPendingId != null && command.previousPendingId != command.snapId) {
                        snapRepository.finalizePendingDelete(command.previousPendingId)
                    }
                    val result = snapRepository.markPendingDelete(command.snapId)
                    if (result is AppResult.Error) {
                        _uiState.update { state ->
                            if (state.pendingDelete?.snapId == command.snapId) {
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

                is DeleteCommand.UndoDelete -> {
                    snapRepository.undoPendingDelete(command.snapId)
                }

                is DeleteCommand.CommitDelete -> {
                    snapRepository.finalizePendingDelete(command.snapId)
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
                    try {
                        if (!isActive || _uiState.value.pendingDelete?.snapId == snapId) {
                            if (draft != null) {
                                appScope.launch(ioDispatcher) {
                                    draftRepository.deleteDraft(draft.id)
                                }
                            }
                            if (_uiState.value.openingSnapId == snapId) {
                                _uiState.update { it.copy(openingSnapId = null) }
                            }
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
                    } catch (e: CancellationException) {
                        if (draft != null) {
                            appScope.launch(ioDispatcher) {
                                draftRepository.deleteDraft(draft.id)
                            }
                        }
                        throw e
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
            val token = deleteTriggerCounter.incrementAndGet()
            val previous =
                _uiState.getAndUpdate { state ->
                    state.copy(
                        pendingDelete = CapturesPendingDelete(snapId = snapId, triggerToken = token),
                        openingSnapId = if (state.openingSnapId == snapId) null else state.openingSnapId,
                    )
                }
            deleteCommands.trySend(
                DeleteCommand.RequestDelete(
                    snapId = snapId,
                    previousPendingId = previous.pendingDelete?.snapId,
                ),
            )
        }

        fun onUndoDelete() {
            val previous =
                _uiState.getAndUpdate { state ->
                    if (state.pendingDelete == null) state else state.copy(pendingDelete = null)
                }
            val targetId = previous.pendingDelete?.snapId ?: return
            deleteCommands.trySend(DeleteCommand.UndoDelete(targetId))
        }

        fun onCommitDelete() {
            val previous =
                _uiState.getAndUpdate { state ->
                    if (state.pendingDelete == null) state else state.copy(pendingDelete = null)
                }
            val targetId = previous.pendingDelete?.snapId ?: return
            deleteCommands.trySend(DeleteCommand.CommitDelete(targetId))
        }

        fun onSelectFilter(filter: CapturesFilter) {
            savedStateHandle[KEY_SELECTED_FILTER] = filter.name
            _uiState.update { it.copy(selectedFilter = filter) }
        }

        fun onToggleViewMode() {
            val next =
                when (_uiState.value.viewMode) {
                    CapturesViewMode.GRID -> CapturesViewMode.LIST
                    CapturesViewMode.LIST -> CapturesViewMode.GRID
                }
            savedStateHandle[KEY_VIEW_MODE] = next.name
            _uiState.update { it.copy(viewMode = next) }
        }

        private inline fun <reified T : Enum<T>> restoreEnum(
            key: String,
            default: T,
        ): T {
            val name = savedStateHandle.get<String>(key) ?: return default
            return enumValues<T>().firstOrNull { it.name == name } ?: default
        }

        fun onSnackbarHandled() {
            _uiState.update { it.copy(snackbarEvent = null) }
        }

        override fun onCleared() {
            onCommitDelete()
            deleteCommands.close()
            super.onCleared()
        }

        private companion object {
            const val KEY_SELECTED_FILTER = "captures_selected_filter"
            const val KEY_VIEW_MODE = "captures_view_mode"
        }
    }
