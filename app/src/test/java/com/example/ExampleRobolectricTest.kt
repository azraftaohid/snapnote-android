package com.example

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.BrushType
import com.example.data.NormalizedPoint
import com.example.data.PostCaptureBehavior
import com.example.data.SketchStroke
import com.example.data.SnapNoteRepository
import com.example.data.TextOverlayItem
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun appName_and_captureToInstantTextFlow_worksImmediately() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        runBlocking {
            SnapNoteRepository.getInstance(context).updatePostCaptureBehavior(PostCaptureBehavior.INSTANT_TEXT)
        }
        val appName = context.getString(R.string.app_name)
        assertEquals("SnapNote Camera", appName)

        // 1. Shutter button and 1x/2x Zoom Pill are displayed on Camera Viewfinder
        composeTestRule.onNodeWithTag("capture_shutter_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("zoom_toggle_pill").assertIsDisplayed()

        // 2. Tap Shutter -> Immediately transitions to Captured Frame & opens On-Image Text Input
        composeTestRule.onNodeWithTag("capture_shutter_button").performClick()
        composeTestRule.waitForIdle()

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
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = SnapNoteRepository.getInstance(context)

        repo.updatePostCaptureBehavior(PostCaptureBehavior.FREEHAND_SKETCH)
        val updated = repo.settingsFlow.first()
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

        val savedItem = repo.renderAndSaveSnap(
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

        val loadedBase = repo.loadBaseBitmapForSnap(savedItem)
        assertNotNull(loadedBase)
        assertEquals(400, loadedBase?.width)
        assertEquals(500, loadedBase?.height)

        val cachedThumb = repo.getThumbnailBitmap(savedItem.filePath)
        assertNotNull(cachedThumb)

        // Reset back to default INSTANT_TEXT
        repo.updatePostCaptureBehavior(PostCaptureBehavior.INSTANT_TEXT)
    }
}
