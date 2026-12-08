package me.azraftaohid.snapnote.core.data.backup

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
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
import me.azraftaohid.snapnote.core.data.SnapStorageLock
import me.azraftaohid.snapnote.core.data.toDomain
import me.azraftaohid.snapnote.core.database.SnapDao
import me.azraftaohid.snapnote.core.media.BoundedBitmapDecoder
import me.azraftaohid.snapnote.core.model.SettingsPatch
import me.azraftaohid.snapnote.core.storage.SnapFileStore
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DefaultBackupRepository
    @Inject
    constructor(
        private val settingsRepository: SettingsRepository,
        private val snapDao: SnapDao,
        private val fileStore: SnapFileStore,
        private val bitmapDecoder: BoundedBitmapDecoder,
        private val storageLock: SnapStorageLock,
        private val documentStreamProvider: DocumentStreamProvider,
        private val archiveWriter: BackupArchiveWriter,
        private val archiveReader: BackupArchiveReader,
        private val clock: Clock,
        @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) : BackupRepository {
        private data class PendingImportSession(
            val uri: String,
            val preview: ImportPreview,
            val settingsPatch: SettingsPatch,
            val validatedSnaps: List<ValidatedImportSnap>,
            val stagingDir: File?,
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
                discardPendingSession()
                _operation.value = BackupOperation.Exporting
                val result =
                    runAppCatching {
                        withContext(ioDispatcher) {
                            try {
                                when (scope) {
                                    BackupScope.CONFIG -> exportConfigInternal(uri)
                                    BackupScope.FULL -> exportFullInternal(uri)
                                }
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
                discardPendingSession()
                _operation.value = BackupOperation.Inspecting
                val result =
                    runAppCatching {
                        withContext(ioDispatcher) {
                            inspectInternal(uri)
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
            val session = pendingSession
            try {
                if (session == null) {
                    val error = BackupError.InvalidData("No pending import session")
                    _outcome.value = BackupOutcome.Failed(BackupOperationKind.IMPORT, error)
                    return AppResult.Error(BackupException(error))
                }
                _operation.value = BackupOperation.Importing
                val result =
                    runAppCatching {
                        when (session.preview.scope) {
                            BackupScope.CONFIG -> applyConfigImport(session, options)
                            BackupScope.FULL -> applyFullImport(session, options)
                        }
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
                session?.stagingDir?.let { runCatching { fileStore.deleteImportStagingDir(it) } }
                _operation.value = BackupOperation.Idle
                operationMutex.unlock()
            }
        }

        override fun cancelPendingImport() {
            if (operationMutex.tryLock()) {
                try {
                    discardPendingSession()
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

        private suspend fun exportConfigInternal(uri: String): ExportResult {
            val patch = readSettingsSnapshotOrThrow()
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
            return ExportResult(
                scope = BackupScope.CONFIG,
                snapCount = 0,
                uri = uri,
            )
        }

        private suspend fun exportFullInternal(uri: String): ExportResult =
            storageLock.withLock {
                val activeSnaps = snapDao.getActiveSnapsWithAnnotations().map { it.toDomain() }
                val patch = readSettingsSnapshotOrThrow()

                // Streaming first pass over source files computes SHA-256 and byte counts so
                // snaps.json can precede images/*.jpg in canonical archive order and missing files fail fast.
                val snapDtos = ArrayList<BackupSnapDto>(activeSnaps.size)
                val imageSources = ArrayList<BackupImageSource>(activeSnaps.size * 2)

                for (snap in activeSnaps) {
                    val baseFile = fileStore.resolveSnapFile(snap.baseFile)
                    val renderFile = fileStore.resolveSnapFile(snap.renderFile)
                    if (!baseFile.isFile || !baseFile.canRead()) {
                        throw IOException("Missing or unreadable base image for snap ${snap.id}: ${snap.baseFile}")
                    }
                    if (!renderFile.isFile || !renderFile.canRead()) {
                        throw IOException("Missing or unreadable render image for snap ${snap.id}: ${snap.renderFile}")
                    }

                    val baseDigest = computeFileSha256AndSize(baseFile)
                    val renderDigest = computeFileSha256AndSize(renderFile)
                    val baseEntry = "${BackupArchiveReader.IMAGES_DIR_PREFIX}${UUID.randomUUID()}.jpg"
                    val renderEntry = "${BackupArchiveReader.IMAGES_DIR_PREFIX}${UUID.randomUUID()}.jpg"

                    snapDtos +=
                        snap.toBackupDto(
                            baseRef = BackupImageRefDto(baseEntry, baseDigest.sha256Hex, baseDigest.bytes),
                            renderRef = BackupImageRefDto(renderEntry, renderDigest.sha256Hex, renderDigest.bytes),
                        )
                    imageSources += BackupImageSource(baseEntry, baseFile)
                    imageSources += BackupImageSource(renderEntry, renderFile)
                }

                val manifest =
                    BackupManifestDto(
                        formatVersion = BACKUP_FORMAT_VERSION,
                        scope = BackupScope.FULL,
                        appVersionName = BuildConfig.VERSION_NAME,
                        createdAtMillis = clock.nowMillis(),
                        snapCount = activeSnaps.size,
                    )
                val outputStream = documentStreamProvider.openOutput(uri)
                archiveWriter.writeFullArchive(
                    outputStream = outputStream,
                    manifest = manifest,
                    settings = patch.toDto(),
                    snaps = snapDtos,
                    images = imageSources,
                )
                ExportResult(
                    scope = BackupScope.FULL,
                    snapCount = activeSnaps.size,
                    uri = uri,
                )
            }

        private suspend fun inspectInternal(uri: String): PendingImportSession {
            val availableSpaceAtStart = fileStore.usableSpaceBytes()
            var stagingDir: File? = null
            val stagedImages = LinkedHashMap<String, StagedImageInfo>()
            var totalStagedBytes = 0L

            try {
                val parsed =
                    documentStreamProvider.openInput(uri).use { input ->
                        archiveReader.read(input) { entryName, imageStream ->
                            val dir = stagingDir ?: fileStore.createImportStagingDir().also { stagingDir = it }
                            var digestResult: FileDigestResult? = null
                            val stagedName =
                                fileStore.writeStagedFile(dir) { out ->
                                    digestResult =
                                        copyAndDigestStream(imageStream, out) { copied ->
                                            totalStagedBytes += copied
                                            if (totalStagedBytes > availableSpaceAtStart) {
                                                throw BackupException(
                                                    BackupError.LimitExceeded("Insufficient storage space for backup import"),
                                                )
                                            }
                                        }
                                }
                            val result = checkNotNull(digestResult)
                            stagedImages[entryName] =
                                StagedImageInfo(
                                    stagedFileName = stagedName,
                                    sha256Hex = result.sha256Hex,
                                    bytes = result.bytes,
                                )
                        }
                    }

                if (parsed.manifest.scope == BackupScope.CONFIG) {
                    val preview =
                        ImportPreview(
                            scope = BackupScope.CONFIG,
                            snapCount = 0,
                            duplicateCount = 0,
                            existingSnapCount = 0,
                            hasSettings = true,
                        )
                    return PendingImportSession(
                        uri = uri,
                        preview = preview,
                        settingsPatch = parsed.settingsPatch,
                        validatedSnaps = emptyList(),
                        stagingDir = null,
                    )
                }

                val validatedSnaps =
                    validateFullBackupSnaps(
                        snaps = parsed.snaps,
                        stagedImages = stagedImages,
                        stagingDir = stagingDir,
                        bitmapDecoder = bitmapDecoder,
                    )

                val (duplicateCount, existingSnapCount) =
                    storageLock.withLock {
                        val existingActiveIds = snapDao.getActiveSnapIds().toSet()
                        val duplicates = validatedSnaps.count { it.id in existingActiveIds }
                        duplicates to existingActiveIds.size
                    }

                val preview =
                    ImportPreview(
                        scope = BackupScope.FULL,
                        snapCount = validatedSnaps.size,
                        duplicateCount = duplicateCount,
                        existingSnapCount = existingSnapCount,
                        hasSettings = true,
                    )
                return PendingImportSession(
                    uri = uri,
                    preview = preview,
                    settingsPatch = parsed.settingsPatch,
                    validatedSnaps = validatedSnaps,
                    stagingDir = stagingDir,
                )
            } catch (t: Throwable) {
                stagingDir?.let { runCatching { fileStore.deleteImportStagingDir(it) } }
                throw t
            }
        }

        private suspend fun applyConfigImport(
            session: PendingImportSession,
            options: ImportOptions,
        ): ImportResult {
            val settingsRestored =
                if (options.restoreSettings) {
                    when (val applyResult = settingsRepository.applyPatch(session.settingsPatch)) {
                        is AppResult.Success -> true
                        is AppResult.Error -> throw applyResult.cause
                    }
                } else {
                    false
                }
            return ImportResult.Success(
                importedSnaps = 0,
                skippedSnaps = 0,
                settingsRestored = settingsRestored,
            )
        }

        private suspend fun applyFullImport(
            session: PendingImportSession,
            options: ImportOptions,
        ): ImportResult =
            withContext(ioDispatcher) {
                storageLock.withLock {
                    // Run the entire critical section non-cancellably so a cancellation during or
                    // right after the Room transaction cannot trigger file rollback after commit.
                    withContext(NonCancellable) {
                        // Finalize pending deletes first so soft-deleted snaps with matching IDs can be restored.
                        val pendingDeletes = snapDao.getPendingDeleteSnaps()
                        for (entity in pendingDeletes) {
                            snapDao.deleteSnapById(entity.id)
                            fileStore.deleteSnapFile(entity.renderFile)
                            fileStore.deleteSnapFile(entity.baseFile)
                        }

                        val toImport: List<ValidatedImportSnap>
                        val skippedCount: Int
                        when (options.mode) {
                            ImportMode.MERGE -> {
                                val existingIds = snapDao.getAllSnapIds().toSet()
                                toImport = session.validatedSnaps.filter { it.id !in existingIds }
                                skippedCount = session.validatedSnaps.size - toImport.size
                            }

                            ImportMode.REPLACE_ALL -> {
                                toImport = session.validatedSnaps
                                skippedCount = 0
                            }
                        }

                        val movedFiles = mutableListOf<String>()
                        val oldFilesToDelete: List<String> =
                            try {
                                val rows =
                                    if (toImport.isEmpty()) {
                                        emptyList()
                                    } else {
                                        val dir =
                                            requireNotNull(session.stagingDir) {
                                                "Missing staging directory for non-empty FULL import"
                                            }
                                        moveStagedSnapsAndBuildRows(toImport, dir, fileStore, movedFiles)
                                    }

                                when (options.mode) {
                                    ImportMode.MERGE -> {
                                        snapDao.insertImportedSnaps(rows)
                                        emptyList()
                                    }

                                    ImportMode.REPLACE_ALL -> {
                                        snapDao.replaceAllSnaps(rows)
                                    }
                                }
                            } catch (t: Throwable) {
                                movedFiles.forEach { fileName ->
                                    runCatching { fileStore.deleteSnapFile(fileName) }
                                }
                                throw t
                            }

                        oldFilesToDelete.forEach { oldFile ->
                            runCatching { fileStore.deleteSnapFile(oldFile) }
                        }

                        if (options.restoreSettings) {
                            when (settingsRepository.applyPatch(session.settingsPatch)) {
                                is AppResult.Success ->
                                    ImportResult.Success(
                                        importedSnaps = toImport.size,
                                        skippedSnaps = skippedCount,
                                        settingsRestored = true,
                                    )

                                is AppResult.Error ->
                                    ImportResult.PartialSettingsFailed(
                                        importedSnaps = toImport.size,
                                        skippedSnaps = skippedCount,
                                    )
                            }
                        } else {
                            ImportResult.Success(
                                importedSnaps = toImport.size,
                                skippedSnaps = skippedCount,
                                settingsRestored = false,
                            )
                        }
                    }
                }
            }

        private suspend fun readSettingsSnapshotOrThrow(): SettingsPatch =
            when (val snapshot = settingsRepository.snapshotAsPatch()) {
                is AppResult.Success -> snapshot.value
                is AppResult.Error -> throw snapshot.cause
            }

        private fun discardPendingSession() {
            val previous = pendingSession
            pendingSession = null
            previous?.stagingDir?.let { runCatching { fileStore.deleteImportStagingDir(it) } }
        }

        private fun Throwable.toBackupException(): BackupException =
            when (this) {
                is BackupException -> this
                else -> BackupException(BackupError.Io(this), cause = this)
            }
    }
