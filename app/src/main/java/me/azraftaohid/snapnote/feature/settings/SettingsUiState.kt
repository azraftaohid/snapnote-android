package me.azraftaohid.snapnote.feature.settings

import me.azraftaohid.snapnote.core.data.backup.BackupOperation
import me.azraftaohid.snapnote.core.data.backup.ImportMode
import me.azraftaohid.snapnote.core.model.SnapNoteSettings

enum class SettingsSnackbarEvent {
    SETTINGS_RESTORED,
    SNAPS_CLEARED,
    UPDATE_FAILED,
}

enum class BackupErrorKind {
    NOT_A_BACKUP,
    UNSUPPORTED_VERSION,
    INVALID_DATA,
    LIMIT_EXCEEDED,
    BUSY,
    LAUNCH_FAILED,
    GENERIC,
}

sealed interface BackupMessage {
    data object ExportedSettings : BackupMessage

    data class ExportedFull(
        val snapCount: Int,
    ) : BackupMessage

    data object ExportedFullEmpty : BackupMessage

    data class ImportedSnaps(
        val importedCount: Int,
        val skippedCount: Int,
    ) : BackupMessage

    data class AllSnapsAlreadyPresent(
        val skippedCount: Int,
    ) : BackupMessage

    data object SettingsRestored : BackupMessage

    data class PartialSettingsFailed(
        val importedCount: Int,
        val skippedCount: Int,
    ) : BackupMessage

    data class Error(
        val kind: BackupErrorKind,
    ) : BackupMessage
}

data class SettingsUiState(
    val settings: SnapNoteSettings = SnapNoteSettings(),
    val isClearingSnaps: Boolean = false,
    val snackbarEvent: SettingsSnackbarEvent? = null,
    val writeFailureCount: Int = 0,
    val backupOperation: BackupOperation = BackupOperation.Idle,
    val importMode: ImportMode = ImportMode.MERGE,
    val restoreSettings: Boolean = true,
    val showReplaceAllConfirm: Boolean = false,
    val isSubmittingImport: Boolean = false,
    val backupMessage: BackupMessage? = null,
) {
    val isBackupBusy: Boolean
        get() = backupOperation !is BackupOperation.Idle && backupOperation !is BackupOperation.AwaitingConfirm
}
