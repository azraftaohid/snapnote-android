package me.azraftaohid.snapnote.feature.settings

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import me.azraftaohid.snapnote.core.common.AppResult
import me.azraftaohid.snapnote.core.data.SettingsRepository
import me.azraftaohid.snapnote.core.data.SnapRepository
import me.azraftaohid.snapnote.core.data.backup.BackupError
import me.azraftaohid.snapnote.core.data.backup.BackupOperation
import me.azraftaohid.snapnote.core.data.backup.BackupOperationKind
import me.azraftaohid.snapnote.core.data.backup.BackupOutcome
import me.azraftaohid.snapnote.core.data.backup.BackupScope
import me.azraftaohid.snapnote.core.data.backup.ExportResult
import me.azraftaohid.snapnote.core.data.backup.FakeBackupRepository
import me.azraftaohid.snapnote.core.data.backup.ImportMode
import me.azraftaohid.snapnote.core.data.backup.ImportOptions
import me.azraftaohid.snapnote.core.data.backup.ImportPreview
import me.azraftaohid.snapnote.core.data.backup.ImportResult
import me.azraftaohid.snapnote.core.model.AnnotationDoc
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.CameraAspectRatio
import me.azraftaohid.snapnote.core.model.PostCaptureBehavior
import me.azraftaohid.snapnote.core.model.SettingsPatch
import me.azraftaohid.snapnote.core.model.Snap
import me.azraftaohid.snapnote.core.model.SnapNoteSettings
import me.azraftaohid.snapnote.core.model.TextBgStyle
import me.azraftaohid.snapnote.core.model.TextFontOption
import me.azraftaohid.snapnote.core.model.toPatch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.io.OutputStream

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    private val testDispatcher = StandardTestDispatcher()
    private lateinit var appScope: CoroutineScope
    private lateinit var fakeSettingsRepo: FakeSettingsRepository
    private lateinit var fakeSnapRepo: FakeSnapRepository
    private lateinit var fakeBackupRepo: FakeBackupRepository
    private lateinit var viewModel: SettingsViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        appScope = CoroutineScope(SupervisorJob() + testDispatcher)
        fakeSettingsRepo = FakeSettingsRepository()
        fakeSnapRepo = FakeSnapRepository()
        fakeBackupRepo = FakeBackupRepository()
        viewModel =
            SettingsViewModel(
                settingsRepository = fakeSettingsRepo,
                snapRepository = fakeSnapRepo,
                backupRepository = fakeBackupRepo,
                appScope = appScope,
                ioDispatcher = testDispatcher,
            )
    }

    @After
    fun tearDown() {
        appScope.cancel()
        Dispatchers.resetMain()
    }

    @Test
    fun intents_updateAllSettingsInRepository() =
        runTest(testDispatcher) {
            val collectJob = launch { viewModel.uiState.collect() }

            viewModel.onSelectPostCaptureBehavior(PostCaptureBehavior.FREEHAND_SKETCH)
            viewModel.onToggleAutoKeyboard(false)
            viewModel.onSelectDefaultTextBg(TextBgStyle.SOLID_BANNER)
            viewModel.onSelectDefaultTextFont(TextFontOption.MONO_CODE)
            viewModel.onChangeDefaultTextSize(32f)
            viewModel.onSelectDefaultTextColor(0xFF38BDF8.toInt())
            viewModel.onSelectDefaultBrushType(BrushType.HIGHLIGHTER)
            viewModel.onSelectDefaultBrushColor(0xFF2DD4BF.toInt())
            viewModel.onChangeDefaultBrushWidth(14f)
            viewModel.onSelectCameraAspectRatio(CameraAspectRatio.RATIO_16_9)
            viewModel.onToggleTimestamp(false)
            viewModel.onToggleGrid(true)
            viewModel.onToggleHaptics(false)
            viewModel.onToggleWorkflowHints(false)
            advanceUntilIdle()

            val s = viewModel.uiState.value.settings
            assertEquals(PostCaptureBehavior.FREEHAND_SKETCH, s.postCaptureBehavior)
            assertFalse(s.autoShowKeyboardInTextMode)
            assertEquals(TextBgStyle.SOLID_BANNER, s.defaultTextBgStyle)
            assertEquals(TextFontOption.MONO_CODE, s.defaultTextFont)
            assertEquals(32f, s.defaultTextSizeSp, 0.01f)
            assertEquals(0xFF38BDF8.toInt(), s.defaultTextColorArgb)
            assertEquals(BrushType.HIGHLIGHTER, s.defaultBrushType)
            assertEquals(0xFF2DD4BF.toInt(), s.defaultBrushColorArgb)
            assertEquals(14f, s.defaultBrushWidthDp, 0.01f)
            assertEquals(CameraAspectRatio.RATIO_16_9, s.cameraAspectRatio)
            assertFalse(s.autoStampTimestamp)
            assertEquals(true, s.showCompositionGrid)
            assertFalse(s.hapticFeedback)
            assertFalse(s.showWorkflowHints)

            collectJob.cancel()
        }

    @Test
    fun resetDefaults_restoresDefaultsAndEmitsSnackbarEvent() =
        runTest(testDispatcher) {
            val collectJob = launch { viewModel.uiState.collect() }

            viewModel.onSelectPostCaptureBehavior(PostCaptureBehavior.ASK_EVERY_TIME)
            advanceUntilIdle()
            assertEquals(PostCaptureBehavior.ASK_EVERY_TIME, viewModel.uiState.value.settings.postCaptureBehavior)

            viewModel.onResetDefaults()
            advanceUntilIdle()

            assertEquals(SnapNoteSettings(), viewModel.uiState.value.settings)
            assertEquals(SettingsSnackbarEvent.SETTINGS_RESTORED, viewModel.uiState.value.snackbarEvent)

            viewModel.onSnackbarHandled()
            advanceUntilIdle()
            assertNull(viewModel.uiState.value.snackbarEvent)

            collectJob.cancel()
        }

    @Test
    fun clearAllSnaps_clearsSnapRepositoryAndEmitsSnackbarEvent() =
        runTest(testDispatcher) {
            val collectJob = launch { viewModel.uiState.collect() }

            viewModel.onClearAllSnaps()
            advanceUntilIdle()

            assertEquals(1, fakeSnapRepo.clearAllCalls)
            assertFalse(viewModel.uiState.value.isClearingSnaps)
            assertEquals(SettingsSnackbarEvent.SNAPS_CLEARED, viewModel.uiState.value.snackbarEvent)

            collectJob.cancel()
        }

    @Test
    fun repositoryFailure_emitsUpdateFailedSnackbar() =
        runTest(testDispatcher) {
            val collectJob = launch { viewModel.uiState.collect() }
            fakeSettingsRepo.failNextWrite = true

            viewModel.onToggleGrid(true)
            advanceUntilIdle()

            assertEquals(SettingsSnackbarEvent.UPDATE_FAILED, viewModel.uiState.value.snackbarEvent)
            assertEquals(1, viewModel.uiState.value.writeFailureCount)

            viewModel.onSnackbarHandled()
            fakeSettingsRepo.failNextWrite = true
            viewModel.onChangeDefaultBrushWidth(18f)
            advanceUntilIdle()
            assertEquals(SettingsSnackbarEvent.UPDATE_FAILED, viewModel.uiState.value.snackbarEvent)
            assertEquals(2, viewModel.uiState.value.writeFailureCount)

            viewModel.onSnackbarHandled()
            fakeSnapRepo.failClearAll = true
            viewModel.onClearAllSnaps()
            advanceUntilIdle()

            assertEquals(SettingsSnackbarEvent.UPDATE_FAILED, viewModel.uiState.value.snackbarEvent)
            assertFalse(viewModel.uiState.value.isClearingSnaps)

            collectJob.cancel()
        }

    @Test
    fun cancellationException_isNotSwallowedAsFailureSnackbar() =
        runTest(testDispatcher) {
            val collectJob = launch { viewModel.uiState.collect() }
            fakeSnapRepo.throwCancellationOnClear = true

            viewModel.onClearAllSnaps()
            advanceUntilIdle()

            assertFalse(viewModel.uiState.value.isClearingSnaps)
            assertNull(viewModel.uiState.value.snackbarEvent)

            collectJob.cancel()
        }

    @Test
    fun backupIntents_delegateToRepositoryOnAppScope_andIgnoreNullUris() =
        runTest(testDispatcher) {
            val collectJob = launch { viewModel.uiState.collect() }

            // Null URIs are no-ops
            viewModel.onExportUriSelected(BackupScope.CONFIG, null)
            viewModel.onImportUriSelected(null)
            advanceUntilIdle()
            assertEquals(0, fakeBackupRepo.exportCalls.size)
            assertEquals(0, fakeBackupRepo.inspectCalls.size)

            assertEquals("snapnote-config-20260101-1200.zip", viewModel.suggestedFileName(BackupScope.CONFIG))
            assertEquals("snapnote-full-20260101-1200.zip", viewModel.suggestedFileName(BackupScope.FULL))

            viewModel.onExportUriSelected(BackupScope.FULL, "content://doc/full.zip")
            viewModel.onImportUriSelected("content://doc/import.zip")
            advanceUntilIdle()

            assertEquals(listOf(BackupScope.FULL to "content://doc/full.zip"), fakeBackupRepo.exportCalls)
            assertEquals(listOf("content://doc/import.zip"), fakeBackupRepo.inspectCalls)

            collectJob.cancel()
        }

    @Test
    fun replaceAll_requiresSecondConfirmation_andCancelAtBothStepsCallsCancelPendingImport() =
        runTest(testDispatcher) {
            val collectJob = launch { viewModel.uiState.collect() }

            val fullPreview =
                ImportPreview(
                    scope = BackupScope.FULL,
                    snapCount = 4,
                    duplicateCount = 1,
                    existingSnapCount = 3,
                    hasSettings = true,
                )
            fakeBackupRepo.setOperation(BackupOperation.AwaitingConfirm(fullPreview))
            advanceUntilIdle()

            // First step cancel
            viewModel.onImportCancelled()
            advanceUntilIdle()
            assertEquals(1, fakeBackupRepo.cancelPendingCalls)

            // Re-enter AwaitingConfirm, choose Replace All + disable restoreSettings
            fakeBackupRepo.setOperation(BackupOperation.AwaitingConfirm(fullPreview))
            advanceUntilIdle()
            viewModel.onImportModeSelected(ImportMode.REPLACE_ALL)
            viewModel.onRestoreSettingsToggled(false)
            advanceUntilIdle()

            // First confirm opens second dialog without calling confirmImport yet
            viewModel.onImportConfirmed()
            advanceUntilIdle()
            assertEquals(true, viewModel.uiState.value.showReplaceAllConfirm)
            assertEquals(0, fakeBackupRepo.confirmImportCalls.size)

            // Cancel at second step calls cancelPendingImport
            viewModel.onReplaceAllCancelled()
            advanceUntilIdle()
            assertEquals(false, viewModel.uiState.value.showReplaceAllConfirm)
            assertEquals(2, fakeBackupRepo.cancelPendingCalls)

            // Confirm all the way through Replace All
            fakeBackupRepo.setOperation(BackupOperation.AwaitingConfirm(fullPreview))
            advanceUntilIdle()
            viewModel.onImportModeSelected(ImportMode.REPLACE_ALL)
            viewModel.onRestoreSettingsToggled(false)
            viewModel.onImportConfirmed()
            advanceUntilIdle()
            assertEquals(true, viewModel.uiState.value.showReplaceAllConfirm)

            viewModel.onReplaceAllConfirmed()
            advanceUntilIdle()
            assertEquals(false, viewModel.uiState.value.showReplaceAllConfirm)
            assertEquals(
                listOf(ImportOptions(mode = ImportMode.REPLACE_ALL, restoreSettings = false)),
                fakeBackupRepo.confirmImportCalls,
            )

            collectJob.cancel()
        }

    @Test
    fun backupBusy_disablesClearAllSnapsAndResetDefaults() =
        runTest(testDispatcher) {
            val collectJob = launch { viewModel.uiState.collect() }

            viewModel.onSelectPostCaptureBehavior(PostCaptureBehavior.ASK_EVERY_TIME)
            advanceUntilIdle()

            fakeBackupRepo.setOperation(BackupOperation.Exporting)
            advanceUntilIdle()
            assertEquals(true, viewModel.uiState.value.isBackupBusy)

            viewModel.onClearAllSnaps()
            viewModel.onResetDefaults()
            advanceUntilIdle()

            assertEquals(0, fakeSnapRepo.clearAllCalls)
            assertEquals(PostCaptureBehavior.ASK_EVERY_TIME, viewModel.uiState.value.settings.postCaptureBehavior)

            collectJob.cancel()
        }

    @Test
    fun outcomesAndLaunchFailure_mapToExpectedBackupMessages_andAcknowledgeClears() =
        runTest(testDispatcher) {
            val collectJob = launch { viewModel.uiState.collect() }

            val cases: List<Pair<BackupOutcome, BackupMessage>> =
                listOf(
                    BackupOutcome.Exported(ExportResult(BackupScope.CONFIG, 0, "u")) to BackupMessage.ExportedSettings,
                    BackupOutcome.Exported(ExportResult(BackupScope.FULL, 5, "u")) to BackupMessage.ExportedFull(5),
                    BackupOutcome.Exported(ExportResult(BackupScope.FULL, 0, "u")) to BackupMessage.ExportedFullEmpty,
                    BackupOutcome.Imported(ImportResult.Success(3, 1, true)) to BackupMessage.ImportedSnaps(3, 1),
                    BackupOutcome.Imported(ImportResult.Success(0, 4, true)) to BackupMessage.AllSnapsAlreadyPresent(4),
                    BackupOutcome.Imported(ImportResult.Success(0, 0, true)) to BackupMessage.SettingsRestored,
                    BackupOutcome.Imported(ImportResult.PartialSettingsFailed(2, 0)) to
                        BackupMessage.PartialSettingsFailed(2, 0),
                    BackupOutcome.Failed(BackupOperationKind.INSPECT, BackupError.NotABackup) to
                        BackupMessage.Error(BackupErrorKind.NOT_A_BACKUP),
                    BackupOutcome.Failed(BackupOperationKind.INSPECT, BackupError.UnsupportedVersion(9)) to
                        BackupMessage.Error(BackupErrorKind.UNSUPPORTED_VERSION),
                    BackupOutcome.Failed(BackupOperationKind.INSPECT, BackupError.InvalidData("bad")) to
                        BackupMessage.Error(BackupErrorKind.INVALID_DATA),
                    BackupOutcome.Failed(BackupOperationKind.INSPECT, BackupError.LimitExceeded("big")) to
                        BackupMessage.Error(BackupErrorKind.LIMIT_EXCEEDED),
                    BackupOutcome.Failed(BackupOperationKind.EXPORT, BackupError.Busy) to
                        BackupMessage.Error(BackupErrorKind.BUSY),
                    BackupOutcome.Failed(BackupOperationKind.EXPORT, BackupError.Io(IOException("disk"))) to
                        BackupMessage.Error(BackupErrorKind.GENERIC),
                )

            cases.forEachIndexed { index, (outcome, expectedMessage) ->
                fakeBackupRepo.setOutcome(outcome)
                advanceUntilIdle()
                assertEquals(expectedMessage, viewModel.uiState.value.backupMessage)

                viewModel.onBackupMessageHandled()
                advanceUntilIdle()
                assertNull(viewModel.uiState.value.backupMessage)
                assertEquals(index + 1, fakeBackupRepo.acknowledgeOutcomeCalls)
            }

            viewModel.onBackupLaunchFailed()
            advanceUntilIdle()
            assertEquals(BackupMessage.Error(BackupErrorKind.LAUNCH_FAILED), viewModel.uiState.value.backupMessage)
            viewModel.onBackupMessageHandled()
            advanceUntilIdle()
            assertNull(viewModel.uiState.value.backupMessage)

            collectJob.cancel()
        }

    @Test
    fun backupCancellationException_propagatesWithoutSettingErrorOutcome() =
        runTest(testDispatcher) {
            val collectJob = launch { viewModel.uiState.collect() }
            fakeBackupRepo.throwCancellationOnExport = true

            viewModel.onExportUriSelected(BackupScope.CONFIG, "content://doc/cancel.zip")
            advanceUntilIdle()

            assertNull(viewModel.uiState.value.backupMessage)
            assertEquals(BackupOperation.Idle, viewModel.uiState.value.backupOperation)

            collectJob.cancel()
        }

    @Test
    fun doubleImportConfirm_onlySubmitsOnce_andHidesDialogUntilOperationLeavesAwaitingConfirm() =
        runTest(testDispatcher) {
            val ioDispatcher = StandardTestDispatcher(TestCoroutineScheduler())
            val isolatedAppScope = CoroutineScope(SupervisorJob() + ioDispatcher)
            val vm =
                SettingsViewModel(
                    settingsRepository = fakeSettingsRepo,
                    snapRepository = fakeSnapRepo,
                    backupRepository = fakeBackupRepo,
                    appScope = isolatedAppScope,
                    ioDispatcher = ioDispatcher,
                )
            val collectJob = launch { vm.uiState.collect() }

            try {
                val configPreview =
                    ImportPreview(
                        scope = BackupScope.CONFIG,
                        snapCount = 0,
                        duplicateCount = 0,
                        existingSnapCount = 0,
                        hasSettings = true,
                    )
                fakeBackupRepo.setOperation(BackupOperation.AwaitingConfirm(configPreview))
                advanceUntilIdle()

                // Two rapid confirms before the appScope/ioDispatcher coroutine runs
                vm.onImportConfirmed()
                vm.onImportConfirmed()
                advanceUntilIdle()
                assertEquals(true, vm.uiState.value.isSubmittingImport)
                assertEquals(0, fakeBackupRepo.confirmImportCalls.size)

                // Now run the queued IO coroutine
                ioDispatcher.scheduler.advanceUntilIdle()
                advanceUntilIdle()
                assertEquals(1, fakeBackupRepo.confirmImportCalls.size)
                assertEquals(false, vm.uiState.value.isSubmittingImport)
            } finally {
                collectJob.cancel()
                isolatedAppScope.cancel()
            }
        }

    @Test
    fun replaceAllConfirmed_hidesDialogsAndIgnoresEditsUntilOperationChanges() =
        runTest(testDispatcher) {
            val ioDispatcher = StandardTestDispatcher(TestCoroutineScheduler())
            val isolatedAppScope = CoroutineScope(SupervisorJob() + ioDispatcher)
            val vm =
                SettingsViewModel(
                    settingsRepository = fakeSettingsRepo,
                    snapRepository = fakeSnapRepo,
                    backupRepository = fakeBackupRepo,
                    appScope = isolatedAppScope,
                    ioDispatcher = ioDispatcher,
                )
            val collectJob = launch { vm.uiState.collect() }

            try {
                val fullPreview =
                    ImportPreview(
                        scope = BackupScope.FULL,
                        snapCount = 2,
                        duplicateCount = 0,
                        existingSnapCount = 1,
                        hasSettings = true,
                    )
                fakeBackupRepo.setOperation(BackupOperation.AwaitingConfirm(fullPreview))
                advanceUntilIdle()

                vm.onImportModeSelected(ImportMode.REPLACE_ALL)
                vm.onImportConfirmed()
                advanceUntilIdle()
                assertEquals(true, vm.uiState.value.showReplaceAllConfirm)

                // Confirm Replace All while the IO coroutine has not yet started
                vm.onReplaceAllConfirmed()
                vm.onReplaceAllConfirmed()
                vm.onImportModeSelected(ImportMode.MERGE)
                vm.onRestoreSettingsToggled(false)
                advanceUntilIdle()

                // Still in AwaitingConfirm, but isSubmittingImport hides both dialogs and blocks edits
                assertEquals(BackupOperation.AwaitingConfirm(fullPreview), vm.uiState.value.backupOperation)
                assertEquals(true, vm.uiState.value.isSubmittingImport)
                assertEquals(false, vm.uiState.value.showReplaceAllConfirm)
                assertEquals(ImportMode.REPLACE_ALL, vm.uiState.value.importMode)
                assertEquals(true, vm.uiState.value.restoreSettings)

                // Transitioning operation to Importing and then Idle clears isSubmittingImport
                fakeBackupRepo.setOperation(BackupOperation.Importing)
                advanceUntilIdle()
                assertEquals(false, vm.uiState.value.isSubmittingImport)

                ioDispatcher.scheduler.advanceUntilIdle()
                advanceUntilIdle()
                assertEquals(1, fakeBackupRepo.confirmImportCalls.size)
                assertEquals(BackupOperation.Idle, vm.uiState.value.backupOperation)
                assertEquals(false, vm.uiState.value.isSubmittingImport)
            } finally {
                collectJob.cancel()
                isolatedAppScope.cancel()
            }
        }

    private class FakeSettingsRepository : SettingsRepository {
        private val state = MutableStateFlow(SnapNoteSettings())
        override val settings: Flow<SnapNoteSettings> = state
        var failNextWrite: Boolean = false

        private fun mutate(transform: (SnapNoteSettings) -> SnapNoteSettings): AppResult<Unit> {
            if (failNextWrite) {
                failNextWrite = false
                return AppResult.Error(IOException("disk error"))
            }
            state.value = transform(state.value)
            return AppResult.Success(Unit)
        }

        override suspend fun updatePostCaptureBehavior(behavior: PostCaptureBehavior): AppResult<Unit> =
            mutate {
                it.copy(postCaptureBehavior = behavior)
            }

        override suspend fun updateAutoShowKeyboard(enabled: Boolean): AppResult<Unit> =
            mutate {
                it.copy(autoShowKeyboardInTextMode = enabled)
            }

        override suspend fun updateDefaultTextBgStyle(style: TextBgStyle): AppResult<Unit> =
            mutate {
                it.copy(defaultTextBgStyle = style)
            }

        override suspend fun updateDefaultTextFont(font: TextFontOption): AppResult<Unit> =
            mutate {
                it.copy(defaultTextFont = font)
            }

        override suspend fun updateDefaultTextSize(sizeSp: Float): AppResult<Unit> =
            mutate {
                it.copy(defaultTextSizeSp = sizeSp)
            }

        override suspend fun updateDefaultTextColor(colorArgb: Int): AppResult<Unit> =
            mutate {
                it.copy(defaultTextColorArgb = colorArgb)
            }

        override suspend fun updateDefaultBrushType(type: BrushType): AppResult<Unit> =
            mutate {
                it.copy(defaultBrushType = type)
            }

        override suspend fun updateDefaultBrushColor(colorArgb: Int): AppResult<Unit> =
            mutate {
                it.copy(defaultBrushColorArgb = colorArgb)
            }

        override suspend fun updateDefaultBrushWidth(widthDp: Float): AppResult<Unit> =
            mutate {
                it.copy(defaultBrushWidthDp = widthDp)
            }

        override suspend fun updateCameraAspectRatio(ratio: CameraAspectRatio): AppResult<Unit> =
            mutate {
                it.copy(cameraAspectRatio = ratio)
            }

        override suspend fun updateAutoStampTimestamp(enabled: Boolean): AppResult<Unit> =
            mutate {
                it.copy(autoStampTimestamp = enabled)
            }

        override suspend fun updateShowCompositionGrid(enabled: Boolean): AppResult<Unit> =
            mutate {
                it.copy(showCompositionGrid = enabled)
            }

        override suspend fun updateHapticFeedback(enabled: Boolean): AppResult<Unit> =
            mutate {
                it.copy(hapticFeedback = enabled)
            }

        override suspend fun updateShowWorkflowHints(enabled: Boolean): AppResult<Unit> =
            mutate {
                it.copy(showWorkflowHints = enabled)
            }

        override suspend fun resetToDefaults(): AppResult<Unit> = mutate { SnapNoteSettings() }

        override suspend fun applyPatch(patch: SettingsPatch): AppResult<Unit> =
            mutate { current ->
                current.copy(
                    postCaptureBehavior = patch.postCaptureBehavior ?: current.postCaptureBehavior,
                    autoShowKeyboardInTextMode = patch.autoShowKeyboardInTextMode ?: current.autoShowKeyboardInTextMode,
                    defaultTextBgStyle = patch.defaultTextBgStyle ?: current.defaultTextBgStyle,
                    defaultTextFont = patch.defaultTextFont ?: current.defaultTextFont,
                    defaultTextSizeSp = patch.defaultTextSizeSp ?: current.defaultTextSizeSp,
                    defaultTextColorArgb = patch.defaultTextColorArgb ?: current.defaultTextColorArgb,
                    defaultBrushType = patch.defaultBrushType ?: current.defaultBrushType,
                    defaultBrushColorArgb = patch.defaultBrushColorArgb ?: current.defaultBrushColorArgb,
                    defaultBrushWidthDp = patch.defaultBrushWidthDp ?: current.defaultBrushWidthDp,
                    cameraAspectRatio = patch.cameraAspectRatio ?: current.cameraAspectRatio,
                    autoStampTimestamp = patch.autoStampTimestamp ?: current.autoStampTimestamp,
                    showCompositionGrid = patch.showCompositionGrid ?: current.showCompositionGrid,
                    hapticFeedback = patch.hapticFeedback ?: current.hapticFeedback,
                    showWorkflowHints = patch.showWorkflowHints ?: current.showWorkflowHints,
                )
            }

        override suspend fun snapshotAsPatch(): AppResult<SettingsPatch> = AppResult.Success(state.value.toPatch())
    }

    private class FakeSnapRepository : SnapRepository {
        override val snaps: Flow<List<Snap>> = MutableStateFlow(emptyList())
        var clearAllCalls: Int = 0
        var failClearAll: Boolean = false
        var throwCancellationOnClear: Boolean = false

        override suspend fun getSnap(snapId: String): AppResult<Snap?> = AppResult.Success(null)

        override suspend fun saveSnap(
            snapId: String?,
            baseFileWriter: ((OutputStream) -> Unit)?,
            existingBaseFile: String?,
            renderFileWriter: (OutputStream) -> Unit,
            width: Int,
            height: Int,
            caption: String,
            annotations: AnnotationDoc,
            galleryUri: String?,
            createdAtMillis: Long?,
        ): AppResult<Snap> = error("Not used")

        override suspend fun updateGalleryUri(
            snapId: String,
            galleryUri: String,
        ): AppResult<Unit> = AppResult.Success(Unit)

        override suspend fun markPendingDelete(snapId: String): AppResult<Unit> = AppResult.Success(Unit)

        override suspend fun undoPendingDelete(snapId: String): AppResult<Unit> = AppResult.Success(Unit)

        override suspend fun finalizePendingDelete(snapId: String): AppResult<Unit> = AppResult.Success(Unit)

        override suspend fun deleteSnapImmediately(snapId: String): AppResult<Unit> = AppResult.Success(Unit)

        override suspend fun clearAllSnaps(): AppResult<Unit> {
            if (throwCancellationOnClear) throw CancellationException("cancelled")
            clearAllCalls++
            return if (failClearAll) AppResult.Error(IOException("io")) else AppResult.Success(Unit)
        }

        override suspend fun runStartupMaintenance(): AppResult<Unit> = AppResult.Success(Unit)
    }
}
