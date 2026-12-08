package me.azraftaohid.snapnote.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import me.azraftaohid.snapnote.core.common.AppResult
import me.azraftaohid.snapnote.core.datastore.SnapNotePreferencesDataSource
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.CameraAspectRatio
import me.azraftaohid.snapnote.core.model.PostCaptureBehavior
import me.azraftaohid.snapnote.core.model.SnapNoteSettings
import me.azraftaohid.snapnote.core.model.TextBgStyle
import me.azraftaohid.snapnote.core.model.TextFontOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsRepositoryTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun createFileBackedRepository(
        file: File,
        scope: CoroutineScope,
        dispatcher: CoroutineDispatcher,
    ): SettingsRepository {
        val dataStore =
            PreferenceDataStoreFactory.create(
                corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
                scope = scope,
                produceFile = { file },
            )
        return DefaultSettingsRepository(SnapNotePreferencesDataSource(dataStore), dispatcher)
    }

    @Test
    fun emptyStore_emitsDefaults() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val dsScope = CoroutineScope(SupervisorJob() + dispatcher)
            try {
                val repo = createFileBackedRepository(tempFolder.newFile("empty.preferences_pb"), dsScope, dispatcher)
                assertEquals(SnapNoteSettings(), repo.settings.first())
            } finally {
                dsScope.cancel()
            }
        }

    @Test
    fun roundTrip_persistsSettingsAndResetRestoresDefaults() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val dsScope = CoroutineScope(SupervisorJob() + dispatcher)
            try {
                val repo = createFileBackedRepository(tempFolder.newFile("roundtrip.preferences_pb"), dsScope, dispatcher)

                assertTrue(repo.updatePostCaptureBehavior(PostCaptureBehavior.FREEHAND_SKETCH) is AppResult.Success)
                assertTrue(repo.updateAutoShowKeyboard(false) is AppResult.Success)
                assertTrue(repo.updateDefaultTextBgStyle(TextBgStyle.SOLID_BANNER) is AppResult.Success)
                assertTrue(repo.updateDefaultTextFont(TextFontOption.MONO_CODE) is AppResult.Success)
                assertTrue(repo.updateDefaultTextSize(99f) is AppResult.Success)
                assertTrue(repo.updateDefaultTextColor(0xFF123456.toInt()) is AppResult.Success)
                assertTrue(repo.updateDefaultBrushType(BrushType.NEON_GLOW) is AppResult.Success)
                assertTrue(repo.updateDefaultBrushColor(0xFF654321.toInt()) is AppResult.Success)
                assertTrue(repo.updateDefaultBrushWidth(1f) is AppResult.Success)
                assertTrue(repo.updateCameraAspectRatio(CameraAspectRatio.RATIO_16_9) is AppResult.Success)
                assertTrue(repo.updateAutoStampTimestamp(false) is AppResult.Success)
                assertTrue(repo.updateShowCompositionGrid(false) is AppResult.Success)
                assertTrue(repo.updateHapticFeedback(false) is AppResult.Success)
                assertTrue(repo.updateShowWorkflowHints(true) is AppResult.Success)

                val saved = repo.settings.first()
                assertEquals(PostCaptureBehavior.FREEHAND_SKETCH, saved.postCaptureBehavior)
                assertEquals(false, saved.autoShowKeyboardInTextMode)
                assertEquals(TextBgStyle.SOLID_BANNER, saved.defaultTextBgStyle)
                assertEquals(TextFontOption.MONO_CODE, saved.defaultTextFont)
                assertEquals(48f, saved.defaultTextSizeSp, 0.001f)
                assertEquals(0xFF123456.toInt(), saved.defaultTextColorArgb)
                assertEquals(BrushType.NEON_GLOW, saved.defaultBrushType)
                assertEquals(0xFF654321.toInt(), saved.defaultBrushColorArgb)
                assertEquals(2f, saved.defaultBrushWidthDp, 0.001f)
                assertTrue(repo.updateDefaultBrushWidth(99f) is AppResult.Success)
                assertEquals(SnapNoteSettings.MAX_BRUSH_WIDTH_DP, repo.settings.first().defaultBrushWidthDp, 0.001f)
                assertEquals(22f, repo.settings.first().defaultBrushWidthDp, 0.001f)
                assertEquals(CameraAspectRatio.RATIO_16_9, saved.cameraAspectRatio)
                assertEquals(false, saved.autoStampTimestamp)
                assertEquals(false, saved.showCompositionGrid)
                assertEquals(false, saved.hapticFeedback)
                assertEquals(true, saved.showWorkflowHints)

                assertTrue(repo.resetToDefaults() is AppResult.Success)
                assertEquals(SnapNoteSettings(), repo.settings.first())
            } finally {
                dsScope.cancel()
            }
        }

    @Test
    fun corruptedFile_yieldsDefaultsWithoutCrash() =
        runTest {
            val corruptedFile = tempFolder.newFile("corrupted.preferences_pb")
            corruptedFile.writeBytes(byteArrayOf(0xFF.toByte(), 0x00, 0x7F, 0x42, 0x13, 0x37))

            val dispatcher = StandardTestDispatcher(testScheduler)
            val dsScope = CoroutineScope(SupervisorJob() + dispatcher)
            try {
                val repo = createFileBackedRepository(corruptedFile, dsScope, dispatcher)
                assertEquals(SnapNoteSettings(), repo.settings.first())
            } finally {
                dsScope.cancel()
            }
        }

    @Test
    fun ioExceptionOnRead_emitsDefaults() =
        runTest {
            val failingStore =
                object : DataStore<Preferences> {
                    override val data: Flow<Preferences> = flow { throw IOException("simulated read failure") }

                    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences = emptyPreferences()
                }
            val repo = DefaultSettingsRepository(SnapNotePreferencesDataSource(failingStore), StandardTestDispatcher(testScheduler))
            assertEquals(SnapNoteSettings(), repo.settings.first())
        }

    @Test
    fun snapshotAsPatch_ioExceptionOnRead_returnsAppResultErrorInsteadOfDefaults() =
        runTest {
            val failingStore =
                object : DataStore<Preferences> {
                    override val data: Flow<Preferences> = flow { throw IOException("simulated read failure") }

                    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences = emptyPreferences()
                }
            val repo = DefaultSettingsRepository(SnapNotePreferencesDataSource(failingStore), StandardTestDispatcher(testScheduler))
            val result = repo.snapshotAsPatch()
            assertTrue(result is AppResult.Error)
            assertTrue((result as AppResult.Error).cause is IOException)
        }

    @Test
    fun ioExceptionOnWrite_returnsAppResultError() =
        runTest {
            val failingStore =
                object : DataStore<Preferences> {
                    override val data: Flow<Preferences> = flow { emit(emptyPreferences()) }

                    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
                        throw IOException("simulated write failure")
                }
            val repo = DefaultSettingsRepository(SnapNotePreferencesDataSource(failingStore), StandardTestDispatcher(testScheduler))
            val result = repo.updatePostCaptureBehavior(PostCaptureBehavior.ASK_EVERY_TIME)
            assertTrue(result is AppResult.Error)
            assertTrue((result as AppResult.Error).cause is IOException)
        }

    @Test
    fun cancellationException_isRethrownOnReadAndWrite() =
        runTest {
            val cancellingStore =
                object : DataStore<Preferences> {
                    override val data: Flow<Preferences> = flow { throw CancellationException("read cancelled") }

                    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
                        throw CancellationException("write cancelled")
                }
            val repo = DefaultSettingsRepository(SnapNotePreferencesDataSource(cancellingStore), StandardTestDispatcher(testScheduler))

            try {
                repo.settings.first()
                fail("Expected CancellationException on read")
            } catch (_: CancellationException) {
                // Expected: CancellationException must never be swallowed.
            }

            try {
                repo.updateHapticFeedback(false)
                fail("Expected CancellationException on write")
            } catch (_: CancellationException) {
                // Expected: CancellationException must never be swallowed.
            }
        }
}
