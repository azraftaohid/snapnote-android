package me.azraftaohid.snapnote.feature.camera

import android.Manifest
import android.app.Application
import android.os.Looper
import android.view.Surface
import androidx.activity.compose.setContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import me.azraftaohid.snapnote.MainActivity
import me.azraftaohid.snapnote.core.data.SettingsRepository
import me.azraftaohid.snapnote.core.data.SnapRepository
import me.azraftaohid.snapnote.core.designsystem.SnapNoteTheme
import me.azraftaohid.snapnote.core.model.CameraAspectRatio
import me.azraftaohid.snapnote.core.model.PostCaptureBehavior
import me.azraftaohid.snapnote.core.model.SnapNoteSettings
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import javax.inject.Inject

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApplication::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CameraScreenTest {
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
    fun cameraControls_meet48dpTouchTargetsAndAccessibilitySemantics() {
        composeTestRule.activityRule.scenario.recreate()
        composeTestRule.waitForIdle()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            fakeCameraController.sessionState.value.bindState == CameraBindState.Bound
        }
        composeTestRule.waitForIdle()

        val tags =
            listOf(
                "post_capture_mode_instant_text",
                "post_capture_mode_freehand_sketch",
                "post_capture_mode_ask_every_time",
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
        for (tag in tags) {
            composeTestRule
                .onNodeWithTag(tag)
                .assertIsDisplayed()
                .assertTouchSizeAtLeast(48.dp)
        }

        // Icon-only deck controls keep their TalkBack labels now that the tiny captions are gone.
        composeTestRule.onNodeWithTag("import_photo_button").assertContentDescriptionEquals("Import Photo")
        composeTestRule.onNodeWithTag("switch_camera_lens_button").assertContentDescriptionEquals("Switch Camera Lens")
        composeTestRule
            .onNodeWithTag("open_recent_snaps_button")
            .assertContentDescriptionEquals("Recent Captures")
            .assertHasClickAction()
        composeTestRule.onNodeWithText("Flip").assertDoesNotExist()
        composeTestRule.onNodeWithText("Snaps").assertDoesNotExist()

        // Shutter retains contentDescription and adds stateDescription while capturing
        val gate = CompletableDeferred<Unit>()
        fakeCameraController.captureGate = gate
        composeTestRule.onNodeWithTag("capture_shutter_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            fakeCameraController.captureInvocations.isNotEmpty()
        }
        composeTestRule
            .onNodeWithTag("capture_shutter_button")
            .assertContentDescriptionEquals("Capture Photo")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Capturing photo"))
        gate.complete(Unit)
    }

    @Test
    fun cameraBindError_displaysRetryCta_andRecoversToBound() {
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

        composeTestRule
            .onNodeWithTag("retry_camera_bind_button")
            .assertTouchSizeAtLeast(48.dp)
        composeTestRule.onNodeWithTag("capture_shutter_button").assertIsNotEnabled()

        fakeCameraController.shouldFailNextBind = false
        composeTestRule.onNodeWithTag("retry_camera_bind_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            fakeCameraController.sessionState.value.bindState == CameraBindState.Bound
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("camera_bind_error_card").assertDoesNotExist()
        composeTestRule.onNodeWithTag("capture_shutter_button").assertIsEnabled()
    }

    @Test
    fun cameraState_survivesRecreate_preservingZoomAndFlash() {
        composeTestRule.activityRule.scenario.recreate()
        composeTestRule.waitForIdle()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            fakeCameraController.sessionState.value.bindState == CameraBindState.Bound
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("zoom_option_2_0x").performClick()
        composeTestRule.onNodeWithTag("toggle_flash_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("zoom_option_2_0x").assertIsSelected()
        composeTestRule.onNodeWithTag("toggle_flash_button").assertContentDescriptionEquals("Flash on")

        composeTestRule.activityRule.scenario.recreate()
        composeTestRule.waitForIdle()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            fakeCameraController.sessionState.value.bindState == CameraBindState.Bound
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("zoom_option_2_0x").assertIsSelected()
        composeTestRule.onNodeWithTag("toggle_flash_button").assertContentDescriptionEquals("Flash on")
    }

    @Test
    fun permissionDenied_showsPromptWithoutStockFallback_andAllowsImport() {
        revokeCameraPermission()
        composeTestRule.activityRule.scenario.recreate()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("camera_permission_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("studio_sample_viewfinder").assertDoesNotExist()
        composeTestRule.onNodeWithTag("capture_shutter_button").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("import_photo_button").assertIsEnabled()

        // Grant permission while backgrounded, then trigger ON_RESUME -> refreshes and binds camera
        composeTestRule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        grantCameraPermission()
        composeTestRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeTestRule.waitForIdle()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            fakeCameraController.sessionState.value.bindState == CameraBindState.Bound
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("camera_permission_card").assertDoesNotExist()
        composeTestRule.onNodeWithTag("capture_shutter_button").assertIsEnabled()
    }

    @Test
    fun permanentlyDeniedPermission_shows48dpOpenSettingsCta() {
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

        composeTestRule
            .onNodeWithTag("open_app_settings_button")
            .assertIsDisplayed()
            .assertTouchSizeAtLeast(48.dp)
        composeTestRule.onNodeWithText("Open Settings").assertIsDisplayed()
    }

    @Test
    fun coldStart_withPersistedWideAspectRatio_bindsCameraOnceWithWideBucket() {
        runBlocking {
            settingsRepository.updateCameraAspectRatio(CameraAspectRatio.RATIO_16_9)
        }
        fakeCameraController.reset()

        composeTestRule.activityRule.scenario.recreate()
        composeTestRule.waitForIdle()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            fakeCameraController.sessionState.value.bindState == CameraBindState.Bound
        }
        composeTestRule.waitForIdle()

        assertEquals(1, fakeCameraController.bindRequests.size)
        assertEquals(CameraSensorBucket.WIDE_16_9, fakeCameraController.bindRequests.single().sensorBucket)
    }

    @Test
    fun quarterTurnCaptureOrientation_rotatesHudContentInPlaceWithoutShiftingBounds_andForwardsOrientationOnShutter() {
        val controlTags =
            listOf(
                "capture_shutter_button",
                "zoom_toggle_pill",
                "zoom_option_1_0x",
                "zoom_option_2_0x",
                "toggle_flash_button",
                "toggle_aspect_ratio_button",
                "open_settings_button",
                "import_photo_button",
                "switch_camera_lens_button",
                "open_recent_snaps_button",
                "post_capture_mode_rail",
            )
        val rotatedContentTags =
            listOf(
                "capture_shutter_button",
                "zoom_option_1_0x",
                "zoom_option_2_0x",
                "toggle_flash_button",
                "toggle_aspect_ratio_button",
                "open_settings_button",
                "import_photo_button",
                "switch_camera_lens_button",
                "open_recent_snaps_button",
            )
        val unrotatedPillTags =
            listOf(
                "post_capture_mode_rail",
                "camera_workflow_hint_pill",
            )

        val boundUiState =
            CameraUiState(
                settings = SnapNoteSettings(showWorkflowHints = true),
                permissionStatus = CameraPermissionStatus.GRANTED,
                bindState = CameraBindState.Bound,
                canSwitchLens = true,
                hasFlashUnit = true,
                supportedZoomOptions = listOf(1f, 2f),
                selectedZoomRatio = 1f,
            )

        fun renderAndMeasure(
            orientation: CaptureOrientation,
            onCapture: (Float, CaptureOrientation) -> Unit = { _, _ -> },
        ): Map<String, Rect> {
            composeTestRule.activityRule.scenario.onActivity { activity ->
                activity.setContent {
                    SnapNoteTheme {
                        CameraScreen(
                            uiState = boundUiState,
                            captureOrientation = orientation,
                            onPreviewViewAvailable = {},
                            onRequestPermission = {},
                            onOpenAppSettings = {},
                            onRetryBind = {},
                            onToggleLens = {},
                            onCycleFlashMode = {},
                            onCycleAspectRatio = {},
                            onSelectZoom = {},
                            onTapToFocus = { _, _ -> },
                            onCapturePhoto = onCapture,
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
            return controlTags.associateWith { tag ->
                composeTestRule
                    .onNodeWithTag(tag)
                    .assertIsDisplayed()
                    .fetchSemanticsNode()
                    .boundsInRoot
            }
        }

        val boundsAt0 = renderAndMeasure(CaptureOrientation(Surface.ROTATION_0, Surface.ROTATION_0))

        var capturedOrientation: CaptureOrientation? = null
        val orientation90 = CaptureOrientation(Surface.ROTATION_90, Surface.ROTATION_0)
        val boundsAt90 =
            renderAndMeasure(orientation90) { _, orientation ->
                capturedOrientation = orientation
            }

        for (tag in controlTags) {
            assertEquals("Bounds changed for $tag under 90° HUD rotation", boundsAt0.getValue(tag), boundsAt90.getValue(tag))
        }

        for (tag in rotatedContentTags) {
            composeTestRule
                .onNodeWithTag(tag)
                .assert(SemanticsMatcher.expectValue(HudContentRotationKey, 90f))
        }
        for (tag in unrotatedPillTags) {
            composeTestRule
                .onNodeWithTag(tag)
                .assert(SemanticsMatcher.keyNotDefined(HudContentRotationKey))
        }

        composeTestRule.onNodeWithTag("capture_shutter_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(orientation90, capturedOrientation)
    }

    @Test
    fun postCaptureModeRail_selectsModeDirectly_andPersistsAcrossRecreate() {
        composeTestRule.activityRule.scenario.recreate()
        composeTestRule.waitForIdle()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            fakeCameraController.sessionState.value.bindState == CameraBindState.Bound
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("post_capture_mode_rail").assertIsDisplayed()
        composeTestRule
            .onNodeWithTag("post_capture_mode_instant_text")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
            .assertIsSelected()
        composeTestRule.onNodeWithTag("post_capture_mode_freehand_sketch").assertIsNotSelected()
        composeTestRule.onNodeWithTag("post_capture_mode_ask_every_time").assertIsNotSelected()

        composeTestRule.onNodeWithTag("post_capture_mode_freehand_sketch").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            runBlocking { settingsRepository.settings.first().postCaptureBehavior } ==
                PostCaptureBehavior.FREEHAND_SKETCH
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("post_capture_mode_freehand_sketch").assertIsSelected()
        composeTestRule.onNodeWithTag("post_capture_mode_instant_text").assertIsNotSelected()

        composeTestRule.onNodeWithTag("post_capture_mode_ask_every_time").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            runBlocking { settingsRepository.settings.first().postCaptureBehavior } ==
                PostCaptureBehavior.ASK_EVERY_TIME
        }

        composeTestRule.activityRule.scenario.recreate()
        composeTestRule.waitForIdle()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            runCatching {
                composeTestRule.onNodeWithTag("post_capture_mode_ask_every_time").assertIsSelected()
                true
            }.getOrDefault(false)
        }
        composeTestRule.onNodeWithTag("post_capture_mode_freehand_sketch").assertIsNotSelected()
    }

    @Test
    fun postCaptureModeRail_forwardsDirectSelectionForEachOption() {
        val selections = mutableListOf<PostCaptureBehavior>()
        composeTestRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                SnapNoteTheme {
                    CameraScreen(
                        uiState =
                            CameraUiState(
                                settings = SnapNoteSettings(postCaptureBehavior = PostCaptureBehavior.FREEHAND_SKETCH),
                                permissionStatus = CameraPermissionStatus.GRANTED,
                                bindState = CameraBindState.Bound,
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
                        onSelectPostCaptureMode = { selections += it },
                        onCyclePostCaptureMode = { error("Portrait must select modes directly, not cycle") },
                        onOpenRecentCaptures = {},
                        onSnackbarHandled = {},
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("post_capture_mode_freehand_sketch").assertIsSelected()
        composeTestRule.onNodeWithTag("post_capture_mode_ask_every_time").performClick()
        composeTestRule.onNodeWithTag("post_capture_mode_instant_text").performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf(PostCaptureBehavior.ASK_EVERY_TIME, PostCaptureBehavior.INSTANT_TEXT), selections)
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp")
    fun narrowViewport_collapsesImportToIconCircle_andTopHudControlsDoNotOverlap() {
        composeTestRule.activityRule.scenario.recreate()
        composeTestRule.waitForIdle()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            fakeCameraController.sessionState.value.bindState == CameraBindState.Bound
        }
        composeTestRule.waitForIdle()

        val hudTags =
            listOf(
                "import_photo_button",
                "toggle_aspect_ratio_button",
                "toggle_flash_button",
                "open_settings_button",
            )
        val rects =
            hudTags.map { tag ->
                tag to
                    composeTestRule
                        .onNodeWithTag(tag)
                        .assertIsDisplayed()
                        .assertTouchSizeAtLeast(48.dp)
                        .fetchSemanticsNode()
                        .boundsInRoot
            }
        val importNode = composeTestRule.onNodeWithTag("import_photo_button").fetchSemanticsNode()
        val importWidthDp = with(importNode.layoutInfo.density) { importNode.boundsInRoot.width.toDp() }
        assertTrue("Expected icon-only import (<= 48dp) at w320dp, was $importWidthDp", importWidthDp <= 48.dp + 0.5.dp)
        composeTestRule.onNodeWithTag("import_photo_button").assertContentDescriptionEquals("Import Photo")

        for (i in rects.indices) {
            for (j in i + 1 until rects.size) {
                val (tagA, a) = rects[i]
                val (tagB, b) = rects[j]
                assertTrue("$tagA ($a) overlaps $tagB ($b) at w320dp", a.right <= b.left + 1f || b.right <= a.left + 1f)
            }
        }
    }

    @Test
    fun recentSnapsThumbnail_showsCountBadgeAndKeepsSemantics_evenWhenRenderCannotLoad() {
        val renderFile = File(composeTestRule.activity.cacheDir, "camera_thumb_test.jpg")
        composeTestRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                SnapNoteTheme {
                    CameraScreen(
                        uiState =
                            CameraUiState(
                                permissionStatus = CameraPermissionStatus.GRANTED,
                                bindState = CameraBindState.Bound,
                                savedSnapCount = 12,
                                latestSnapRenderFile = renderFile,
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

        composeTestRule
            .onNodeWithTag("open_recent_snaps_button")
            .assertIsDisplayed()
            .assertContentDescriptionEquals("Recent Captures")
            .assertTouchSizeAtLeast(48.dp)
        composeTestRule.onNodeWithText("12").assertIsDisplayed()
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
