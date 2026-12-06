package me.azraftaohid.snapnote.feature.settings

import me.azraftaohid.snapnote.core.model.SnapNoteSettings

enum class SettingsSnackbarEvent {
    SETTINGS_RESTORED,
    SNAPS_CLEARED,
    UPDATE_FAILED,
}

data class SettingsUiState(
    val settings: SnapNoteSettings = SnapNoteSettings(),
    val isClearingSnaps: Boolean = false,
    val snackbarEvent: SettingsSnackbarEvent? = null,
    val writeFailureCount: Int = 0,
)
