package me.azraftaohid.snapnote.feature.studio

import android.graphics.Bitmap
import android.graphics.Color
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import me.azraftaohid.snapnote.MainActivity
import me.azraftaohid.snapnote.core.designsystem.LocalFontProvider
import me.azraftaohid.snapnote.core.designsystem.SnapNoteTheme
import me.azraftaohid.snapnote.core.model.ActiveAnnotationTool
import me.azraftaohid.snapnote.core.model.AnnotationDoc
import me.azraftaohid.snapnote.core.rendering.AnnotationRenderer
import me.azraftaohid.snapnote.core.rendering.FontProvider
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import javax.inject.Inject

/**
 * Device finding (360x640dp, 3-button nav): in landscape the nav bar sits on one side, and StudioTopBar only
 * padded for status-bar/cutout insets, so Overflow (or Retake in reverse landscape) sat beneath it. The
 * landscape stage also only cleared the cutout on its start side. Insets are injected as in
 * CapturesHeaderInsetsTest.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w640dp-h360dp-land", application = HiltTestApplication::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StudioTopBarInsetsTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var annotationRenderer: AnnotationRenderer

    @Inject
    lateinit var fontProvider: FontProvider

    private val fixtureBitmap: Bitmap =
        Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.DKGRAY) }

    private val navBarWidth = 48.dp

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    @After
    fun tearDown() {
        fixtureBitmap.recycle()
    }

    @Test
    fun landscape_rightNavBar_overflowAndAllTopBarActionsStayLeftOfIt() {
        setStudio()
        val navPx = navBarPx()
        composeTestRule.runOnUiThread { composeTestRule.activity.dispatchTestInsets(navigationBars = Insets.of(0, 0, navPx, 0)) }
        composeTestRule.waitForIdle()

        val limit = rootBounds().right - navPx
        var previousRight = -1f
        TopBarTags.forEach { tag ->
            val bounds = displayedBounds(tag)
            assertTrue("$tag right=${bounds.right} must clear the right nav bar (limit=$limit)", bounds.right <= limit + 0.5f)
            assertTrue("$tag overlaps the previous action", bounds.left >= previousRight - 0.5f)
            previousRight = bounds.right
        }
    }

    @Test
    fun reverseLandscape_leftNavBar_retakeAndCanvasStageStayRightOfIt() {
        setStudio()
        val navPx = navBarPx()
        composeTestRule.runOnUiThread { composeTestRule.activity.dispatchTestInsets(navigationBars = Insets.of(navPx, 0, 0, 0)) }
        composeTestRule.waitForIdle()

        val limit = rootBounds().left + navPx
        val retake = displayedBounds("retake_photo_button")
        assertTrue("Retake left=${retake.left} must clear the left nav bar (limit=$limit)", retake.left >= limit - 0.5f)
        val stage = displayedBounds("captured_frame_canvas")
        assertTrue("Canvas stage left=${stage.left} must clear the left nav bar (limit=$limit)", stage.left >= limit - 0.5f)
        val slider = displayedBounds("editor_text_size_slider")
        assertTrue("Edge slider left=${slider.left} must clear the left nav bar (limit=$limit)", slider.left >= limit - 0.5f)
        // Overflow still reaches the right edge region: no right-hand nav bar to clear here.
        assertTrue(displayedBounds("studio_overflow_button").right <= rootBounds().right + 0.5f)
    }

    // Portrait nav bars are bottom-only, so the horizontal union adds nothing and the 360dp Save pill keeps its label.
    @Test
    @Config(qualifiers = "w360dp-h640dp-port")
    fun portrait_bottomNavBar_keepsLabelledSavePillAt360dp() {
        setStudio()
        val navPx = navBarPx()
        composeTestRule.runOnUiThread { composeTestRule.activity.dispatchTestInsets(navigationBars = Insets.of(0, 0, 0, navPx)) }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("save_snap_label", useUnmergedTree = true).assertIsDisplayed()
        val right = rootBounds().right
        TopBarTags.forEach { tag ->
            assertTrue("$tag must stay on screen at 360dp", displayedBounds(tag).right <= right + 0.5f)
        }
    }

    private fun setStudio() {
        composeTestRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                CompositionLocalProvider(LocalFontProvider provides fontProvider) {
                    SnapNoteTheme {
                        StudioScreenForTest(
                            uiState =
                                StudioUiState(
                                    draftId = "insets-draft",
                                    baseBitmap = fixtureBitmap,
                                    isLoading = false,
                                    activeTool = ActiveAnnotationTool.TEXT,
                                    undoStack = listOf(AnnotationDoc()),
                                    redoStack = listOf(AnnotationDoc()),
                                ),
                            annotationRenderer = annotationRenderer,
                            fontProvider = fontProvider,
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun navBarPx(): Int = with(rootNode().layoutInfo.density) { navBarWidth.roundToPx() }

    private fun rootNode(): SemanticsNode = composeTestRule.onRoot().fetchSemanticsNode()

    private fun rootBounds(): Rect = rootNode().boundsInRoot

    private fun displayedBounds(tag: String): Rect =
        composeTestRule
            .onNodeWithTag(tag)
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot

    private companion object {
        val TopBarTags =
            listOf(
                "retake_photo_button",
                "undo_button",
                "redo_button",
                "share_snap_button",
                "save_snap_button",
                "studio_overflow_button",
            )
    }
}
