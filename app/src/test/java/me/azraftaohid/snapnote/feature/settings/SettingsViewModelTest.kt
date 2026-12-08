package me.azraftaohid.snapnote.feature.settings

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import me.azraftaohid.snapnote.core.common.AppResult
import me.azraftaohid.snapnote.core.data.SettingsRepository
import me.azraftaohid.snapnote.core.data.SnapRepository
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
    private lateinit var fakeSettingsRepo: FakeSettingsRepository
    private lateinit var fakeSnapRepo: FakeSnapRepository
    private lateinit var viewModel: SettingsViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        fakeSettingsRepo = FakeSettingsRepository()
        fakeSnapRepo = FakeSnapRepository()
        viewModel = SettingsViewModel(fakeSettingsRepo, fakeSnapRepo)
    }

    @After
    fun tearDown() {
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
