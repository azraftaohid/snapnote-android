package me.azraftaohid.snapnote.feature.studio

import android.Manifest
import android.app.Application
import android.os.Looper
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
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
import me.azraftaohid.snapnote.core.model.PostCaptureBehavior
import me.azraftaohid.snapnote.feature.camera.CameraBindState
import me.azraftaohid.snapnote.feature.camera.FakeCameraSessionController
import org.junit.After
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
@Config(sdk = [35], qualifiers = "land", application = HiltTestApplication::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StudioScreenLandscapeTest {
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

    private fun openStudioViaCapture() {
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
    fun landscapeStudio_placesSideDockBesideCanvas_meets48dp_andSurvivesRecreate() {
        openStudioViaCapture()

        val displayMetrics = ApplicationProvider.getApplicationContext<Application>().resources.displayMetrics
        val viewportWidthPx = displayMetrics.widthPixels.toFloat()
        val viewportHeightPx = displayMetrics.heightPixels.toFloat()
        assertTrue(viewportWidthPx > viewportHeightPx)

        val topBarTags =
            listOf(
                "retake_photo_button",
                "undo_button",
                "redo_button",
                "share_snap_button",
                "save_snap_button",
                "studio_overflow_button",
            )
        var prevRight = -1f
        topBarTags.forEach { tag ->
            val node =
                composeTestRule
                    .onNodeWithTag(tag)
                    .assertIsDisplayed()
                    .assertTouchSizeAtLeast(48.dp)
                    .fetchSemanticsNode()
            val b = node.boundsInRoot
            assertTrue("$tag right (${b.right}) exceeds viewport $viewportWidthPx", b.right <= viewportWidthPx + 0.5f)
            if (prevRight >= 0f) {
                assertTrue("$tag overlaps previous top bar item", b.left >= prevRight - 0.5f)
            }
            prevRight = b.right
        }

        // Canvas has generous landscape height beside the side tool dock (not crushed below bottom dock)
        val canvasBounds = composeTestRule.onNodeWithTag("captured_frame_canvas").fetchSemanticsNode().boundsInRoot
        val textTabBounds =
            composeTestRule
                .onNodeWithTag("mode_tab_text")
                .assertIsDisplayed()
                .assertTouchSizeAtLeast(48.dp)
                .fetchSemanticsNode()
                .boundsInRoot
        val sketchTabBounds =
            composeTestRule
                .onNodeWithTag("mode_tab_sketch")
                .assertIsDisplayed()
                .assertTouchSizeAtLeast(48.dp)
                .fetchSemanticsNode()
                .boundsInRoot

        assertTrue(
            "Expected canvas right (${canvasBounds.right}) to sit left of side dock (${textTabBounds.left})",
            canvasBounds.right <= textTabBounds.left + 1f,
        )
        assertTrue(
            "Expected canvas height (${canvasBounds.height}) to fill most of viewport below top bar",
            canvasBounds.height >= viewportHeightPx * 0.55f,
        )
        assertTrue("Tabs must not overlap", textTabBounds.right <= sketchTabBounds.left + 0.5f)

        // Swatch TalkBack semantics and 48dp targets inside side dock
        composeTestRule
            .onNodeWithTag("editor_text_color_0")
            .assertContentDescriptionEquals("White")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
            .assertTouchSizeAtLeast(48.dp)

        // Type text, finish editing, switch to sketch, recreate(), and verify edits survive
        composeTestRule.onNodeWithTag("on_image_text_input").performTextInput("Landscape Note")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("done_text_editing_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("undo_button").assertIsEnabled()

        composeTestRule.activityRule.scenario.recreate()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            runCatching {
                composeTestRule.onNodeWithTag("captured_frame_canvas").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Landscape Note").assertIsDisplayed()
        composeTestRule.onNodeWithTag("undo_button").assertIsEnabled()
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
