package me.azraftaohid.snapnote.core.data.backup

sealed interface BackupError {
    data object NotABackup : BackupError

    data class UnsupportedVersion(
        val found: Int,
    ) : BackupError

    data object UnsupportedScope : BackupError

    data class InvalidData(
        val reason: String,
    ) : BackupError

    data class LimitExceeded(
        val reason: String,
    ) : BackupError

    data class Io(
        val cause: Throwable,
    ) : BackupError

    data object Busy : BackupError
}

class BackupException(
    val error: BackupError,
    message: String? = error.defaultMessage(),
    cause: Throwable? = (error as? BackupError.Io)?.cause,
) : Exception(message, cause)

private fun BackupError.defaultMessage(): String =
    when (this) {
        BackupError.NotABackup -> "File is not a valid SnapNote backup archive"
        is BackupError.UnsupportedVersion -> "Unsupported backup format version: $found"
        BackupError.UnsupportedScope -> "This backup scope is not supported yet"
        is BackupError.InvalidData -> "Invalid backup data: $reason"
        is BackupError.LimitExceeded -> "Backup size or entry limit exceeded: $reason"
        is BackupError.Io -> cause.message ?: "Backup I/O error"
        BackupError.Busy -> "Another backup operation is already in progress"
    }
