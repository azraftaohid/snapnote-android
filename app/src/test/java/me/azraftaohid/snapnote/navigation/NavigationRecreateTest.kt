package me.azraftaohid.snapnote.navigation

import android.Manifest
import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import kotlinx.coroutines.runBlocking
import me.azraftaohid.snapnote.MainActivity
import me.azraftaohid.snapnote.core.common.AppResult
import me.azraftaohid.snapnote.core.data.SettingsRepository
import me.azraftaohid.snapnote.core.data.SnapRepository
import me.azraftaohid.snapnote.core.model.AnnotationDoc
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.NormalizedPoint
import me.azraftaohid.snapnote.core.model.PostCaptureBehavior
import me.azraftaohid.snapnote.core.model.SketchStroke
import me.azraftaohid.snapnote.core.model.TextOverlayItem
import me.azraftaohid.snapnote.core.rendering.AnnotationRenderer
import me.azraftaohid.snapnote.feature.camera.CameraBindState
import me.azraftaohid.snapnote.feature.camera.FakeCameraSessionController
import org.junit.After
import org.junit.Assert.assertEquals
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
class NavigationRecreateTest {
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
    lateinit var annotationRenderer: AnnotationRenderer

    @Inject
    lateinit var fakeCameraController: FakeCameraSessionController

    @Before
    fun setUp() {
        hiltRule.inject()
        runBlocking {
            snapRepository.clearAllSnaps()
            settingsRepository.resetToDefaults()
        }
    }

    @After
    fun tearDown() {
        runBlocking {
            fakeCameraController.reset()
            snapRepository.clearAllSnaps()
            settingsRepository.resetToDefaults()
        }
    }

    @Test
    fun backStack_cameraCapturesStudioSettings_survivesRecreateAndPopsInOrder() {
        val snap =
            runBlocking {
                val base = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888)
                val doc =
                    AnnotationDoc(
                        textOverlays =
                            listOf(
                                TextOverlayItem(
                                    id = "t1",
                                    text = "Recreate Test",
                                    normalizedX = 0.5f,
                                    normalizedY = 0.5f,
                                ),
                            ),
                        strokes =
                            listOf(
                                SketchStroke(
                                    id = "s1",
                                    points = listOf(NormalizedPoint(0.2f, 0.2f), NormalizedPoint(0.8f, 0.8f)),
                                    colorArgb = 0xFFFF8A2B.toInt(),
                                    strokeWidthDp = 6f,
                                    brushType = BrushType.INK_PEN,
                                ),
                            ),
                    )
                val rendered = annotationRenderer.renderToBitmap(baseBitmap = base, doc = doc, stamp = null)
                try {
                    val result =
                        snapRepository.saveSnap(
                            baseFileWriter = { out -> base.compress(Bitmap.CompressFormat.JPEG, 90, out) },
                            renderFileWriter = { out -> rendered.compress(Bitmap.CompressFormat.JPEG, 92, out) },
                            width = rendered.width,
                            height = rendered.height,
                            caption = "Recreate Test",
                            annotations = doc,
                        )
                    (result as AppResult.Success).value
                } finally {
                    rendered.recycle()
                    base.recycle()
                }
            }
        composeTestRule.waitForIdle()

        // Camera -> Captures -> Studio -> Settings
        composeTestRule.onNodeWithTag("open_recent_snaps_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            runCatching {
                composeTestRule.onNodeWithTag("saved_snap_card_${snap.id}").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
        composeTestRule.onNodeWithTag("saved_snap_card_${snap.id}").assertIsDisplayed().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            runCatching {
                composeTestRule.onNodeWithTag("studio_overflow_button").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
        composeTestRule.onNodeWithTag("studio_overflow_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editor_settings_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_list").assertIsDisplayed()

        // Recreate Activity -> Settings remains top of back stack
        composeTestRule.activityRule.scenario.recreate()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_list").assertIsDisplayed()

        // Pop Settings -> Studio
        composeTestRule.onNodeWithTag("settings_back_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("studio_overflow_button").assertIsDisplayed()

        // Pop Studio -> Captures
        composeTestRule.runOnUiThread {
            composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("recent_captures_list").assertIsDisplayed()

        // Pop Captures -> Camera
        composeTestRule.onNodeWithTag("recent_captures_back_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("capture_shutter_button").assertIsDisplayed()
    }

    @Test
    fun studio_backDismissesActiveTextEditBeforePoppingToCamera() {
        runBlocking {
            settingsRepository.updatePostCaptureBehavior(PostCaptureBehavior.INSTANT_TEXT)
        }
        composeTestRule.waitForIdle()

        // Capture frame -> opens Studio with active text editing
        composeTestRule.waitForIdle()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            fakeCameraController.sessionState.value.bindState == CameraBindState.Bound
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("capture_shutter_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            runCatching {
                composeTestRule.onNodeWithTag("captured_frame_canvas").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
        composeTestRule.onNodeWithTag("on_image_text_input").assertIsDisplayed()

        // First Back dismisses active text edit while staying in Studio
        composeTestRule.runOnUiThread {
            composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("on_image_text_input").assertDoesNotExist()
        composeTestRule.onNodeWithTag("captured_frame_canvas").assertIsDisplayed()

        // Second Back pops Studio back to Camera
        composeTestRule.runOnUiThread {
            composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("capture_shutter_button").assertIsDisplayed()
    }

    @Test
    fun mainActivity_usesDarkObsidianWindowBackground() {
        var windowBgColor: Int? = null
        composeTestRule.activityRule.scenario.onActivity { activity ->
            val bg = activity.window.decorView.background
            assertTrue("Expected ColorDrawable window background, got $bg", bg is ColorDrawable)
            windowBgColor = (bg as ColorDrawable).color
        }
        assertEquals(Color.parseColor("#0D0F14"), windowBgColor)
    }
}
