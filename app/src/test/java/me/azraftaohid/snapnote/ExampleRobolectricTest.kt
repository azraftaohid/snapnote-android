package me.azraftaohid.snapnote

import android.Manifest
import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Looper
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeRight
import androidx.test.core.app.ApplicationProvider
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import me.azraftaohid.snapnote.core.common.AppResult
import me.azraftaohid.snapnote.core.common.Clock
import me.azraftaohid.snapnote.core.data.SettingsRepository
import me.azraftaohid.snapnote.core.data.SnapRepository
import me.azraftaohid.snapnote.core.model.AnnotationDoc
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.CameraAspectRatio
import me.azraftaohid.snapnote.core.model.NormalizedPoint
import me.azraftaohid.snapnote.core.model.PostCaptureBehavior
import me.azraftaohid.snapnote.core.model.SketchStroke
import me.azraftaohid.snapnote.core.model.Snap
import me.azraftaohid.snapnote.core.model.TextOverlayItem
import me.azraftaohid.snapnote.core.rendering.AnnotationRenderer
import me.azraftaohid.snapnote.core.rendering.TimestampFormatter
import me.azraftaohid.snapnote.core.storage.SnapFileStore
import me.azraftaohid.snapnote.feature.camera.CameraBindState
import me.azraftaohid.snapnote.feature.camera.FakeCameraSessionController
import me.azraftaohid.snapnote.feature.captures.CapturesSemantics
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
class ExampleRobolectricTest {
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
    lateinit var snapRepository: SnapRepository

    @Inject
    lateinit var settingsRepository: SettingsRepository

    @Inject
    lateinit var snapFileStore: SnapFileStore

    @Inject
    lateinit var annotationRenderer: AnnotationRenderer

    @Inject
    lateinit var timestampFormatter: TimestampFormatter

    @Inject
    lateinit var clock: Clock

    @Inject
    lateinit var fakeCameraController: FakeCameraSessionController

