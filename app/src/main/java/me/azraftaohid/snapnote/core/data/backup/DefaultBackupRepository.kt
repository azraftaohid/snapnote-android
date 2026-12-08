package me.azraftaohid.snapnote.core.data.backup

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import me.azraftaohid.snapnote.BuildConfig
import me.azraftaohid.snapnote.core.common.AppResult
import me.azraftaohid.snapnote.core.common.Clock
import me.azraftaohid.snapnote.core.common.IoDispatcher
import me.azraftaohid.snapnote.core.common.runAppCatching
import me.azraftaohid.snapnote.core.data.SettingsRepository
import me.azraftaohid.snapnote.core.model.SettingsPatch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DefaultBackupRepository
    @Inject
    constructor(
        private val settingsRepository: SettingsRepository,
        private val documentStreamProvider: DocumentStreamProvider,
        private val archiveWriter: BackupArchiveWriter,
        private val archiveReader: BackupArchiveReader,
        private val clock: Clock,
        @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) : BackupRepository {
        private data class PendingImportSession(
            val uri: String,
            val preview: ImportPreview,
            val settingsPatch: SettingsPatch?,
        )

        private val operationMutex = Mutex()
        private var pendingSession: PendingImportSession? = null

        private val _operation = MutableStateFlow<BackupOperation>(BackupOperation.Idle)
        override val operation: StateFlow<BackupOperation> = _operation.asStateFlow()

        private val _outcome = MutableStateFlow<BackupOutcome?>(null)
        override val outcome: StateFlow<BackupOutcome?> = _outcome.asStateFlow()

        override fun suggestedFileName(scope: BackupScope): String {
            val prefix =
                when (scope) {
                    BackupScope.CONFIG -> "snapnote-config"
                    BackupScope.FULL -> "snapnote-full"
                }
            val formatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm", Locale.ROOT)
            val timestamp =
                Instant
                    .ofEpochMilli(clock.nowMillis())
                    .atZone(ZoneId.systemDefault())
                    .format(formatter)
            return "$prefix-$timestamp.zip"
        }

        override suspend fun export(
            scope: BackupScope,
            uri: String,
        ): AppResult<ExportResult> {
            if (!operationMutex.tryLock()) {
                return AppResult.Error(BackupException(BackupError.Busy))
            }
            try {
                pendingSession = null
                _operation.value = BackupOperation.Exporting
                val result =
                    runAppCatching {
                        withContext(ioDispatcher) {
                            try {
                                if (scope == BackupScope.FULL) {
                                    throw BackupException(BackupError.UnsupportedScope)
                                }
                                val patch =
                                    when (val snapshot = settingsRepository.snapshotAsPatch()) {
                                        is AppResult.Success -> snapshot.value
                                        is AppResult.Error -> throw snapshot.cause
                                    }
                                val manifest =
                                    BackupManifestDto(
                                        formatVersion = BACKUP_FORMAT_VERSION,
                                        scope = BackupScope.CONFIG,
                                        appVersionName = BuildConfig.VERSION_NAME,
                                        createdAtMillis = clock.nowMillis(),
                                        snapCount = 0,
                                    )
                                val outputStream = documentStreamProvider.openOutput(uri)
                                archiveWriter.writeConfigArchive(
                                    outputStream = outputStream,
                                    manifest = manifest,
                                    settings = patch.toDto(),
                                )
                                ExportResult(
                                    scope = BackupScope.CONFIG,
                                    snapCount = 0,
                                    uri = uri,
                                )
                            } catch (e: Throwable) {
                                documentStreamProvider.deleteDocument(uri)
                                throw e
                            }
                        }
                    }

                return when (result) {
                    is AppResult.Success -> {
                        _outcome.value = BackupOutcome.Exported(result.value)
                        result
                    }

                    is AppResult.Error -> {
                        val backupException = result.cause.toBackupException()
                        _outcome.value = BackupOutcome.Failed(BackupOperationKind.EXPORT, backupException.error)
                        AppResult.Error(backupException)
                    }
                }
            } finally {
                _operation.value = BackupOperation.Idle
                operationMutex.unlock()
            }
        }

        override suspend fun inspect(uri: String): AppResult<ImportPreview> {
            if (!operationMutex.tryLock()) {
                return AppResult.Error(BackupException(BackupError.Busy))
            }
            var nextOperation: BackupOperation = BackupOperation.Idle
            try {
                pendingSession = null
                _operation.value = BackupOperation.Inspecting
                val result =
                    runAppCatching {
                        withContext(ioDispatcher) {
                            val parsed =
                                documentStreamProvider.openInput(uri).use { input ->
                                    archiveReader.read(input)
                                }
                            val preview =
                                ImportPreview(
                                    scope = parsed.manifest.scope,
                                    snapCount = 0,
                                    duplicateCount = 0,
                                    existingSnapCount = 0,
                                    hasSettings = parsed.settingsPatch != null,
                                )
                            PendingImportSession(
                                uri = uri,
                                preview = preview,
                                settingsPatch = parsed.settingsPatch,
                            )
                        }
                    }

                return when (result) {
                    is AppResult.Success -> {
                        pendingSession = result.value
                        nextOperation = BackupOperation.AwaitingConfirm(result.value.preview)
                        AppResult.Success(result.value.preview)
                    }

                    is AppResult.Error -> {
                        val backupException = result.cause.toBackupException()
                        _outcome.value = BackupOutcome.Failed(BackupOperationKind.INSPECT, backupException.error)
                        AppResult.Error(backupException)
                    }
                }
            } finally {
                _operation.value = nextOperation
                operationMutex.unlock()
            }
        }

        override suspend fun confirmImport(options: ImportOptions): AppResult<ImportResult> {
            if (!operationMutex.tryLock()) {
                return AppResult.Error(BackupException(BackupError.Busy))
            }
            try {
                val session = pendingSession
                if (session == null) {
                    val error = BackupError.InvalidData("No pending import session")
                    _outcome.value = BackupOutcome.Failed(BackupOperationKind.IMPORT, error)
                    return AppResult.Error(BackupException(error))
                }
                _operation.value = BackupOperation.Importing
                val result =
                    runAppCatching {
                        val settingsRestored =
                            if (options.restoreSettings && session.settingsPatch != null) {
                                when (val applyResult = settingsRepository.applyPatch(session.settingsPatch)) {
                                    is AppResult.Success -> true
                                    is AppResult.Error -> throw applyResult.cause
                                }
                            } else {
                                false
                            }
                        ImportResult.Success(
                            importedSnaps = 0,
                            skippedSnaps = 0,
                            settingsRestored = settingsRestored,
                        )
                    }

                return when (result) {
                    is AppResult.Success -> {
                        _outcome.value = BackupOutcome.Imported(result.value)
                        result
                    }

                    is AppResult.Error -> {
                        val backupException = result.cause.toBackupException()
                        _outcome.value = BackupOutcome.Failed(BackupOperationKind.IMPORT, backupException.error)
                        AppResult.Error(backupException)
                    }
                }
            } finally {
                pendingSession = null
                _operation.value = BackupOperation.Idle
                operationMutex.unlock()
            }
        }

        override fun cancelPendingImport() {
            if (operationMutex.tryLock()) {
                try {
                    pendingSession = null
                    if (_operation.value is BackupOperation.AwaitingConfirm) {
                        _operation.value = BackupOperation.Idle
                    }
                } finally {
                    operationMutex.unlock()
                }
            }
        }

        override fun acknowledgeOutcome() {
            _outcome.value = null
        }

        private fun Throwable.toBackupException(): BackupException =
            when (this) {
                is BackupException -> this
                else -> BackupException(BackupError.Io(this), cause = this)
            }
    }
