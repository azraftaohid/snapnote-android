package me.azraftaohid.snapnote.feature.camera

import android.Manifest
import android.app.Application
import android.os.Looper
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import kotlinx.coroutines.runBlocking
import me.azraftaohid.snapnote.MainActivity
import me.azraftaohid.snapnote.core.data.SettingsRepository
import me.azraftaohid.snapnote.core.data.SnapRepository
import me.azraftaohid.snapnote.core.model.CameraAspectRatio
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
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
class CameraPortraitZoomPlacementTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var fakeCameraController: FakeCameraSessionController

    @Inject
    lateinit var settingsRepository: SettingsRepository

    @Inject
    lateinit var snapRepository: SnapRepository

    @Before
    fun setUp() {
        hiltRule.inject()
        fakeCameraController.reset()
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.CAMERA)
        runBlocking {
            settingsRepository.resetToDefaults()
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

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun tallPortrait_allAspectRatios_zoomPillStaysInsideFrameAndClearOfControls() {
        for (ratio in CameraAspectRatio.entries) {
            assertZoomPillPlacement(ratio = ratio, showWorkflowHints = false)
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun tallPortrait_4x3WithWorkflowHints_zoomPillStaysInsideFrameAndAboveHints() {
        assertZoomPillPlacement(ratio = CameraAspectRatio.RATIO_4_3, showWorkflowHints = true)
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun shortPortrait_allAspectRatios_zoomPillStaysInsideFrameAndClearOfControls() {
        for (ratio in CameraAspectRatio.entries) {
            assertZoomPillPlacement(ratio = ratio, showWorkflowHints = false)
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun shortPortrait_4x3WithWorkflowHints_zoomPillStaysInsideFrameAndAboveHints() {
        assertZoomPillPlacement(ratio = CameraAspectRatio.RATIO_4_3, showWorkflowHints = true)
    }

    private fun assertZoomPillPlacement(
        ratio: CameraAspectRatio,
        showWorkflowHints: Boolean,
    ) {
        runBlocking {
            settingsRepository.updateCameraAspectRatio(ratio)
            settingsRepository.updateShowWorkflowHints(showWorkflowHints)
        }
        fakeCameraController.reset()

        composeTestRule.activityRule.scenario.recreate()
        composeTestRule.waitForIdle()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            fakeCameraController.sessionState.value.bindState == CameraBindState.Bound
        }
        composeTestRule.waitForIdle()

        val frameBounds =
            composeTestRule
                .onNodeWithTag("viewfinder_frame_container")
                .assertIsDisplayed()
                .fetchSemanticsNode()
                .boundsInRoot
        val pillBounds =
            composeTestRule
                .onNodeWithTag("zoom_toggle_pill")
                .assertIsDisplayed()
                .fetchSemanticsNode()
                .boundsInRoot

        val tolerancePx = 1f
        assertTrue(
            "[$ratio hints=$showWorkflowHints] pill left (${pillBounds.left}) < frame left (${frameBounds.left})",
            pillBounds.left >= frameBounds.left - tolerancePx,
        )
        assertTrue(
            "[$ratio hints=$showWorkflowHints] pill right (${pillBounds.right}) > frame right (${frameBounds.right})",
            pillBounds.right <= frameBounds.right + tolerancePx,
        )
        assertTrue(
            "[$ratio hints=$showWorkflowHints] pill top (${pillBounds.top}) < frame top (${frameBounds.top})",
            pillBounds.top >= frameBounds.top - tolerancePx,
        )
        assertTrue(
            "[$ratio hints=$showWorkflowHints] pill bottom (${pillBounds.bottom}) > frame bottom (${frameBounds.bottom})",
            pillBounds.bottom <= frameBounds.bottom + tolerancePx,
        )

        val lowerControlTags =
            buildList {
                add("post_capture_mode_rail")
                add("capture_shutter_button")
                add("switch_camera_lens_button")
                add("open_recent_snaps_button")
                if (showWorkflowHints) {
                    add("camera_workflow_hint_pill")
                }
            }
        for (tag in lowerControlTags) {
            val controlBounds =
                composeTestRule
                    .onNodeWithTag(tag)
                    .assertIsDisplayed()
                    .fetchSemanticsNode()
                    .boundsInRoot
            assertTrue(
                "[$ratio hints=$showWorkflowHints] pill bottom (${pillBounds.bottom}) overlaps $tag top (${controlBounds.top})",
                pillBounds.bottom <= controlBounds.top - 1f,
            )
        }

        // Import now lives in the top HUD: it must sit fully above the floating zoom pill.
        val importBounds =
            composeTestRule
                .onNodeWithTag("import_photo_button")
                .assertIsDisplayed()
                .fetchSemanticsNode()
                .boundsInRoot
        assertTrue(
            "[$ratio hints=$showWorkflowHints] import bottom (${importBounds.bottom}) overlaps pill top (${pillBounds.top})",
            importBounds.bottom <= pillBounds.top - 1f,
        )

        composeTestRule
            .onNodeWithTag("zoom_option_1_0x")
            .assertIsDisplayed()
            .assertTouchSizeAtLeast(48.dp)
        composeTestRule
            .onNodeWithTag("zoom_option_2_0x")
            .assertIsDisplayed()
            .assertTouchSizeAtLeast(48.dp)
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("zoom_option_2_0x").assertIsSelected()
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
