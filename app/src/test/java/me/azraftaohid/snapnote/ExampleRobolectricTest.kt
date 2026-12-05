package me.azraftaohid.snapnote

import android.Manifest
import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.os.Looper
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.test.core.app.ApplicationProvider
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.CameraAspectRatio
import me.azraftaohid.snapnote.core.model.NormalizedPoint
import me.azraftaohid.snapnote.core.model.PostCaptureBehavior
import me.azraftaohid.snapnote.core.model.SavedSnapItem
import me.azraftaohid.snapnote.core.model.SketchStroke
import me.azraftaohid.snapnote.core.model.TextOverlayItem
import me.azraftaohid.snapnote.data.SnapNoteRepository
import me.azraftaohid.snapnote.feature.camera.CameraBindState
import me.azraftaohid.snapnote.feature.camera.FakeCameraSessionController
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApplication::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ExampleRobolectricTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val grantCameraPermissionRule = object : ExternalResource() {
        override fun before() {
            val app = ApplicationProvider.getApplicationContext<Application>()
            Shadows.shadowOf(app).grantPermissions(Manifest.permission.CAMERA)
        }
    }

    @get:Rule(order = 2)
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var snapNoteRepository: SnapNoteRepository

    @Inject
    lateinit var fakeCameraController: FakeCameraSessionController

    private fun repo(): SnapNoteRepository = snapNoteRepository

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

    @Before
    fun setUp() {
        hiltRule.inject()
        runBlocking {
            repo().clearAllSavedSnaps()
            repo().updatePostCaptureBehavior(PostCaptureBehavior.INSTANT_TEXT)
            repo().updateCameraAspectRatio(CameraAspectRatio.RATIO_4_3)
        }
    }

    @After
    fun tearDown() = runBlocking {
        fakeCameraController.reset()
        repo().clearAllSavedSnaps()
        repo().updatePostCaptureBehavior(PostCaptureBehavior.INSTANT_TEXT)
        repo().updateCameraAspectRatio(CameraAspectRatio.RATIO_4_3)
    }

    private fun seedSnap(caption: String): SavedSnapItem = runBlocking {
        val base = Bitmap.createBitmap(320, 420, Bitmap.Config.ARGB_8888)
        repo().renderAndSaveSnap(
            baseBitmap = base,
            strokes = listOf(
                SketchStroke(
                    id = "s_$caption",
                    points = listOf(NormalizedPoint(0.2f, 0.2f), NormalizedPoint(0.8f, 0.8f)),
                    colorArgb = 0xFFFF8A2B.toInt(),
                    strokeWidthDp = 6f,
                    brushType = BrushType.INK_PEN
                )
            ),
            textOverlays = listOf(
                TextOverlayItem(
                    id = "t_$caption",
                    text = caption,
                    normalizedX = 0.5f,
                    normalizedY = 0.5f
                )
            ),
            stampTimestamp = true
        )
    }

    @Test
    fun appName_and_captureToInstantTextFlow_worksImmediately() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("SnapNote Camera", appName)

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
        composeTestRule.onNodeWithTag("on_image_text_input")
            .performTextInput("Sunlit Espresso Corner")
        composeTestRule.waitForIdle()

        // 4. Switch to Freehand Sketch tab and verify brush tools are shown
        composeTestRule.onNodeWithTag("mode_tab_sketch").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editor_brush_type_ink_pen").assertIsDisplayed()
    }

    @Test
    fun repository_nonDestructiveSave_and_thumbnailCache_workReliability() = runBlocking {
        val repository = repo()

        repository.updatePostCaptureBehavior(PostCaptureBehavior.FREEHAND_SKETCH)
        val updated = repository.settingsFlow.first()
        assertEquals(PostCaptureBehavior.FREEHAND_SKETCH, updated.postCaptureBehavior)

        val base = Bitmap.createBitmap(400, 500, Bitmap.Config.ARGB_8888)
        val strokes = listOf(
            SketchStroke(
                id = "s1",
                points = listOf(NormalizedPoint(0.2f, 0.2f), NormalizedPoint(0.8f, 0.8f)),
                colorArgb = 0xFFFF8A2B.toInt(),
                strokeWidthDp = 6f,
                brushType = BrushType.ARROW_CALLOUT
            )
        )
        val texts = listOf(
            TextOverlayItem(
                id = "t1",
                text = "Annotated Frame",
                normalizedX = 0.5f,
                normalizedY = 0.5f
            )
        )

        val savedItem = repository.renderAndSaveSnap(
            baseBitmap = base,
            strokes = strokes,
            textOverlays = texts,
            stampTimestamp = true
        )
        assertNotNull(savedItem)
        assertTrue(savedItem.baseFilePath.isNotBlank())
        assertEquals(1, savedItem.textOverlays.size)
        assertEquals("Annotated Frame", savedItem.textOverlays.first().text)
        assertEquals(1, savedItem.strokes.size)

        val loadedBase = repository.loadBaseBitmapForSnap(savedItem)
        assertNotNull(loadedBase)
        assertEquals(400, loadedBase?.width)
        assertEquals(500, loadedBase?.height)

        val decodedThumb = repository.getThumbnailBitmap(savedItem.filePath)
        assertNotNull(decodedThumb)
        // Synchronous cache lookup must return the hot bitmap immediately without disk I/O
        val cachedSync = repository.getCachedThumbnail(savedItem.filePath)
        assertNotNull(cachedSync)
    }

    @Test
    fun recentCaptures_swipeDownAtTop_neverDismissesGallery() {
        val first = seedSnap("First Studio Shot")
        val second = seedSnap("Second Studio Shot")
        composeTestRule.waitForIdle()

        // Open full-screen Recent Captures gallery
        composeTestRule.onNodeWithTag("open_recent_snaps_button").performClick()
        composeTestRule.waitForIdle()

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
        composeTestRule.waitForIdle()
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
    fun recentCaptures_undoDelete_and_emptyStateBackToCamera_workReliably() {
        val snap = seedSnap("Undo Delete Snap")
        composeTestRule.waitForIdle()

        // Open Recent Captures and tap Delete on the snap
        composeTestRule.onNodeWithTag("open_recent_snaps_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("saved_snap_card_${snap.id}").assertIsDisplayed()

        composeTestRule.onNodeWithTag("delete_snap_card_${snap.id}").performClick()
        composeTestRule.waitForIdle()

        // Card hides immediately and Undo snackbar is offered
        composeTestRule.onNodeWithTag("saved_snap_card_${snap.id}").assertDoesNotExist()
        composeTestRule.onNodeWithText("UNDO").assertIsDisplayed()

        // Tapping UNDO restores the card intact
        composeTestRule.onNodeWithText("UNDO").performClick()
        composeTestRule.waitForIdle()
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
        composeTestRule.waitForIdle()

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
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("recent_captures_list").performScrollToIndex(13)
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
        composeTestRule.waitForIdle()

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

        val savedSquare = repo().savedSnaps.value.first()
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
