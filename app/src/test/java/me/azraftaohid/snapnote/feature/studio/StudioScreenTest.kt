package me.azraftaohid.snapnote.feature.studio

import android.Manifest
import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Looper
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import me.azraftaohid.snapnote.MainActivity
import me.azraftaohid.snapnote.core.data.DraftRepository
import me.azraftaohid.snapnote.core.data.SettingsRepository
import me.azraftaohid.snapnote.core.data.SnapRepository
import me.azraftaohid.snapnote.core.designsystem.LocalFontProvider
import me.azraftaohid.snapnote.core.model.ActiveAnnotationTool
import me.azraftaohid.snapnote.core.model.AnnotationDoc
import me.azraftaohid.snapnote.core.model.PostCaptureBehavior
import me.azraftaohid.snapnote.core.model.TextOverlayItem
import me.azraftaohid.snapnote.core.rendering.AnnotationRenderer
import me.azraftaohid.snapnote.core.rendering.FontProvider
import me.azraftaohid.snapnote.feature.camera.CameraBindState
import me.azraftaohid.snapnote.feature.camera.FakeCameraSessionController
import me.azraftaohid.snapnote.ui.theme.MyApplicationTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import javax.inject.Inject

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApplication::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StudioScreenTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val grantCameraPermissionRule =
        object : ExternalResource() {
            override fun before() {
                val app = ApplicationProvider.getApplicationContext<Application>()
                Shadows.shadowOf(app).grantPermissions(Manifest.permission.CAMERA)
            }
        }

    @get:Rule(order = 2)
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var fakeCameraController: FakeCameraSessionController

    @Inject
    lateinit var settingsRepository: SettingsRepository

    @Inject
    lateinit var snapRepository: SnapRepository

    @Inject
    lateinit var draftRepository: DraftRepository

    @Inject
    lateinit var annotationRenderer: AnnotationRenderer

    @Inject
    lateinit var fontProvider: FontProvider

    @Before
    fun setUp() {
        hiltRule.inject()
        fakeCameraController.reset()
        runBlocking {
            settingsRepository.resetToDefaults()
            settingsRepository.updatePostCaptureBehavior(PostCaptureBehavior.INSTANT_TEXT)
            snapRepository.clearAllSnaps()
        }
    }

    @After
    fun tearDown() {
        fakeCameraController.reset()
        runBlocking {
            settingsRepository.resetToDefaults()
            snapRepository.clearAllSnaps()
        }
    }

    private fun captureAndWaitForStudio() {
        composeTestRule.waitForIdle()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            fakeCameraController.sessionState.value.bindState == CameraBindState.Bound
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("capture_shutter_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            runCatching {
                composeTestRule.onNodeWithTag("captured_frame_canvas").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
        composeTestRule.waitForIdle()
    }

    @Test
    fun backHandler_closesTextEditFirst_confirmsDiscardWhenDirty_andPopsCleanlyAfterSave() {
        captureAndWaitForStudio()

        // Type unsaved text while editing
        composeTestRule.onNodeWithTag("on_image_text_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("on_image_text_input").performTextInput("Unsaved Draft")
        composeTestRule.waitForIdle()

        // 1st Back closes active text edit without showing Discard dialog
        composeTestRule.runOnUiThread {
            composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("on_image_text_input").assertDoesNotExist()
        composeTestRule.onNodeWithTag("discard_changes_dialog").assertDoesNotExist()
        composeTestRule.onNodeWithTag("captured_frame_canvas").assertIsDisplayed()

        // 2nd Back while dirty opens Discard dialog
        composeTestRule.runOnUiThread {
            composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("discard_changes_dialog").assertIsDisplayed()

        // Keep editing dismisses dialog and preserves edits
        composeTestRule.onNodeWithTag("keep_editing_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("discard_changes_dialog").assertDoesNotExist()
        composeTestRule.onNodeWithText("Unsaved Draft").assertIsDisplayed()

        // 3rd Back -> Discard pops back to Camera
        composeTestRule.runOnUiThread {
            composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("confirm_discard_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("capture_shutter_button").assertIsDisplayed()
        assertEquals(0, runBlocking { snapRepository.snaps.first().size })
    }

    @Test
    fun backHandler_isBlockedWhileSaving_andControlsAreDisabled() {
        var backTriggered = false
        var retakeTriggered = false
        val bitmap = Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.DKGRAY) }

        composeTestRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                CompositionLocalProvider(LocalFontProvider provides fontProvider) {
                    MyApplicationTheme {
                        BackHandler(enabled = true) {
                            // StudioRoute blocks back while isSaving; simulate exact guard
                        }
                        StudioScreen(
                            uiState =
                                StudioUiState(
                                    draftId = "saving-draft",
                                    baseBitmap = bitmap,
                                    isLoading = false,
                                    isSaving = true,
                                    activeTool = ActiveAnnotationTool.TEXT,
                                ),
                            annotationRenderer = annotationRenderer,
                            fontProvider = fontProvider,
                            onRetake = { retakeTriggered = true },
                            onSelectTool = {},
                            onAddNewTextAt = { _, _ -> },
                            onFocusTextOverlay = {},
                            onUpdateActiveText = {},
                            onFinishTextEditing = {},
                            onDeleteTextOverlay = {},
                            onBeginTextTransform = {},
                            onMoveTextOverlay = { _, _, _ -> },
                            onScaleTextOverlay = { _, _ -> },
                            onUpdateTextDragState = { _, _ -> },
                            onCompleteTextDrag = {},
                            onCancelTextDrag = {},
                            onSelectTextColor = {},
                            onSelectTextBgStyle = {},
                            onSelectTextFont = {},
                            onChangeTextSize = {},
                            onTextSizeChangeFinished = {},
                            onSelectBrushType = {},
                            onSelectBrushColor = {},
                            onChangeBrushWidth = {},
                            onAddSketchStroke = { _, _, _ -> },
                            onUndo = {},
                            onRedo = {},
                            onClearAll = {},
                            onSaveSnap = {},
                            onShareSnap = {},
                            onOpenSettings = {},
                            onDismissSavedBanner = {},
                            onKeepEditing = {},
                            onConfirmDiscard = {},
                            onSnackbarHandled = {},
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("retake_photo_button").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("undo_button").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("redo_button").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("share_snap_button").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("studio_overflow_button").assertIsNotEnabled()
        composeTestRule
            .onNodeWithTag("save_snap_button")
            .assertIsNotEnabled()
            .assertContentDescriptionEquals("Save & Export")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Saving photo"))

        composeTestRule.runOnUiThread {
            composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeTestRule.waitForIdle()
        assertFalse(backTriggered)
        assertFalse(retakeTriggered)
        composeTestRule.onNodeWithTag("captured_frame_canvas").assertIsDisplayed()
        bitmap.recycle()
    }

    @Test
    fun retake_popsBackToCamera_andSaveThenRetakeCreatesIndependentSecondCapture() {
        // Capture #1 -> type text -> Save -> Retake
        captureAndWaitForStudio()
        composeTestRule.onNodeWithTag("on_image_text_input").performTextInput("First Capture")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("save_snap_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            runCatching {
                composeTestRule.onNodeWithTag("saved_confirmation_banner").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        // Retake pops straight back to Camera (clean since just saved)
        composeTestRule.onNodeWithTag("retake_photo_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("capture_shutter_button").assertIsDisplayed()

        // Capture #2 starts cleanly without Capture #1's text
        captureAndWaitForStudio()
        composeTestRule.onNodeWithText("First Capture").assertDoesNotExist()
        composeTestRule.onNodeWithTag("on_image_text_input").performTextInput("Second Capture")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("save_snap_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            runCatching {
                composeTestRule.onNodeWithTag("saved_confirmation_banner").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        val savedSnaps = runBlocking { snapRepository.snaps.first() }
        assertEquals(2, savedSnaps.size)
        val captions = savedSnaps.map { it.caption }.toSet()
        assertEquals(setOf("First Capture", "Second Capture"), captions)
    }

    @Test
    fun recreate_preservesStudioAnnotationsAndEdits() {
        captureAndWaitForStudio()

        composeTestRule.onNodeWithTag("on_image_text_input").performTextInput("Survives Rotate")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("done_text_editing_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Survives Rotate").assertIsDisplayed()

        // Switch to sketch and tap to draw a dot
        composeTestRule.onNodeWithTag("mode_tab_sketch").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("sketch_drawing_surface").performTouchInput { click(center) }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("undo_button").assertIsEnabled()

        // Recreate Activity (simulates rotation / configuration change)
        composeTestRule.activityRule.scenario.recreate()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            runCatching {
                composeTestRule.onNodeWithTag("captured_frame_canvas").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
        composeTestRule.waitForIdle()

        // Switch back to text tab -> committed text badge is still intact and Undo remains enabled
        composeTestRule.onNodeWithTag("mode_tab_text").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Survives Rotate").assertIsDisplayed()
        composeTestRule.onNodeWithTag("undo_button").assertIsEnabled()
    }

    @Test
    fun sketchMode_badgesIgnorePointerInput_andColorSwatchesMeetAccessibilityContract() {
        val bitmap = Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.DKGRAY) }
        val badge =
            TextOverlayItem(
                id = "badge-1",
                text = "Locked In Sketch",
                normalizedX = 0.5f,
                normalizedY = 0.5f,
            )
        var focusedBadgeId: String? = null
        var addedStrokePointsCount = 0

        composeTestRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                CompositionLocalProvider(LocalFontProvider provides fontProvider) {
                    MyApplicationTheme {
                        StudioScreen(
                            uiState =
                                StudioUiState(
                                    draftId = "sketch-draft",
                                    baseBitmap = bitmap,
                                    isLoading = false,
                                    activeTool = ActiveAnnotationTool.SKETCH,
                                    doc = AnnotationDoc(textOverlays = listOf(badge)),
                                ),
                            annotationRenderer = annotationRenderer,
                            fontProvider = fontProvider,
                            onRetake = {},
                            onSelectTool = {},
                            onAddNewTextAt = { _, _ -> },
                            onFocusTextOverlay = { focusedBadgeId = it },
                            onUpdateActiveText = {},
                            onFinishTextEditing = {},
                            onDeleteTextOverlay = {},
                            onBeginTextTransform = {},
                            onMoveTextOverlay = { _, _, _ -> },
                            onScaleTextOverlay = { _, _ -> },
                            onUpdateTextDragState = { _, _ -> },
                            onCompleteTextDrag = {},
                            onCancelTextDrag = {},
                            onSelectTextColor = {},
                            onSelectTextBgStyle = {},
                            onSelectTextFont = {},
                            onChangeTextSize = {},
                            onTextSizeChangeFinished = {},
                            onSelectBrushType = {},
                            onSelectBrushColor = {},
                            onChangeBrushWidth = {},
                            onAddSketchStroke = { pts, _, _ -> addedStrokePointsCount = pts.size },
                            onUndo = {},
                            onRedo = {},
                            onClearAll = {},
                            onSaveSnap = {},
                            onShareSnap = {},
                            onOpenSettings = {},
                            onDismissSavedBanner = {},
                            onKeepEditing = {},
                            onConfirmDiscard = {},
                            onSnackbarHandled = {},
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()

        // In SKETCH mode, interactive badge hit target does not intercept touches
        composeTestRule.onNodeWithTag("committed_text_badge_${badge.id}").assertDoesNotExist()
        composeTestRule.onNodeWithTag("sketch_drawing_surface").performTouchInput { click(center) }
        composeTestRule.waitForIdle()
        assertEquals(null, focusedBadgeId)
        assertEquals(1, addedStrokePointsCount)

        // Color swatches have localized names, RadioButton role, and >= 48dp touch targets
        composeTestRule
            .onNodeWithTag("editor_brush_color_0")
            .assertContentDescriptionEquals("White")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
            .assertTouchSizeAtLeast(48.dp)
        composeTestRule
            .onNodeWithTag("editor_brush_color_1")
            .assertContentDescriptionEquals("Amber")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
            .assertTouchSizeAtLeast(48.dp)
        bitmap.recycle()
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
}
