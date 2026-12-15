package me.azraftaohid.snapnote.feature.camera

import android.Manifest
import android.app.Application
import android.os.Looper
import androidx.activity.compose.setContent
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertHasClickAction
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
import me.azraftaohid.snapnote.core.designsystem.SnapNoteTheme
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
@Config(sdk = [35], qualifiers = "land", application = HiltTestApplication::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CameraScreenLandscapeTest {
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
        grantCameraPermission()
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

    private fun grantCameraPermission() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.CAMERA)
    }

    private fun revokeCameraPermission() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).denyPermissions(Manifest.permission.CAMERA)
    }

    @Test
    fun landscapeCamera_controlsDoNotOverlapOrClip_meet48dp_andSurviveRecreate() {
        composeTestRule.activityRule.scenario.recreate()
        composeTestRule.waitForIdle()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            fakeCameraController.sessionState.value.bindState == CameraBindState.Bound
        }
        composeTestRule.waitForIdle()

        val rootBounds = composeTestRule.onNodeWithTag("viewfinder_frame_container").fetchSemanticsNode()
        val displayMetrics = ApplicationProvider.getApplicationContext<Application>().resources.displayMetrics
        val viewportWidthPx = displayMetrics.widthPixels.toFloat()
        val viewportHeightPx = displayMetrics.heightPixels.toFloat()

        assertTrue("Expected landscape viewport ($viewportWidthPx x $viewportHeightPx)", viewportWidthPx > viewportHeightPx)
        assertTrue(rootBounds.boundsInRoot.width > 0f && rootBounds.boundsInRoot.height > 0f)

        val controlTags =
            listOf(
                "post_capture_mode_pill",
                "toggle_aspect_ratio_button",
                "toggle_flash_button",
                "open_settings_button",
                "zoom_option_1_0x",
                "zoom_option_2_0x",
                "import_photo_button",
                "capture_shutter_button",
                "switch_camera_lens_button",
                "open_recent_snaps_button",
            )

        val controlRects =
            controlTags.map { tag ->
                val node =
                    composeTestRule
                        .onNodeWithTag(tag)
                        .assertIsDisplayed()
                        .assertTouchSizeAtLeast(48.dp)
                        .fetchSemanticsNode()
                val b = node.boundsInRoot
                assertTrue("$tag left (${b.left}) < 0", b.left >= -0.5f)
                assertTrue("$tag top (${b.top}) < 0", b.top >= -0.5f)
                assertTrue("$tag right (${b.right}) > $viewportWidthPx", b.right <= viewportWidthPx + 0.5f)
                assertTrue("$tag bottom (${b.bottom}) > $viewportHeightPx", b.bottom <= viewportHeightPx + 0.5f)
                tag to b
            }

        // Verify no pair of interactive controls overlaps in landscape
        for (i in controlRects.indices) {
            for (j in i + 1 until controlRects.size) {
                val (tagA, rectA) = controlRects[i]
                val (tagB, rectB) = controlRects[j]
                val intersects =
                    rectA.left < rectB.right - 1f &&
                        rectA.right > rectB.left + 1f &&
                        rectA.top < rectB.bottom - 1f &&
                        rectA.bottom > rectB.top + 1f
                assertTrue("Controls $tagA ($rectA) and $tagB ($rectB) overlap in landscape", !intersects)
            }
        }

        // Compact landscape mode pill cycles the post-capture mode and announces the active one.
        composeTestRule.onNodeWithTag("post_capture_mode_pill").assertContentDescriptionEquals("After capture: Text")
        composeTestRule.onNodeWithTag("post_capture_mode_pill").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            runCatching {
                composeTestRule
                    .onNodeWithTag("post_capture_mode_pill")
                    .assertContentDescriptionEquals("After capture: Sketch")
                true
            }.getOrDefault(false)
        }
        composeTestRule
            .onNodeWithTag("open_recent_snaps_button")
            .assertContentDescriptionEquals("Recent Captures")
        composeTestRule
            .onNodeWithTag("switch_camera_lens_button")
            .assertContentDescriptionEquals("Switch Camera Lens")

        // Verify TalkBack semantics & state survival across recreate() in landscape
        composeTestRule.onNodeWithTag("capture_shutter_button").assertContentDescriptionEquals("Capture Photo")
        composeTestRule.onNodeWithTag("zoom_option_2_0x").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("zoom_option_2_0x").assertIsSelected()

        composeTestRule.activityRule.scenario.recreate()
        composeTestRule.waitForIdle()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            fakeCameraController.sessionState.value.bindState == CameraBindState.Bound
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("zoom_option_2_0x").assertIsSelected()
    }

    @Test
    fun landscapePermissionAndBindErrorCards_fitWithinViewportWithoutClipping() {
        revokeCameraPermission()
        composeTestRule.activityRule.scenario.recreate()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("camera_permission_card").assertIsDisplayed()
        composeTestRule
            .onNodeWithTag("grant_camera_permission_button")
            .assertIsDisplayed()
            .assertTouchSizeAtLeast(48.dp)

        // Also verify permanent-denial state ("open_app_settings_button") fits without clipping in landscape
        composeTestRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                SnapNoteTheme {
                    CameraScreen(
                        uiState =
                            CameraUiState(
                                permissionStatus = CameraPermissionStatus.PERMANENTLY_DENIED,
                                hasRequestedCameraPermission = true,
                            ),
                        onPreviewViewAvailable = {},
                        onRequestPermission = {},
                        onOpenAppSettings = {},
                        onRetryBind = {},
                        onToggleLens = {},
                        onCycleFlashMode = {},
                        onCycleAspectRatio = {},
                        onSelectZoom = {},
                        onTapToFocus = { _, _ -> },
                        onCapturePhoto = { _, _ -> },
                        onImportPhoto = {},
                        onOpenSettings = {},
                        onSelectPostCaptureMode = {},
                        onCyclePostCaptureMode = {},
                        onOpenRecentCaptures = {},
                        onSnackbarHandled = {},
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("camera_permission_card").assertIsDisplayed()
        composeTestRule
            .onNodeWithTag("open_app_settings_button")
            .assertIsDisplayed()
            .assertTouchSizeAtLeast(48.dp)

        grantCameraPermission()
        fakeCameraController.shouldFailNextBind = true
        composeTestRule.activityRule.scenario.recreate()
        composeTestRule.waitForIdle()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            runCatching {
                composeTestRule.onNodeWithTag("retry_camera_bind_button").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
        composeTestRule.onNodeWithTag("camera_bind_error_card").assertIsDisplayed()
        composeTestRule
            .onNodeWithTag("retry_camera_bind_button")
            .assertTouchSizeAtLeast(48.dp)
            .assertHasClickAction()
    }

    @Test
    @Config(qualifiers = "w640dp-h360dp-land")
    fun landscapeCamera_allAspectRatios_zoomPillStaysInsideViewfinderFrame() {
        for (ratio in CameraAspectRatio.entries) {
            runBlocking {
                settingsRepository.updateCameraAspectRatio(ratio)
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
                "[$ratio] pill left (${pillBounds.left}) < frame left (${frameBounds.left})",
                pillBounds.left >= frameBounds.left - tolerancePx,
            )
            assertTrue(
                "[$ratio] pill right (${pillBounds.right}) > frame right (${frameBounds.right})",
                pillBounds.right <= frameBounds.right + tolerancePx,
            )
            assertTrue(
                "[$ratio] pill top (${pillBounds.top}) < frame top (${frameBounds.top})",
                pillBounds.top >= frameBounds.top - tolerancePx,
            )
            assertTrue(
                "[$ratio] pill bottom (${pillBounds.bottom}) > frame bottom (${frameBounds.bottom})",
                pillBounds.bottom <= frameBounds.bottom + tolerancePx,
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
