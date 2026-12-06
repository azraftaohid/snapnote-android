package me.azraftaohid.snapnote.feature.camera

import android.Manifest
import android.app.Application
import android.os.Looper
import android.view.Surface
import androidx.activity.compose.setContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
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
import kotlinx.coroutines.runBlocking
import me.azraftaohid.snapnote.MainActivity
import me.azraftaohid.snapnote.core.data.SettingsRepository
import me.azraftaohid.snapnote.core.data.SnapRepository
import me.azraftaohid.snapnote.core.designsystem.SnapNoteTheme
import me.azraftaohid.snapnote.core.model.CameraAspectRatio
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
        for (tag in tags) {
            composeTestRule
                .onNodeWithTag(tag)
                .assertIsDisplayed()
                .assertTouchSizeAtLeast(48.dp)
        }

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
                "post_capture_mode_pill",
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
