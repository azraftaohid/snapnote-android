package me.azraftaohid.snapnote.core.data.backup

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import me.azraftaohid.snapnote.core.common.AppResult
import me.azraftaohid.snapnote.core.common.Clock
import me.azraftaohid.snapnote.core.data.SettingsRepository
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.CameraAspectRatio
import me.azraftaohid.snapnote.core.model.PostCaptureBehavior
import me.azraftaohid.snapnote.core.model.SettingsPatch
import me.azraftaohid.snapnote.core.model.SnapNoteSettings
import me.azraftaohid.snapnote.core.model.TextBgStyle
import me.azraftaohid.snapnote.core.model.TextFontOption
import me.azraftaohid.snapnote.core.model.toPatch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultBackupRepositoryTest {
    private val fixedClock =
        object : Clock {
            override fun nowMillis(): Long = 1_700_000_000_000L
        }

    @Test
    fun exportSuccess_writesArchiveSetsOutcomeAndRoundTripsViaInspectAndConfirm() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val settingsRepo =
                FakeBackupSettingsRepository(
                    initial =
                        SnapNoteSettings(
                            postCaptureBehavior = PostCaptureBehavior.FREEHAND_SKETCH,
                            defaultTextSizeSp = 36f,
                            hapticFeedback = false,
                        ),
                )
            val streamProvider = FakeDocumentStreamProvider()
            val repo = createRepository(settingsRepo, streamProvider, dispatcher)

            val uri = "content://test/config.zip"
            val exportResult = repo.export(BackupScope.CONFIG, uri)
            assertTrue(exportResult is AppResult.Success)
            val exported = (exportResult as AppResult.Success).value
            assertEquals(BackupScope.CONFIG, exported.scope)
            assertEquals(0, exported.snapCount)
            assertEquals(uri, exported.uri)
            assertEquals(BackupOperation.Idle, repo.operation.value)
            assertEquals(BackupOutcome.Exported(exported), repo.outcome.value)
            assertTrue(streamProvider.deletedUris.isEmpty())

            repo.acknowledgeOutcome()
            assertNull(repo.outcome.value)

            // Reset settings, then inspect & confirmImport
            settingsRepo.resetToDefaults()
            val inspectResult = repo.inspect(uri)
            assertTrue(inspectResult is AppResult.Success)
            val preview = (inspectResult as AppResult.Success).value
            assertEquals(
                ImportPreview(
                    scope = BackupScope.CONFIG,
                    snapCount = 0,
                    duplicateCount = 0,
                    existingSnapCount = 0,
                    hasSettings = true,
                ),
                preview,
            )
            assertEquals(BackupOperation.AwaitingConfirm(preview), repo.operation.value)
            assertNull("Successful inspect must not set outcome", repo.outcome.value)

            val importResult = repo.confirmImport(ImportOptions(restoreSettings = true))
            assertTrue(importResult is AppResult.Success)
            assertEquals(
                ImportResult.Success(importedSnaps = 0, skippedSnaps = 0, settingsRestored = true),
                (importResult as AppResult.Success).value,
            )
            assertEquals(BackupOperation.Idle, repo.operation.value)
            assertEquals(
                BackupOutcome.Imported(ImportResult.Success(0, 0, true)),
                repo.outcome.value,
            )
            assertEquals(PostCaptureBehavior.FREEHAND_SKETCH, settingsRepo.current.postCaptureBehavior)
            assertEquals(36f, settingsRepo.current.defaultTextSizeSp, 0.001f)
            assertEquals(false, settingsRepo.current.hapticFeedback)
        }

    @Test
    fun exportMidWriteFailure_returnsErrorDeletesDocumentAndResetsToIdle() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val settingsRepo = FakeBackupSettingsRepository()
            val streamProvider = FakeDocumentStreamProvider(failWriteMidway = true)
            val repo = createRepository(settingsRepo, streamProvider, dispatcher)

            val uri = "content://test/partial.zip"
            val result = repo.export(BackupScope.CONFIG, uri)

            assertTrue(result is AppResult.Error)
            val error = ((result as AppResult.Error).cause as BackupException).error
            assertTrue("Expected Io error, got $error", error is BackupError.Io)
            assertEquals(listOf(uri), streamProvider.deletedUris)
            assertEquals(BackupOperation.Idle, repo.operation.value)
            val outcome = repo.outcome.value
            assertTrue(outcome is BackupOutcome.Failed)
            assertEquals(BackupOperationKind.EXPORT, (outcome as BackupOutcome.Failed).operation)
            assertTrue(outcome.error is BackupError.Io)
        }

    @Test
    fun concurrentOperation_returnsBusyWithoutDisturbingInFlightOperation() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val gate = CompletableDeferred<Unit>()
            val settingsRepo = FakeBackupSettingsRepository(snapshotGate = gate)
            val streamProvider = FakeDocumentStreamProvider()
            val repo = createRepository(settingsRepo, streamProvider, dispatcher)

            val firstOp = async { repo.export(BackupScope.CONFIG, "content://test/first.zip") }
            runCurrent()
            assertEquals(BackupOperation.Exporting, repo.operation.value)

            val secondResult = repo.inspect("content://test/other.zip")
            assertTrue(secondResult is AppResult.Error)
            val busyError = ((secondResult as AppResult.Error).cause as BackupException).error
            assertEquals(BackupError.Busy, busyError)
            assertEquals(BackupOperation.Exporting, repo.operation.value)

            gate.complete(Unit)
            advanceUntilIdle()

            assertTrue(firstOp.await() is AppResult.Success)
            assertEquals(BackupOperation.Idle, repo.operation.value)
        }

    @Test
    fun cancelPendingImport_resetsStateToIdleAndClearsSession() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val settingsRepo = FakeBackupSettingsRepository()
            val streamProvider = FakeDocumentStreamProvider()
            val repo = createRepository(settingsRepo, streamProvider, dispatcher)

            val uri = "content://test/config.zip"
            assertTrue(repo.export(BackupScope.CONFIG, uri) is AppResult.Success)
            repo.acknowledgeOutcome()

            assertTrue(repo.inspect(uri) is AppResult.Success)
            assertTrue(repo.operation.value is BackupOperation.AwaitingConfirm)

            repo.cancelPendingImport()
            assertEquals(BackupOperation.Idle, repo.operation.value)

            // Confirming after cancel fails because pending session was discarded
            val confirmAfterCancel = repo.confirmImport()
            assertTrue(confirmAfterCancel is AppResult.Error)
            assertEquals(BackupOperation.Idle, repo.operation.value)
        }

    @Test
    fun outcome_isSetOnFailureAndClearedByAcknowledgeOutcome() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val settingsRepo = FakeBackupSettingsRepository()
            val streamProvider = FakeDocumentStreamProvider()
            streamProvider.files["content://test/bad.zip"] = "not a zip".toByteArray()
            val repo = createRepository(settingsRepo, streamProvider, dispatcher)

            val result = repo.inspect("content://test/bad.zip")
            assertTrue(result is AppResult.Error)
            assertEquals(BackupOperation.Idle, repo.operation.value)
            assertEquals(
                BackupOutcome.Failed(BackupOperationKind.INSPECT, BackupError.NotABackup),
                repo.outcome.value,
            )

            repo.acknowledgeOutcome()
            assertNull(repo.outcome.value)
        }

    @Test
    fun cancellationException_propagatesAndResetsState() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val settingsRepo = FakeBackupSettingsRepository(throwCancellationOnSnapshot = true)
            val streamProvider = FakeDocumentStreamProvider()
            val repo = createRepository(settingsRepo, streamProvider, dispatcher)

            val uri = "content://test/cancelled.zip"
            try {
                repo.export(BackupScope.CONFIG, uri)
                fail("Expected CancellationException to propagate")
            } catch (_: CancellationException) {
                // Expected
            }

            assertEquals(BackupOperation.Idle, repo.operation.value)
            assertEquals(listOf(uri), streamProvider.deletedUris)
        }

    @Test
    fun suggestedFileName_matchesExpectedPatternForBothScopes() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val repo = createRepository(FakeBackupSettingsRepository(), FakeDocumentStreamProvider(), dispatcher)

            val configName = repo.suggestedFileName(BackupScope.CONFIG)
            val fullName = repo.suggestedFileName(BackupScope.FULL)

            assertTrue("Unexpected config filename: $configName", Regex("""^snapnote-config-\d{8}-\d{4}\.zip$""").matches(configName))
            assertTrue("Unexpected full filename: $fullName", Regex("""^snapnote-full-\d{8}-\d{4}\.zip$""").matches(fullName))
        }

    private fun createRepository(
        settingsRepo: FakeBackupSettingsRepository,
        streamProvider: FakeDocumentStreamProvider,
        dispatcher: kotlinx.coroutines.CoroutineDispatcher,
    ): DefaultBackupRepository =
        DefaultBackupRepository(
            settingsRepository = settingsRepo,
            documentStreamProvider = streamProvider,
            archiveWriter = BackupArchiveWriter(),
            archiveReader = BackupArchiveReader(),
            clock = fixedClock,
            ioDispatcher = dispatcher,
        )

    private class FakeDocumentStreamProvider(
        private val failWriteMidway: Boolean = false,
    ) : DocumentStreamProvider {
        val files = linkedMapOf<String, ByteArray>()
        val deletedUris = mutableListOf<String>()

        override fun openOutput(uri: String): OutputStream =
            object : ByteArrayOutputStream() {
                private var writes = 0

                override fun write(
                    b: ByteArray,
                    off: Int,
                    len: Int,
                ) {
                    writes++
                    if (failWriteMidway && writes >= 2) {
                        throw IOException("Simulated disk full mid-write")
                    }
                    super.write(b, off, len)
                }

                override fun close() {
                    super.close()
                    files[uri] = toByteArray()
                }
            }

        override fun openInput(uri: String): InputStream {
            val bytes = files[uri] ?: throw IOException("Not found: $uri")
            return ByteArrayInputStream(bytes)
        }

        override fun deleteDocument(uri: String): Boolean {
            deletedUris += uri
            return files.remove(uri) != null
        }
    }

    private class FakeBackupSettingsRepository(
        initial: SnapNoteSettings = SnapNoteSettings(),
        private val snapshotGate: CompletableDeferred<Unit>? = null,
        private val throwCancellationOnSnapshot: Boolean = false,
    ) : SettingsRepository {
        private val state = MutableStateFlow(initial)
        override val settings: Flow<SnapNoteSettings> = state.asStateFlow()
        val current: SnapNoteSettings
            get() = state.value

        override suspend fun updatePostCaptureBehavior(behavior: PostCaptureBehavior): AppResult<Unit> = AppResult.Success(Unit)

        override suspend fun updateAutoShowKeyboard(enabled: Boolean): AppResult<Unit> = AppResult.Success(Unit)

        override suspend fun updateDefaultTextBgStyle(style: TextBgStyle): AppResult<Unit> = AppResult.Success(Unit)

        override suspend fun updateDefaultTextFont(font: TextFontOption): AppResult<Unit> = AppResult.Success(Unit)

        override suspend fun updateDefaultTextSize(sizeSp: Float): AppResult<Unit> = AppResult.Success(Unit)

        override suspend fun updateDefaultTextColor(colorArgb: Int): AppResult<Unit> = AppResult.Success(Unit)

        override suspend fun updateDefaultBrushType(type: BrushType): AppResult<Unit> = AppResult.Success(Unit)

        override suspend fun updateDefaultBrushColor(colorArgb: Int): AppResult<Unit> = AppResult.Success(Unit)

        override suspend fun updateDefaultBrushWidth(widthDp: Float): AppResult<Unit> = AppResult.Success(Unit)

        override suspend fun updateCameraAspectRatio(ratio: CameraAspectRatio): AppResult<Unit> = AppResult.Success(Unit)

        override suspend fun updateAutoStampTimestamp(enabled: Boolean): AppResult<Unit> = AppResult.Success(Unit)

        override suspend fun updateShowCompositionGrid(enabled: Boolean): AppResult<Unit> = AppResult.Success(Unit)

        override suspend fun updateHapticFeedback(enabled: Boolean): AppResult<Unit> = AppResult.Success(Unit)

        override suspend fun updateShowWorkflowHints(enabled: Boolean): AppResult<Unit> = AppResult.Success(Unit)

        override suspend fun resetToDefaults(): AppResult<Unit> {
            state.value = SnapNoteSettings()
            return AppResult.Success(Unit)
        }

        override suspend fun applyPatch(patch: SettingsPatch): AppResult<Unit> {
            val cur = state.value
            state.value =
                cur.copy(
                    postCaptureBehavior = patch.postCaptureBehavior ?: cur.postCaptureBehavior,
                    autoShowKeyboardInTextMode = patch.autoShowKeyboardInTextMode ?: cur.autoShowKeyboardInTextMode,
                    defaultTextBgStyle = patch.defaultTextBgStyle ?: cur.defaultTextBgStyle,
                    defaultTextFont = patch.defaultTextFont ?: cur.defaultTextFont,
                    defaultTextSizeSp = patch.defaultTextSizeSp ?: cur.defaultTextSizeSp,
                    defaultTextColorArgb = patch.defaultTextColorArgb ?: cur.defaultTextColorArgb,
                    defaultBrushType = patch.defaultBrushType ?: cur.defaultBrushType,
                    defaultBrushColorArgb = patch.defaultBrushColorArgb ?: cur.defaultBrushColorArgb,
                    defaultBrushWidthDp = patch.defaultBrushWidthDp ?: cur.defaultBrushWidthDp,
                    cameraAspectRatio = patch.cameraAspectRatio ?: cur.cameraAspectRatio,
                    autoStampTimestamp = patch.autoStampTimestamp ?: cur.autoStampTimestamp,
                    showCompositionGrid = patch.showCompositionGrid ?: cur.showCompositionGrid,
                    hapticFeedback = patch.hapticFeedback ?: cur.hapticFeedback,
                    showWorkflowHints = patch.showWorkflowHints ?: cur.showWorkflowHints,
                )
            return AppResult.Success(Unit)
        }

        override suspend fun snapshotAsPatch(): AppResult<SettingsPatch> {
            snapshotGate?.await()
            if (throwCancellationOnSnapshot) {
                throw CancellationException("Snapshot cancelled")
            }
            return AppResult.Success(state.value.toPatch())
        }
    }
}
