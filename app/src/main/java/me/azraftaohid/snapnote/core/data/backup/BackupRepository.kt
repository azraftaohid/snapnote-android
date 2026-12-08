package me.azraftaohid.snapnote.core.data.backup

import kotlinx.coroutines.flow.StateFlow
import me.azraftaohid.snapnote.core.common.AppResult

enum class ImportMode {
    MERGE,
    REPLACE_ALL,
}

data class ImportOptions(
    val mode: ImportMode = ImportMode.MERGE,
    val restoreSettings: Boolean = true,
)

data class ExportResult(
    val scope: BackupScope,
    val snapCount: Int,
    val uri: String,
)

data class ImportPreview(
    val scope: BackupScope,
    val snapCount: Int,
    val duplicateCount: Int,
    val existingSnapCount: Int,
    val hasSettings: Boolean,
)

sealed interface ImportResult {
    data class Success(
        val importedSnaps: Int,
        val skippedSnaps: Int,
        val settingsRestored: Boolean,
    ) : ImportResult

    data class PartialSettingsFailed(
        val importedSnaps: Int,
        val skippedSnaps: Int,
    ) : ImportResult
}

sealed interface BackupOperation {
    data object Idle : BackupOperation

    data object Exporting : BackupOperation

    data object Inspecting : BackupOperation

    data class AwaitingConfirm(
        val preview: ImportPreview,
    ) : BackupOperation

    data object Importing : BackupOperation
}

enum class BackupOperationKind {
    EXPORT,
    INSPECT,
    IMPORT,
}

sealed interface BackupOutcome {
    data class Exported(
        val result: ExportResult,
    ) : BackupOutcome

    data class Imported(
        val result: ImportResult,
    ) : BackupOutcome

    data class Failed(
        val operation: BackupOperationKind,
        val error: BackupError,
    ) : BackupOutcome
}

interface BackupRepository {
    val operation: StateFlow<BackupOperation>
    val outcome: StateFlow<BackupOutcome?>

    fun suggestedFileName(scope: BackupScope): String

    suspend fun export(
        scope: BackupScope,
        uri: String,
    ): AppResult<ExportResult>

    suspend fun inspect(uri: String): AppResult<ImportPreview>

    suspend fun confirmImport(options: ImportOptions = ImportOptions()): AppResult<ImportResult>

    fun cancelPendingImport()

    fun acknowledgeOutcome()
}
