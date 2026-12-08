package me.azraftaohid.snapnote.feature.settings

import android.graphics.Bitmap
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import me.azraftaohid.snapnote.MainActivity
import me.azraftaohid.snapnote.core.data.SettingsRepository
import me.azraftaohid.snapnote.core.data.SnapRepository
import me.azraftaohid.snapnote.core.data.backup.BackupOperation
import me.azraftaohid.snapnote.core.data.backup.BackupScope
import me.azraftaohid.snapnote.core.data.backup.FakeBackupRepository
import me.azraftaohid.snapnote.core.data.backup.ImportPreview
import me.azraftaohid.snapnote.core.model.AnnotationDoc
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import javax.inject.Inject

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApplication::class)
class SettingsScreenTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var settingsRepository: SettingsRepository

    @Inject
    lateinit var snapRepository: SnapRepository

    @Inject
    lateinit var fakeBackupRepository: FakeBackupRepository

    @Before
    fun setUp() {
        hiltRule.inject()
        fakeBackupRepository.reset()
        runBlocking {
            settingsRepository.resetToDefaults()
            snapRepository.clearAllSnaps()
        }
    }

    @After
    fun tearDown() {
        fakeBackupRepository.reset()
        runBlocking {
            settingsRepository.resetToDefaults()
            snapRepository.clearAllSnaps()
        }
    }

    private fun openSettings() {
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("open_settings_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_list").assertIsDisplayed()
    }

    private fun seedSnap(caption: String) =
        runBlocking {
            val bitmap = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
            snapRepository.saveSnap(
                baseFileWriter = { out -> bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out) },
                renderFileWriter = { out -> bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out) },
                width = 100,
                height = 100,
                caption = caption,
                annotations = AnnotationDoc(),
            )
        }

    @Test
    fun clearAllSnaps_requiresConfirmationAndClearsRepository() {
        seedSnap("First Snap")
        seedSnap("Second Snap")
        assertEquals(2, runBlocking { snapRepository.snaps.first().size })

        openSettings()

        val list = composeTestRule.onNodeWithTag("settings_list")
        list.performScrollToNode(hasTestTag("clear_all_snaps_button"))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("clear_all_snaps_button").performClick()
        composeTestRule.waitForIdle()

        // Cancelling keeps all snaps
        composeTestRule.onNodeWithText("Clear all saved snaps?").assertIsDisplayed()
        composeTestRule.onNodeWithTag("cancel_clear_all_snaps_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(2, runBlocking { snapRepository.snaps.first().size })

        // Confirming clears all snaps and displays confirmation snackbar
        composeTestRule.onNodeWithTag("clear_all_snaps_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("confirm_clear_all_snaps_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            runBlocking { snapRepository.snaps.first().isEmpty() }
        }
        composeTestRule.onNodeWithText("All saved snaps cleared").assertIsDisplayed()
    }

    @Test
    fun settings_interactiveControls_meet48dpTargetsAndAccessibilityContracts() {
        openSettings()

        // Back button uses "Navigate back" and meets 48dp touch target
        composeTestRule
            .onNodeWithTag("settings_back_button")
            .assertContentDescriptionEquals("Navigate back")
            .assertTouchSizeAtLeast(48.dp)

        // Radio behavior rows are single-node Role.RadioButton targets >= 48dp
        composeTestRule
            .onNodeWithTag("setting_behavior_instant_text")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
            .assertTouchSizeAtLeast(48.dp)

        // Switch rows are single-node Role.Switch targets >= 48dp
        composeTestRule
            .onNodeWithTag("setting_auto_keyboard_switch")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
            .assertTouchSizeAtLeast(48.dp)

        val list = composeTestRule.onNodeWithTag("settings_list")

        // Filter chips and color swatches meet 48dp targets & localized swatch labels
        list.performScrollToNode(hasTestTag("setting_text_bg_translucent_pill"))
        composeTestRule.waitForIdle()
        composeTestRule
            .onNodeWithTag("setting_text_bg_translucent_pill")
            .assertTouchSizeAtLeast(48.dp)

        list.performTouchInput { swipeUp(startY = centerY, endY = top + 60f) }
        composeTestRule.waitForIdle()
        composeTestRule
            .onNodeWithTag("setting_text_color_0")
            .assertContentDescriptionEquals("White")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
            .assertTouchSizeAtLeast(48.dp)
        composeTestRule
            .onNodeWithTag("setting_text_color_1")
            .assertContentDescriptionEquals("Amber")
            .assertTouchSizeAtLeast(48.dp)

        // Sliders expose TalkBack content descriptions
        list.performScrollToNode(hasTestTag("setting_text_size_slider"))
        composeTestRule.waitForIdle()
        composeTestRule
            .onNodeWithTag("setting_text_size_slider")
            .assertContentDescriptionEquals("Text size")

        list.performScrollToNode(hasTestTag("setting_brush_width_slider"))
        composeTestRule.waitForIdle()
        composeTestRule
            .onNodeWithTag("setting_brush_width_slider")
            .assertContentDescriptionEquals("Brush stroke width")

        // Bottom action buttons meet 48dp targets
        list.performScrollToNode(hasTestTag("reset_settings_button"))
        composeTestRule.waitForIdle()
        composeTestRule
            .onNodeWithTag("clear_all_snaps_button")
            .assertTouchSizeAtLeast(48.dp)
        composeTestRule
            .onNodeWithTag("reset_settings_button")
            .assertTouchSizeAtLeast(48.dp)
    }

    private fun SemanticsNodeInteraction.assertTouchSizeAtLeast(minSize: Dp): SemanticsNodeInteraction {
        val node = fetchSemanticsNode()
        val touchBounds = node.touchBoundsInRoot
        val widthDp = with(node.layoutInfo.density) { touchBounds.width.toDp() }
        val heightDp = with(node.layoutInfo.density) { touchBounds.height.toDp() }
        assertTrue("Expected touch width >= $minSize, was $widthDp", widthDp >= minSize)
        assertTrue("Expected touch height >= $minSize, was $heightDp", heightDp >= minSize)
        return this
    }

    @Test
    fun sliderDrag_writesZeroTimesWhileDraggingAndOnceOnRelease() {
        var textSizeWrites = 0
        var lastWrittenTextSize = -1f
        var brushWidthWrites = 0
        var lastWrittenBrushWidth = -1f

        composeTestRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                me.azraftaohid.snapnote.core.designsystem.SnapNoteTheme {
                    SettingsScreen(
                        uiState = SettingsUiState(),
                        onNavigateBack = {},
                        onSelectPostCaptureBehavior = {},
                        onToggleAutoKeyboard = {},
                        onSelectDefaultTextBg = {},
                        onSelectDefaultTextFont = {},
                        onChangeDefaultTextSize = { size ->
                            textSizeWrites++
                            lastWrittenTextSize = size
                        },
                        onSelectDefaultTextColor = {},
                        onSelectDefaultBrushType = {},
                        onSelectDefaultBrushColor = {},
                        onChangeDefaultBrushWidth = { width ->
                            brushWidthWrites++
                            lastWrittenBrushWidth = width
                        },
                        onSelectCameraAspectRatio = {},
                        onToggleTimestamp = {},
                        onToggleGrid = {},
                        onToggleHaptics = {},
                        onToggleWorkflowHints = {},
                        onResetDefaults = {},
                        onClearAllSnaps = {},
                        onSnackbarHandled = {},
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        val list = composeTestRule.onNodeWithTag("settings_list")
        list.performScrollToNode(hasTestTag("setting_text_size_slider"))
        composeTestRule.waitForIdle()

        // Drag text-size slider without lifting finger -> 0 writes
        composeTestRule.onNodeWithTag("setting_text_size_slider").performTouchInput {
            down(center)
            moveTo(Offset(right * 0.75f, centerY))
            moveTo(Offset(right * 0.9f, centerY))
        }
        composeTestRule.waitForIdle()
        assertEquals(0, textSizeWrites)

        // Release finger -> exactly 1 write
        composeTestRule.onNodeWithTag("setting_text_size_slider").performTouchInput {
            up()
        }
        composeTestRule.waitForIdle()
        assertEquals(1, textSizeWrites)
        assertTrue("Expected text size > 24f after rightward drag, was $lastWrittenTextSize", lastWrittenTextSize > 24f)

        // Same verification for brush-width slider
        list.performScrollToNode(hasTestTag("setting_brush_width_slider"))
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("setting_brush_width_slider").performTouchInput {
            down(center)
            moveTo(Offset(right * 0.8f, centerY))
            moveTo(Offset(right * 0.95f, centerY))
        }
        composeTestRule.waitForIdle()
        assertEquals(0, brushWidthWrites)

        composeTestRule.onNodeWithTag("setting_brush_width_slider").performTouchInput {
            up()
        }
        composeTestRule.waitForIdle()
        assertEquals(1, brushWidthWrites)
        assertTrue(
            "Expected brush width > 6f after rightward drag, was $lastWrittenBrushWidth",
            lastWrittenBrushWidth > 6f,
        )
    }

    @Test
    fun sliderWriteFailure_resetsDisplayedValueToPersistedSetting() {
        var uiState by mutableStateOf(SettingsUiState())

        composeTestRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                me.azraftaohid.snapnote.core.designsystem.SnapNoteTheme {
                    SettingsScreen(
                        uiState = uiState,
                        onNavigateBack = {},
                        onSelectPostCaptureBehavior = {},
                        onToggleAutoKeyboard = {},
                        onSelectDefaultTextBg = {},
                        onSelectDefaultTextFont = {},
                        onChangeDefaultTextSize = {
                            // Simulate failed DataStore write: settings unchanged, writeFailureCount increments
                            uiState =
                                uiState.copy(
                                    snackbarEvent = SettingsSnackbarEvent.UPDATE_FAILED,
                                    writeFailureCount = uiState.writeFailureCount + 1,
                                )
                        },
                        onSelectDefaultTextColor = {},
                        onSelectDefaultBrushType = {},
                        onSelectDefaultBrushColor = {},
                        onChangeDefaultBrushWidth = {},
                        onSelectCameraAspectRatio = {},
                        onToggleTimestamp = {},
                        onToggleGrid = {},
                        onToggleHaptics = {},
                        onToggleWorkflowHints = {},
                        onResetDefaults = {},
                        onClearAllSnaps = {},
                        onSnackbarHandled = { uiState = uiState.copy(snackbarEvent = null) },
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        val list = composeTestRule.onNodeWithTag("settings_list")
        list.performScrollToNode(hasTestTag("setting_text_size_slider"))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("24 sp").assertIsDisplayed()

        composeTestRule.onNodeWithTag("setting_text_size_slider").performTouchInput {
            down(center)
            moveTo(Offset(right * 0.9f, centerY))
            up()
        }
        composeTestRule.waitForIdle()

        // After write failure, displayed slider label snaps back to persisted 24 sp
        composeTestRule.onNodeWithText("24 sp").assertIsDisplayed()
    }

    @Test
    fun confirmationDialog_survivesActivityRecreate() {
        openSettings()
        val list = composeTestRule.onNodeWithTag("settings_list")
        list.performScrollToNode(hasTestTag("reset_settings_button"))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("reset_settings_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Reset all settings?").assertIsDisplayed()

        composeTestRule.activityRule.scenario.recreate()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Reset all settings?").assertIsDisplayed()
    }

    @Test
    fun backupSection_existsAndButtonsMeet48dpTargets() {
        openSettings()
        val list = composeTestRule.onNodeWithTag("settings_list")
        list.performScrollToNode(hasTestTag("section_backup"))
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("section_backup").assertIsDisplayed()
        composeTestRule.onNodeWithTag("export_settings_button").assertIsDisplayed().assertTouchSizeAtLeast(48.dp)
        composeTestRule.onNodeWithTag("export_all_button").assertIsDisplayed().assertTouchSizeAtLeast(48.dp)
        composeTestRule.onNodeWithTag("import_backup_button").assertIsDisplayed().assertTouchSizeAtLeast(48.dp)
    }

    @Test
    fun fullImportDialog_showsModeRowsAndSwitch_andReplaceAllOpensSecondDialogWithCount() {
        openSettings()
        val fullPreview =
            ImportPreview(
                scope = BackupScope.FULL,
                snapCount = 7,
                duplicateCount = 2,
                existingSnapCount = 5,
                hasSettings = true,
            )
        fakeBackupRepository.setOperation(BackupOperation.AwaitingConfirm(fullPreview))
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            runCatching {
                composeTestRule.onNodeWithTag("import_confirm_dialog").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        composeTestRule
            .onNodeWithTag("import_mode_merge")
            .assertIsDisplayed()
            .assertIsSelected()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
            .assertTouchSizeAtLeast(48.dp)
        composeTestRule
            .onNodeWithTag("import_mode_replace")
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
            .assertTouchSizeAtLeast(48.dp)
        composeTestRule
            .onNodeWithTag("import_restore_settings_switch")
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
            .assertTouchSizeAtLeast(48.dp)

        composeTestRule.onNodeWithTag("import_mode_replace").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("confirm_import_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("replace_all_confirm_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithText("5 existing snaps", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("confirm_replace_all_button").assertIsDisplayed().assertTouchSizeAtLeast(48.dp)
        composeTestRule.onNodeWithTag("cancel_replace_all_button").assertIsDisplayed().assertTouchSizeAtLeast(48.dp)
    }

    @Test
    fun configImportDialog_hidesModeRowsAndSwitch() {
        openSettings()
        val configPreview =
            ImportPreview(
                scope = BackupScope.CONFIG,
                snapCount = 0,
                duplicateCount = 0,
                existingSnapCount = 0,
                hasSettings = true,
            )
        fakeBackupRepository.setOperation(BackupOperation.AwaitingConfirm(configPreview))
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            runCatching {
                composeTestRule.onNodeWithTag("import_confirm_dialog").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        composeTestRule.onNodeWithTag("import_mode_merge").assertDoesNotExist()
        composeTestRule.onNodeWithTag("import_mode_replace").assertDoesNotExist()
        composeTestRule.onNodeWithTag("import_restore_settings_switch").assertDoesNotExist()
    }

    @Test
    fun fullImportDialog_andSelectedMode_surviveActivityRecreate() {
        openSettings()
        val fullPreview =
            ImportPreview(
                scope = BackupScope.FULL,
                snapCount = 3,
                duplicateCount = 0,
                existingSnapCount = 2,
                hasSettings = true,
            )
        fakeBackupRepository.setOperation(BackupOperation.AwaitingConfirm(fullPreview))
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            runCatching {
                composeTestRule.onNodeWithTag("import_confirm_dialog").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        composeTestRule.onNodeWithTag("import_mode_replace").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("import_mode_replace").assertIsSelected()

        composeTestRule.activityRule.scenario.recreate()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("import_confirm_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("import_mode_replace").assertIsSelected()
    }

    @Test
    fun backupBusyState_disablesBackupClearAndResetButtons() {
        openSettings()
        fakeBackupRepository.setOperation(BackupOperation.Exporting)
        composeTestRule.waitForIdle()

        val list = composeTestRule.onNodeWithTag("settings_list")
        list.performScrollToNode(hasTestTag("section_backup"))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("export_settings_button").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("export_all_button").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("import_backup_button").assertIsNotEnabled()

        list.performScrollToNode(hasTestTag("reset_settings_button"))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("clear_all_snaps_button").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("reset_settings_button").assertIsNotEnabled()
    }
}
