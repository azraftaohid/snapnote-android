package me.azraftaohid.snapnote.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.azraftaohid.snapnote.R
import me.azraftaohid.snapnote.core.common.AppResult
import me.azraftaohid.snapnote.core.data.DraftRepository
import me.azraftaohid.snapnote.core.data.SnapRepository
import me.azraftaohid.snapnote.core.model.SavedSnapItem
import me.azraftaohid.snapnote.data.SnapNoteRepository
import javax.inject.Inject

/**
 * Temporary legacy host ViewModel retaining only Recent Captures state until P6 replaces
 * RecentCapturesScreen and SnapNoteRepository.
 */
data class LegacyCapturesUiState(
    val pendingDeleteSnap: SavedSnapItem? = null,
    val openingSnapId: String? = null,
    val galleryErrorMessage: String? = null,
    val pendingGalleryScrollToTop: Boolean = false,
)

@HiltViewModel
class SnapNoteViewModel
    @Inject
    constructor(
        application: Application,
        private val repository: SnapNoteRepository,
        private val snapRepository: SnapRepository,
        private val draftRepository: DraftRepository,
    ) : AndroidViewModel(application) {
        private var openSnapJob: Job? = null

        val savedSnaps: StateFlow<List<SavedSnapItem>> = repository.savedSnaps
        val isSnapsLoaded: StateFlow<Boolean> = repository.isSnapsLoaded

        private val _uiState = MutableStateFlow(LegacyCapturesUiState())
        val uiState: StateFlow<LegacyCapturesUiState> = _uiState.asStateFlow()

        fun getCachedThumbnail(filePath: String): Bitmap? = repository.getCachedThumbnail(filePath)

        suspend fun loadThumbnail(filePath: String): Bitmap? = repository.getThumbnailBitmap(filePath)

        fun openRecentCaptures() {
            _uiState.update { state ->
                state.copy(galleryErrorMessage = null)
            }
        }

        fun closeRecentCaptures() {
            openSnapJob?.cancel()
            openSnapJob = null
            commitPendingDelete()
            _uiState.update { state ->
                state.copy(
                    openingSnapId = null,
                    galleryErrorMessage = null,
                )
            }
        }

        fun prepareDraftForSavedSnap(
            item: SavedSnapItem,
            onReady: (draftId: String, snapId: String) -> Unit,
        ) {
            val currentState = _uiState.value
            if (currentState.openingSnapId == item.id) return
            if (currentState.pendingDeleteSnap?.id == item.id) return

            commitPendingDelete()

            openSnapJob?.cancel()
            _uiState.update { it.copy(openingSnapId = item.id, galleryErrorMessage = null) }

            openSnapJob =
                viewModelScope.launch {
                    val snap = (snapRepository.getSnap(item.id) as? AppResult.Success)?.value
                    val draft =
                        if (snap != null) {
                            (draftRepository.createDraftFromSnap(snap) as? AppResult.Success)?.value
                        } else {
                            null
                        }

                    if (_uiState.value.pendingDeleteSnap?.id == item.id) {
                        if (draft != null) {
                            draftRepository.deleteDraft(draft.id)
                        }
                        _uiState.update { it.copy(openingSnapId = null) }
                        return@launch
                    }

                    if (draft != null) {
                        _uiState.update { it.copy(openingSnapId = null) }
                        onReady(draft.id, item.id)
                    } else {
                        val errMsg = getApplication<Application>().getString(R.string.error_open_snap_failed)
                        _uiState.update { state ->
                            state.copy(
                                openingSnapId = null,
                                galleryErrorMessage = errMsg,
                            )
                        }
                    }
                }
        }

        fun markNewSnapSaved() {
            _uiState.update { it.copy(pendingGalleryScrollToTop = true) }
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
                    openingSnapId = if (state.openingSnapId == item.id) null else state.openingSnapId,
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

        fun shareExistingSnap(
            item: SavedSnapItem,
            onShareIntentReady: (android.content.Intent) -> Unit,
        ) {
            repository.createShareIntent(item)?.let(onShareIntentReady)
        }

        override fun onCleared() {
            super.onCleared()
            commitPendingDelete()
        }
    }