    private fun waitForCameraBound() {
        composeTestRule.waitForIdle()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            fakeCameraController.sessionState.value.bindState == CameraBindState.Bound
        }
        composeTestRule.waitForIdle()
    }

    private fun waitForStudioCanvas() {
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            runCatching {
                composeTestRule.onNodeWithTag("captured_frame_canvas").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
        composeTestRule.waitForIdle()
    }

    private fun waitForRecentCapturesList() {
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            runCatching {
                composeTestRule.onNodeWithTag("recent_captures_list").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
        composeTestRule.waitForIdle()
    }

    @Before
    fun setUp() {
        hiltRule.inject()
        runBlocking {
            snapRepository.clearAllSnaps()
            settingsRepository.updatePostCaptureBehavior(PostCaptureBehavior.INSTANT_TEXT)
            settingsRepository.updateCameraAspectRatio(CameraAspectRatio.RATIO_4_3)
        }
    }

    @After
    fun tearDown() {
        runBlocking {
            fakeCameraController.reset()
            snapRepository.clearAllSnaps()
            settingsRepository.updatePostCaptureBehavior(PostCaptureBehavior.INSTANT_TEXT)
            settingsRepository.updateCameraAspectRatio(CameraAspectRatio.RATIO_4_3)
        }
    }

    private fun saveTestSnap(
        base: Bitmap,
        doc: AnnotationDoc,
        caption: String,
        stampTimestamp: Boolean,
    ): Snap =
        runBlocking {
            val rendered =
                annotationRenderer.renderToBitmap(
                    baseBitmap = base,
                    doc = doc,
                    stamp = if (stampTimestamp) timestampFormatter.format(clock.nowMillis()) else null,
                )
            try {
                val result =
                    snapRepository.saveSnap(
                        baseFileWriter = { out -> base.compress(Bitmap.CompressFormat.JPEG, 92, out) },
                        renderFileWriter = { out -> rendered.compress(Bitmap.CompressFormat.JPEG, 94, out) },
                        width = rendered.width,
                        height = rendered.height,
                        caption = caption,
                        annotations = doc,
                    )
                (result as AppResult.Success).value
            } finally {
                rendered.recycle()
            }
        }

    private fun seedSnap(caption: String): Snap {
        val base = Bitmap.createBitmap(320, 420, Bitmap.Config.ARGB_8888)
        return try {
            saveTestSnap(
                base = base,
                doc =
                    AnnotationDoc(
                        textOverlays =
                            listOf(
                                TextOverlayItem(
                                    id = "t_$caption",
                                    text = caption,
                                    normalizedX = 0.5f,
                                    normalizedY = 0.5f,
                                ),
                            ),
                        strokes =
                            listOf(
                                SketchStroke(
                                    id = "s_$caption",
                                    points = listOf(NormalizedPoint(0.2f, 0.2f), NormalizedPoint(0.8f, 0.8f)),
                                    colorArgb = 0xFFFF8A2B.toInt(),
                                    strokeWidthDp = 6f,
                                    brushType = BrushType.INK_PEN,
                                ),
                            ),
                    ),
                caption = caption,
                stampTimestamp = true,
            )
        } finally {
            base.recycle()
        }
    }

    @Test
    fun appName_and_captureToInstantTextFlow_worksImmediately() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        val expectedAppName = if (BuildConfig.DEBUG) "SnapNote [Debug]" else "SnapNote Camera"
        assertEquals(expectedAppName, appName)

        // 1. Shutter button and 1x/2x Zoom Pill are displayed on Camera Viewfinder
        waitForCameraBound()
        composeTestRule.onNodeWithTag("capture_shutter_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("zoom_toggle_pill").assertIsDisplayed()

        // 2. Tap Shutter -> Immediately transitions to Captured Frame & opens On-Image Text Input
        composeTestRule.onNodeWithTag("capture_shutter_button").performClick()
        waitForStudioCanvas()

        composeTestRule.onNodeWithTag("captured_frame_canvas").assertIsDisplayed()
        composeTestRule.onNodeWithTag("on_image_text_input").assertIsDisplayed()

        // 3. Type text directly onto the captured image
        composeTestRule
            .onNodeWithTag("on_image_text_input")
            .performTextInput("Sunlit Espresso Corner")
        composeTestRule.waitForIdle()

        // 4. Switch to Freehand Sketch tab and verify brush tools are shown
        composeTestRule.onNodeWithTag("mode_tab_sketch").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editor_brush_type_ink_pen").assertIsDisplayed()
    }

    @Test
    fun recentCaptures_reEditingSnap_updatesDisplayedCardImageForSameSnapId() {
        val base =
            Bitmap.createBitmap(320, 420, Bitmap.Config.ARGB_8888).apply {
                eraseColor(android.graphics.Color.rgb(24, 48, 96))
            }
        val initialSnap =
            try {
                saveTestSnap(
                    base = base,
                    doc =
                        AnnotationDoc(
                            textOverlays =
                                listOf(
                                    TextOverlayItem(
                                        id = "t_initial",
                                        text = "Original Shot",
                                        normalizedX = 0.5f,
                                        normalizedY = 0.18f,
                                    ),
                                ),
                        ),
                    caption = "Original Shot",
                    stampTimestamp = false,
                )
            } finally {
                base.recycle()
            }
        composeTestRule.waitForIdle()

        // 1. Open Recent Captures and wait for Coil AsyncImage to load initialSnap's render file
        val initialRenderFileName = initialSnap.renderFile
        val initialRenderedBmp =
            BitmapFactory.decodeFile(snapFileStore.resolveSnapFile(initialSnap.renderFile).path)
        assertNotNull(initialRenderedBmp)

        composeTestRule.onNodeWithTag("open_recent_snaps_button").performClick()
        waitForRecentCapturesList()
        composeTestRule.onNodeWithTag("saved_snap_card_${initialSnap.id}").assertIsDisplayed()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            runCatching {
                composeTestRule
                    .onNodeWithTag("snap_card_image_${initialSnap.id}", useUnmergedTree = true)
                    .assert(SemanticsMatcher.expectValue(CapturesSemantics.LoadedRenderFileKey, initialRenderFileName))
                true
            }.getOrDefault(false)
        }

        // 2. Tap the card to re-edit the same snap in Studio, draw a bold stroke, and save
        composeTestRule.onNodeWithTag("saved_snap_card_${initialSnap.id}").performClick()
        waitForStudioCanvas()

        composeTestRule.onNodeWithTag("mode_tab_sketch").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editor_brush_color_2").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("sketch_drawing_surface").performTouchInput {
            swipeRight(startX = left + width * 0.1f, endX = left + width * 0.9f)
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("save_snap_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            runCatching {
                composeTestRule.onNodeWithTag("saved_confirmation_banner").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        val updatedSnap = runBlocking { snapRepository.snaps.first().first { it.id == initialSnap.id } }
        val updatedRenderFileName = updatedSnap.renderFile
        assertTrue(updatedRenderFileName != initialRenderFileName)
        val updatedRenderedBmp =
            BitmapFactory.decodeFile(snapFileStore.resolveSnapFile(updatedSnap.renderFile).path)
        assertNotNull(updatedRenderedBmp)
        assertTrue(!initialRenderedBmp.sameAs(updatedRenderedBmp))

        // 3. Navigate back to Captures and confirm LazyColumn card for the SAME snap.id loads the updated render file
        composeTestRule.runOnUiThread {
            composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("saved_snap_card_${initialSnap.id}").assertIsDisplayed()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            runCatching {
                composeTestRule
                    .onNodeWithTag("snap_card_image_${initialSnap.id}", useUnmergedTree = true)
                    .assert(SemanticsMatcher.expectValue(CapturesSemantics.LoadedRenderFileKey, updatedRenderFileName))
                true
            }.getOrDefault(false)
        }
        composeTestRule
            .onNodeWithTag("snap_card_image_${initialSnap.id}", useUnmergedTree = true)
            .assert(SemanticsMatcher.expectValue(CapturesSemantics.LoadedRenderFileKey, updatedRenderFileName))
    }

    @Test
    // Two-column phone width (SCREEN_SPECS §3.3): at the 320x470dp default the grid is a single column of
    // tall photo cards, so the second card / footer actions would sit below the fold.
    @Config(qualifiers = "w360dp-h740dp")
    fun recentCaptures_swipeDownAtTop_neverDismissesGallery() {
        val first = seedSnap("First Studio Shot")
        val second = seedSnap("Second Studio Shot")
        composeTestRule.waitForIdle()

        // Open full-screen Recent Captures gallery
        composeTestRule.onNodeWithTag("open_recent_snaps_button").performClick()
        waitForRecentCapturesList()

        composeTestRule.onNodeWithTag("recent_captures_list").assertIsDisplayed()
        composeTestRule.onNodeWithTag("saved_snap_card_${first.id}").assertIsDisplayed()
        composeTestRule.onNodeWithTag("saved_snap_card_${second.id}").assertIsDisplayed()

        // Swipe down repeatedly at scroll position 0 on both the list and the header
        composeTestRule.onNodeWithTag("recent_captures_list").performTouchInput { swipeDown() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("recent_captures_header").performTouchInput { swipeDown() }
        composeTestRule.waitForIdle()

        // Gallery MUST remain open and Camera viewfinder must NOT appear
        composeTestRule.onNodeWithTag("recent_captures_list").assertIsDisplayed()
        composeTestRule.onNodeWithTag("saved_snap_card_${second.id}").assertIsDisplayed()
        composeTestRule.onNodeWithTag("capture_shutter_button").assertDoesNotExist()
    }

    @Test
    fun recentCaptures_originAwareBackNavigation_returnsToGalleryThenCamera() {
        val snap = seedSnap("Origin Test Snap")
        composeTestRule.waitForIdle()

        // 1. Open Recent Captures from Camera
        composeTestRule.onNodeWithTag("open_recent_snaps_button").performClick()
        waitForRecentCapturesList()
        composeTestRule.onNodeWithTag("saved_snap_card_${snap.id}").assertIsDisplayed()

        // 2. Tap card -> Opens Annotation Studio with non-destructive layers
        composeTestRule.onNodeWithTag("saved_snap_card_${snap.id}").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            runCatching {
                composeTestRule.onNodeWithTag("captured_frame_canvas").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        // 3. System Back from Annotation Studio -> Returns to Recent Captures (not Camera!)
        composeTestRule.runOnUiThread {
            composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("recent_captures_list").assertIsDisplayed()

        // 4. Circular Back button -> Returns cleanly to Camera Viewfinder
        composeTestRule.onNodeWithTag("recent_captures_back_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("capture_shutter_button").assertIsDisplayed()
    }

    @Test
    // Two-column phone width (SCREEN_SPECS §3.3): at the 320x470dp default the grid is a single column of
    // tall photo cards, so the second card / footer actions would sit below the fold.
    @Config(qualifiers = "w360dp-h740dp")
    fun recentCaptures_undoDelete_and_emptyStateBackToCamera_workReliably() {
        val snap = seedSnap("Undo Delete Snap")
        composeTestRule.waitForIdle()

        // Open Recent Captures and tap Delete on the snap
        composeTestRule.onNodeWithTag("open_recent_snaps_button").performClick()
        waitForRecentCapturesList()
        composeTestRule.onNodeWithTag("saved_snap_card_${snap.id}").assertIsDisplayed()

        composeTestRule.onNodeWithTag("delete_snap_card_${snap.id}").performClick()
        composeTestRule.waitForIdle()

        // Card hides immediately and Undo snackbar is offered
        composeTestRule.onNodeWithTag("saved_snap_card_${snap.id}").assertDoesNotExist()
        composeTestRule.onNodeWithText("UNDO").assertIsDisplayed()

        // Tapping UNDO restores the card intact
        composeTestRule.onNodeWithText("UNDO").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            runCatching {
                composeTestRule.onNodeWithTag("saved_snap_card_${snap.id}").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
        composeTestRule.onNodeWithTag("saved_snap_card_${snap.id}").assertIsDisplayed()

        // Deleting again and verifying empty-state CTA returns cleanly to Camera Viewfinder
        composeTestRule.onNodeWithTag("delete_snap_card_${snap.id}").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("recent_captures_empty_camera_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("recent_captures_empty_camera_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("capture_shutter_button").assertIsDisplayed()
    }

    @Test
    fun cameraViewfinder_zoomStatePersistsAcrossRecentCapturesRoundTrip() {
        waitForCameraBound()
        composeTestRule.onNodeWithTag("zoom_option_2_0x").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("zoom_option_2_0x").assertIsSelected()

        composeTestRule.onNodeWithTag("open_recent_snaps_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("recent_captures_back_button").performClick()
        waitForCameraBound()

        composeTestRule.onNodeWithTag("zoom_option_2_0x").assertIsSelected()
    }

    @Test
    fun recentCaptures_cleanUi_omitsTechnicalLayerJargon() {
        val snap = seedSnap("Clean Card Shot")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("open_recent_snaps_button").performClick()
        waitForRecentCapturesList()

        composeTestRule.onNodeWithText("1 SAVED PHOTO").assertIsDisplayed()
        composeTestRule.onNodeWithTag("saved_snap_card_${snap.id}").assertIsDisplayed()

        composeTestRule.onNodeWithText("NON-DESTRUCTIVE LAYERS", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("Editable Layers", substring = true).assertDoesNotExist()
    }

    @Test
    fun recentCaptures_preservesScrollOnReEdit_andResetsToTopAfterSavingNewSnap() {
        val seeded = (1..14).map { idx -> seedSnap("Gallery Item $idx") }
        val oldestSnap = seeded.first() // At bottom of list (index 13)
        composeTestRule.waitForIdle()

        // 1. Open Recent Captures and scroll down to the bottom item
        composeTestRule.onNodeWithTag("open_recent_snaps_button").performClick()
        waitForRecentCapturesList()
        composeTestRule
            .onNodeWithTag("recent_captures_list")
            .performScrollToNode(hasTestTag("saved_snap_card_${oldestSnap.id}"))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("saved_snap_card_${oldestSnap.id}").assertIsDisplayed()

        // 2. Tap an existing snap and return via System Back -> scroll stays preserved
        composeTestRule.onNodeWithTag("saved_snap_card_${oldestSnap.id}").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            runCatching {
                composeTestRule.onNodeWithTag("captured_frame_canvas").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
        composeTestRule.runOnUiThread {
            composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("saved_snap_card_${oldestSnap.id}").assertIsDisplayed()

        // 3. Return to Camera, capture & save a brand-new snap
        composeTestRule.onNodeWithTag("recent_captures_back_button").performClick()
        waitForCameraBound()
        composeTestRule.onNodeWithTag("capture_shutter_button").performClick()
        waitForStudioCanvas()
        composeTestRule.onNodeWithTag("on_image_text_input").performTextInput("Brand New Top Capture")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("save_snap_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            runCatching {
                composeTestRule.onNodeWithTag("saved_confirmation_banner").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        // 4. Return to Camera and open Recent Captures -> scroll MUST reset to top showing the brand-new capture
        composeTestRule.onNodeWithTag("retake_photo_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("open_recent_snaps_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            runCatching {
                composeTestRule.onNodeWithText("Brand New Top Capture").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
        composeTestRule.onNodeWithText("Brand New Top Capture").assertIsDisplayed()
    }

    @Test
    fun cameraViewfinder_flashToggleCyclesOffOnAutoOff_andUpdatesAccessibilityState() {
        waitForCameraBound()
        val flashButton = composeTestRule.onNodeWithTag("toggle_flash_button")

        // Initial state: Off and enabled on rear lens
        flashButton.assertIsEnabled()
        flashButton.assertContentDescriptionEquals("Flash off")

        // Tap 1: Off -> On (shutter flash)
        flashButton.performClick()
        composeTestRule.waitForIdle()
        flashButton.assertContentDescriptionEquals("Flash on")
        composeTestRule.onNodeWithText("FLASH: ON").assertIsDisplayed()

        // Tap 2: On -> Auto
        flashButton.performClick()
        composeTestRule.waitForIdle()
        flashButton.assertContentDescriptionEquals("Flash auto")
        composeTestRule.onNodeWithText("FLASH: AUTO").assertIsDisplayed()

        // Tap 3: Auto -> Off
        flashButton.performClick()
        composeTestRule.waitForIdle()
        flashButton.assertContentDescriptionEquals("Flash off")
        composeTestRule.onNodeWithText("FLASH: OFF").assertIsDisplayed()
    }

    @Test
    fun cameraViewfinder_frontCameraDisablesFlash_andPreservesRearPreferenceOnFlipBack() {
        waitForCameraBound()
        val flashButton = composeTestRule.onNodeWithTag("toggle_flash_button")
        val flipButton = composeTestRule.onNodeWithTag("switch_camera_lens_button")

        // Set rear camera flash to Auto (Off -> On -> Auto)
        flashButton.performClick()
        flashButton.performClick()
        composeTestRule.waitForIdle()
        flashButton.assertIsEnabled()
        flashButton.assertContentDescriptionEquals("Flash auto")

        // Flip to front camera (no LED flash unit) -> flash button disabled
        flipButton.performClick()
        composeTestRule.waitForIdle()
        flashButton.assertIsNotEnabled()
        flashButton.assertContentDescriptionEquals("Flash unavailable on this camera")

        // Flip back to rear camera -> flash button re-enabled and Auto preference preserved
        flipButton.performClick()
        composeTestRule.waitForIdle()
        flashButton.assertIsEnabled()
        flashButton.assertContentDescriptionEquals("Flash auto")
    }

    @Test
    fun cameraViewfinder_aspectRatioToggleCyclesAllFourRatios_andCapturedOutputMatchesSelectedRatio() {
        val ratioButton = composeTestRule.onNodeWithTag("toggle_aspect_ratio_button")

        // Default is 4:3
        ratioButton.assertIsDisplayed()
        ratioButton.assertContentDescriptionEquals("Aspect ratio 4:3")

        // Tap 1: 4:3 -> 16:9
        ratioButton.performClick()
        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            runCatching {
                ratioButton.assertContentDescriptionEquals("Aspect ratio 16:9")
                true
            }.getOrDefault(false)
        }
        composeTestRule.onNodeWithText("RATIO: 16:9").assertIsDisplayed()

        // Tap 2: 16:9 -> 1:1
        ratioButton.performClick()
        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            runCatching {
                ratioButton.assertContentDescriptionEquals("Aspect ratio 1:1")
                true
            }.getOrDefault(false)
        }
        composeTestRule.onNodeWithText("RATIO: 1:1").assertIsDisplayed()

        // Capture while 1:1 is active and save -> saved snap dimensions MUST be square (1:1)
        waitForCameraBound()
        composeTestRule.onNodeWithTag("capture_shutter_button").performClick()
        waitForStudioCanvas()
        composeTestRule.onNodeWithTag("save_snap_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            runCatching {
                composeTestRule.onNodeWithTag("saved_confirmation_banner").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        val savedSquare = runBlocking { snapRepository.snaps.first().first() }
        val squareRatio = savedSquare.width.toFloat() / savedSquare.height.toFloat()
        assertEquals(1f, squareRatio, 0.02f)

        // Return to camera -> Tap 3: 1:1 -> Full, Tap 4: Full -> 4:3
        composeTestRule.onNodeWithTag("retake_photo_button").performClick()
        composeTestRule.waitForIdle()

        ratioButton.performClick()
        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            runCatching {
                ratioButton.assertContentDescriptionEquals("Aspect ratio Full")
                true
            }.getOrDefault(false)
        }
        composeTestRule.onNodeWithText("RATIO: FULL").assertIsDisplayed()

        ratioButton.performClick()
        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            runCatching {
                ratioButton.assertContentDescriptionEquals("Aspect ratio 4:3")
                true
            }.getOrDefault(false)
        }
    }
}
