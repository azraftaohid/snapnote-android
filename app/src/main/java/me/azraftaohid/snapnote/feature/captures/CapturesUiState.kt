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
) {
    val visibleSnaps: List<CaptureCardUiModel>
        get() {
            val pendingId = pendingDelete?.snapId ?: return snaps
            return snaps.filterNot { it.id == pendingId }
        }
}
