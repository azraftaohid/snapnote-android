package me.azraftaohid.snapnote.core.datastore

import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.CameraAspectRatio
import me.azraftaohid.snapnote.core.model.PostCaptureBehavior
import me.azraftaohid.snapnote.core.model.SettingsPatch
import me.azraftaohid.snapnote.core.model.SnapNoteSettings
import me.azraftaohid.snapnote.core.model.TextBgStyle
import me.azraftaohid.snapnote.core.model.TextFontOption
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SnapNotePreferencesDataSourceTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun applyPatch_partialPatchChangesOnlyProvidedKeys_andClampsFloats() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val dsScope = CoroutineScope(SupervisorJob() + dispatcher)
            try {
                val file = tempFolder.newFile("patch.preferences_pb")
                val dataStore =
                    PreferenceDataStoreFactory.create(
                        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
                        scope = dsScope,
                        produceFile = { file },
                    )
                val dataSource = SnapNotePreferencesDataSource(dataStore)

                // Seed non-default values first
                dataSource.updatePostCaptureBehavior(PostCaptureBehavior.FREEHAND_SKETCH)
                dataSource.updateDefaultTextFont(TextFontOption.MARKER_HAND)
                dataSource.updateDefaultBrushType(BrushType.HIGHLIGHTER)
                dataSource.updateCameraAspectRatio(CameraAspectRatio.RATIO_1_1)
                dataSource.updateHapticFeedback(false)

                // Apply partial patch: change only text style, text size (out of bounds high),
                // brush width (out of bounds low), and workflow hints.
                dataSource.applyPatch(
                    SettingsPatch(
                        defaultTextBgStyle = TextBgStyle.SOLID_BANNER,
                        defaultTextSizeSp = 120f,
                        defaultBrushWidthDp = 0.25f,
                        showWorkflowHints = true,
                    ),
                )

                val updated = dataSource.settings.first()
                // Unpatched keys preserved
                assertEquals(PostCaptureBehavior.FREEHAND_SKETCH, updated.postCaptureBehavior)
                assertEquals(TextFontOption.MARKER_HAND, updated.defaultTextFont)
                assertEquals(BrushType.HIGHLIGHTER, updated.defaultBrushType)
                assertEquals(CameraAspectRatio.RATIO_1_1, updated.cameraAspectRatio)
                assertEquals(false, updated.hapticFeedback)
                assertEquals(true, updated.autoShowKeyboardInTextMode)

                // Patched keys updated & clamped
                assertEquals(TextBgStyle.SOLID_BANNER, updated.defaultTextBgStyle)
                assertEquals(SnapNoteSettings.MAX_TEXT_SIZE_SP, updated.defaultTextSizeSp, 0.001f)
                assertEquals(SnapNoteSettings.MIN_BRUSH_WIDTH_DP, updated.defaultBrushWidthDp, 0.001f)
                assertEquals(true, updated.showWorkflowHints)
            } finally {
                dsScope.cancel()
            }
        }
}
