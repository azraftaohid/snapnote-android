package me.azraftaohid.snapnote.feature.captures

import java.io.File

data class CaptureCardUiModel(
    val id: String,
    val renderFile: File,
    val renderFileName: String,
    val createdAtMillis: Long,
    val formattedTimestamp: String,
    val caption: String,
    val textLayerCount: Int,
    val strokeCount: Int,
)

data class CapturesPendingDelete(
    val snapId: String,
    val triggerToken: Long,
)

data class CapturesShareRequest(
    val filePath: String,
    val caption: String,
)

data class CapturesOpenStudioEvent(
    val draftId: String,
    val snapId: String,
)

enum class CapturesFilter {
    ALL,
    TEXT,
    SKETCH,
}

enum class CapturesViewMode {
    GRID,
    LIST,
}

enum class CapturesSnackbarEvent {
    OPEN_SNAP_FAILED,
    SHARE_FAILED,
    DELETE_FAILED,
}

data class CapturesUiState(
    val snaps: List<CaptureCardUiModel> = emptyList(),
    val isSnapsLoaded: Boolean = false,
    val pendingDelete: CapturesPendingDelete? = null,
    val openingSnapId: String? = null,
    val snackbarEvent: CapturesSnackbarEvent? = null,
    val pendingShareRequest: CapturesShareRequest? = null,
    val pendingOpenStudio: CapturesOpenStudioEvent? = null,
    val selectedFilter: CapturesFilter = CapturesFilter.ALL,
    val viewMode: CapturesViewMode = CapturesViewMode.GRID,
) {
    /** Snaps that are not pending deletion, before [selectedFilter] is applied. */
    private val nonDeletedSnaps: List<CaptureCardUiModel>
        get() {
            val pendingId = pendingDelete?.snapId ?: return snaps
            return snaps.filterNot { it.id == pendingId }
        }

    /** Count of saved snaps (excluding a pending delete) regardless of the active filter. */
    val totalVisibleCount: Int
        get() = nonDeletedSnaps.size

    val visibleSnaps: List<CaptureCardUiModel>
        get() =
            when (selectedFilter) {
                CapturesFilter.ALL -> nonDeletedSnaps
                CapturesFilter.TEXT -> nonDeletedSnaps.filter { it.textLayerCount > 0 }
                CapturesFilter.SKETCH -> nonDeletedSnaps.filter { it.strokeCount > 0 }
            }
}
