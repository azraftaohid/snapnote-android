package me.azraftaohid.snapnote.core.data.backup

import dagger.Binds
import dagger.Module
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import me.azraftaohid.snapnote.core.common.AppResult
import me.azraftaohid.snapnote.core.data.DataModule
import me.azraftaohid.snapnote.core.data.DefaultDraftRepository
import me.azraftaohid.snapnote.core.data.DefaultSettingsRepository
import me.azraftaohid.snapnote.core.data.DefaultSnapRepository
import me.azraftaohid.snapnote.core.data.DraftRepository
import me.azraftaohid.snapnote.core.data.SettingsRepository
import me.azraftaohid.snapnote.core.data.SnapRepository
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FakeBackupRepository
    @Inject
    constructor() : BackupRepository {
        private val _operation = MutableStateFlow<BackupOperation>(BackupOperation.Idle)
        override val operation: StateFlow<BackupOperation> = _operation.asStateFlow()

        private val _outcome = MutableStateFlow<BackupOutcome?>(null)
        override val outcome: StateFlow<BackupOutcome?> = _outcome.asStateFlow()

        val exportCalls = mutableListOf<Pair<BackupScope, String>>()
        val inspectCalls = mutableListOf<String>()
        val confirmImportCalls = mutableListOf<ImportOptions>()
        var cancelPendingCalls: Int = 0
        var acknowledgeOutcomeCalls: Int = 0
        var throwCancellationOnExport: Boolean = false

        fun reset() {
            _operation.value = BackupOperation.Idle
            _outcome.value = null
            exportCalls.clear()
            inspectCalls.clear()
            confirmImportCalls.clear()
            cancelPendingCalls = 0
            acknowledgeOutcomeCalls = 0
            throwCancellationOnExport = false
        }

        fun setOperation(op: BackupOperation) {
            _operation.value = op
        }

        fun setOutcome(outcome: BackupOutcome?) {
            _outcome.value = outcome
        }

        override fun suggestedFileName(scope: BackupScope): String =
            when (scope) {
                BackupScope.CONFIG -> "snapnote-config-20260101-1200.zip"
                BackupScope.FULL -> "snapnote-full-20260101-1200.zip"
            }

        override suspend fun export(
            scope: BackupScope,
            uri: String,
        ): AppResult<ExportResult> {
            exportCalls += scope to uri
            if (throwCancellationOnExport) {
                throw CancellationException("Export cancelled")
            }
            val result = ExportResult(scope = scope, snapCount = 0, uri = uri)
            _outcome.value = BackupOutcome.Exported(result)
            return AppResult.Success(result)
        }

        override suspend fun inspect(uri: String): AppResult<ImportPreview> {
            inspectCalls += uri
            val preview =
                ImportPreview(
                    scope = BackupScope.CONFIG,
                    snapCount = 0,
                    duplicateCount = 0,
                    existingSnapCount = 0,
                    hasSettings = true,
                )
            _operation.value = BackupOperation.AwaitingConfirm(preview)
            return AppResult.Success(preview)
        }

        override suspend fun confirmImport(options: ImportOptions): AppResult<ImportResult> {
            confirmImportCalls += options
            val result = ImportResult.Success(importedSnaps = 0, skippedSnaps = 0, settingsRestored = options.restoreSettings)
            _operation.value = BackupOperation.Idle
            _outcome.value = BackupOutcome.Imported(result)
            return AppResult.Success(result)
        }

        override fun cancelPendingImport() {
            cancelPendingCalls += 1
            if (_operation.value is BackupOperation.AwaitingConfirm) {
                _operation.value = BackupOperation.Idle
            }
        }

        override fun acknowledgeOutcome() {
            acknowledgeOutcomeCalls += 1
            _outcome.value = null
        }
    }

@Module
@TestInstallIn(
    components = [SingletonComponent::class],
    replaces = [DataModule::class],
)
abstract class TestDataModule {
    @Binds
    @Singleton
    abstract fun bindSettingsRepository(impl: DefaultSettingsRepository): SettingsRepository

    @Binds
    @Singleton
    abstract fun bindSnapRepository(impl: DefaultSnapRepository): SnapRepository

    @Binds
    @Singleton
    abstract fun bindDraftRepository(impl: DefaultDraftRepository): DraftRepository

    @Binds
    @Singleton
    abstract fun bindDocumentStreamProvider(impl: ContentResolverDocumentStreamProvider): DocumentStreamProvider

    @Binds
    @Singleton
    abstract fun bindBackupRepository(impl: FakeBackupRepository): BackupRepository
}
