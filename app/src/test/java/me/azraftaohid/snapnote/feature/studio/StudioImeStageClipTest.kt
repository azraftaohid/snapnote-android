package me.azraftaohid.snapnote.feature.studio

import android.graphics.Bitmap
import android.graphics.Color
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Dp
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
import me.azraftaohid.snapnote.core.model.TextOverlayItem
import me.azraftaohid.snapnote.core.rendering.AnnotationRenderer
import me.azraftaohid.snapnote.core.rendering.FontProvider
import org.junit.After
import org.junit.Assert.assertEquals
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
 * Device finding (360x640dp portrait): while editing text with the IME open, the photo keeps its resting size and
 * pans inside the shrunk stage, but the stage did not clip, so the photo drew over StudioTopBar and swallowed its
 * taps. The stage must behave as a viewport while its own overlays stay visible and interactive inside it.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-port", application = HiltTestApplication::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StudioImeStageClipTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var annotationRenderer: AnnotationRenderer

    @Inject
    lateinit var fontProvider: FontProvider

    private val portraitBitmap: Bitmap =
        Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.DKGRAY) }

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    @After
    fun tearDown() {
        portraitBitmap.recycle()
    }

    @Test
    fun portraitImeWhileEditing_stageClipsPannedPhoto_andTopBarStaysUnobstructedAndClickable() {
        val callbacks = StudioScreenTestCallbacks()
        setStudio(callbacks)
        val restingPhotoHeight = photoLayoutHeightPx()

        openIme(height = 200.dp)

        val stage = stageBounds()
        // Precondition: this is the overflow scenario: the photo keeps its resting height in a shorter stage.
        assertEquals("Photo must keep its resting height while editing", restingPhotoHeight, photoLayoutHeightPx(), 0.5f)
        assertTrue(
            "Precondition: stage (${stage.height}px) must be shorter than the resting photo ($restingPhotoHeight px)",
            stage.height < restingPhotoHeight,
        )

        val photo = bounds("sketch_drawing_surface")
        assertTrue("Photo top ${photo.top} drawn above the stage top ${stage.top}", photo.top >= stage.top - 0.5f)
        assertTrue("Photo bottom ${photo.bottom} drawn below the stage ${stage.bottom}", photo.bottom <= stage.bottom + 0.5f)

        TopBarTags.forEach { tag ->
            val control = bounds(tag)
            assertTrue("$tag (bottom=${control.bottom}) overlapped by the stage (top=${stage.top})", control.bottom <= stage.top + 0.5f)
        }

        // Taps on the top bar must reach it rather than the photo's tap handler underneath the overflow.
        listOf(
            "undo_button" to "undo",
            "redo_button" to "redo",
            "share_snap_button" to "share",
            "save_snap_button" to "save",
        ).forEach { (tag, expected) ->
            callbacks.clicks.clear()
            composeTestRule.onNodeWithTag(tag).assertIsDisplayed().performClick()
            composeTestRule.waitForIdle()
            assertEquals("Tap on $tag", listOf(expected), callbacks.clicks)
        }
        callbacks.clicks.clear()
        composeTestRule.onNodeWithTag("studio_overflow_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("studio_overflow_menu").assertIsDisplayed()
        assertTrue("Overflow tap leaked to the stage: ${callbacks.clicks}", callbacks.clicks.isEmpty())
    }

    @Test
    fun portraitImeWhileEditing_stageOverlaysRenderInsideClippedStage_andStayInteractive() {
        val callbacks = StudioScreenTestCallbacks()
        setStudio(callbacks, savedBannerVisible = true)
        openIme(height = 200.dp)
        assertStageOverlaysInside(callbacks)
    }

    @Test
    fun portraitImeClosed_stageOverlaysRenderInsideStage_andStayInteractive() {
        val callbacks = StudioScreenTestCallbacks()
        setStudio(callbacks, savedBannerVisible = true)
        assertStageOverlaysInside(callbacks)
    }

    // Landscape: the stage does not shrink for the IME (the keyboard covers its lower part), so nothing pans out.
    @Test
    @Config(qualifiers = "w640dp-h360dp-land")
    fun landscapeImeWhileEditing_stageOverlaysRenderInsideStage_andTopBarStaysClickable() {
        val callbacks = StudioScreenTestCallbacks()
        setStudio(callbacks, savedBannerVisible = true)
        openIme(height = 160.dp)

        val stage = stageBounds()
        val photo = bounds("sketch_drawing_surface")
        assertTrue("Photo escaped the stage top", photo.top >= stage.top - 0.5f)
        TopBarTags.forEach { tag -> assertTrue("$tag overlapped by stage", bounds(tag).bottom <= stage.top + 0.5f) }
        composeTestRule.onNodeWithTag("undo_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf("undo"), callbacks.clicks)
        callbacks.clicks.clear()
        assertStageOverlaysInside(callbacks)
    }

    private fun assertStageOverlaysInside(callbacks: StudioScreenTestCallbacks) {
        val stage = stageBounds()
        listOf("editor_text_size_slider", "saved_confirmation_banner", "done_text_editing_button").forEach { tag ->
            val node = bounds(tag)
            assertTrue("$tag collapsed or fully clipped ($node)", node.width > 0f && node.height > 0f)
            assertTrue(
                "$tag ($node) must render inside the stage ($stage)",
                node.top >= stage.top - 0.5f &&
                    node.bottom <= stage.bottom + 0.5f &&
                    node.left >= stage.left - 0.5f &&
                    node.right <= stage.right + 0.5f,
            )
        }
        composeTestRule.onNodeWithTag("done_text_editing_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals("Active editor's Done must stay interactive", listOf("stage_finish_editing"), callbacks.clicks)
    }

    private fun setStudio(
        callbacks: StudioScreenTestCallbacks,
        savedBannerVisible: Boolean = false,
    ) {
        composeTestRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                CompositionLocalProvider(LocalFontProvider provides fontProvider) {
                    SnapNoteTheme {
                        StudioScreenForTest(
                            uiState =
                                StudioUiState(
                                    draftId = "ime-draft",
                                    baseBitmap = portraitBitmap,
                                    isLoading = false,
                                    activeTool = ActiveAnnotationTool.TEXT,
                                    doc =
                                        AnnotationDoc(
                                            textOverlays = listOf(TextOverlayItem(id = "t1", text = "Note", normalizedY = 0.85f)),
                                        ),
                                    activeEditingTextId = "t1",
                                    undoStack = listOf(AnnotationDoc()),
                                    redoStack = listOf(AnnotationDoc()),
                                    savedBannerVisible = savedBannerVisible,
                                ),
                            annotationRenderer = annotationRenderer,
                            fontProvider = fontProvider,
                            callbacks = callbacks,
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun openIme(height: Dp) {
        val px =
            with(
                composeTestRule
                    .onRoot()
                    .fetchSemanticsNode()
                    .layoutInfo.density,
            ) { height.roundToPx() }
        composeTestRule.runOnUiThread { composeTestRule.activity.dispatchTestInsets(ime = Insets.of(0, 0, 0, px)) }
        composeTestRule.waitForIdle()
    }

    /** Unclipped layout height of the photo frame (the sketch surface fills it). */
    private fun photoLayoutHeightPx(): Float =
        composeTestRule
            .onNodeWithTag("sketch_drawing_surface")
            .fetchSemanticsNode()
            .size.height
            .toFloat()

    /**
     * Outer bounds of StudioCanvasStage. Its `captured_frame_canvas` tag sits inside the stage's 8dp x 4dp padding,
     * while the clip covers the whole stage, so inflate the tagged bounds back out to the clipped edge.
     */
    private fun stageBounds(): Rect {
        val node = composeTestRule.onNodeWithTag("captured_frame_canvas").fetchSemanticsNode()
        val inner = node.boundsInRoot
        val (h, v) = with(node.layoutInfo.density) { 8.dp.toPx() to 4.dp.toPx() }
        return Rect(inner.left - h, inner.top - v, inner.right + h, inner.bottom + v)
    }

    private fun bounds(tag: String): Rect =
        composeTestRule
            .onNodeWithTag(tag)
            .fetchSemanticsNode()
            .boundsInRoot

    private companion object {
        val TopBarTags =
            listOf("retake_photo_button", "undo_button", "redo_button", "share_snap_button", "save_snap_button", "studio_overflow_button")
    }
}
