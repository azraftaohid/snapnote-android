package me.azraftaohid.snapnote.feature.studio

import android.graphics.Bitmap
import android.graphics.Color
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import me.azraftaohid.snapnote.MainActivity
import me.azraftaohid.snapnote.core.designsystem.LocalFontProvider
import me.azraftaohid.snapnote.core.designsystem.SnapNoteTheme
import me.azraftaohid.snapnote.core.model.ActiveAnnotationTool
import me.azraftaohid.snapnote.core.model.AnnotationDoc
import me.azraftaohid.snapnote.core.model.TextOverlayItem
import me.azraftaohid.snapnote.core.rendering.AnnotationRenderSpec
import me.azraftaohid.snapnote.core.rendering.AnnotationRenderer
import me.azraftaohid.snapnote.core.rendering.FontProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import javax.inject.Inject
import kotlin.math.roundToInt

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApplication::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StudioEdgeSliderTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var annotationRenderer: AnnotationRenderer

    @Inject
    lateinit var fontProvider: FontProvider

    private val bitmap: Bitmap =
        Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.DKGRAY) }

    private val textSizeChanges = mutableListOf<Float>()
    private var textSizeFinishedCount = 0
    private val brushWidthChanges = mutableListOf<Float>()
    private var sketchStrokeCount = 0

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    @After
    fun tearDown() {
        bitmap.recycle()
    }

    @Test
    fun textMode_showsEdgeSliderWith48dpTouchWidth_andSetProgressUpdatesTextSize() {
        val state = setStudioContent(baseState(ActiveAnnotationTool.TEXT))

        composeTestRule
            .onNodeWithTag("editor_text_size_slider")
            .assertIsDisplayed()
            .assertContentDescriptionEquals("Text size")
            .assertTouchSizeAtLeast(width = 48.dp, height = 48.dp)
        composeTestRule.onNodeWithTag("editor_brush_width_slider").assertDoesNotExist()
        assertRange("editor_text_size_slider", 24f, AnnotationRenderSpec.TEXT_MIN_FONT_SIZE_SP)

        composeTestRule.onNodeWithTag("editor_text_size_slider").performSemanticsAction(SemanticsActions.SetProgress) {
            it(36f)
        }
        composeTestRule.waitForIdle()

        assertEquals(listOf(36f), textSizeChanges)
        assertEquals(1, textSizeFinishedCount)
        assertEquals(36f, state.value.pendingTextSizeSp)
        assertRange("editor_text_size_slider", 36f, AnnotationRenderSpec.TEXT_MIN_FONT_SIZE_SP)
        composeTestRule.onNodeWithText("36").assertIsDisplayed()

        // Out-of-range requests are clamped to the slider range.
        composeTestRule.onNodeWithTag("editor_text_size_slider").performSemanticsAction(SemanticsActions.SetProgress) {
            it(500f)
        }
        composeTestRule.waitForIdle()
        assertEquals(AnnotationRenderSpec.TEXT_MAX_FONT_SIZE_SP, textSizeChanges.last())
        assertEquals(2, textSizeFinishedCount)
    }

    @Test
    fun sketchMode_showsBrushEdgeSlider_setProgressUpdatesBrushWidth_andDragNeverDrawsStroke() {
        val state = setStudioContent(baseState(ActiveAnnotationTool.SKETCH))

        composeTestRule
            .onNodeWithTag("editor_brush_width_slider")
            .assertIsDisplayed()
            .assertContentDescriptionEquals("Brush stroke width")
            .assertTouchSizeAtLeast(width = 48.dp, height = 48.dp)
        composeTestRule.onNodeWithTag("editor_text_size_slider").assertDoesNotExist()

        composeTestRule.onNodeWithTag("editor_brush_width_slider").performSemanticsAction(SemanticsActions.SetProgress) {
            it(12f)
        }
        composeTestRule.waitForIdle()
        assertEquals(listOf(12f), brushWidthChanges)
        assertEquals(12f, state.value.brushWidthDp)
        assertRange("editor_brush_width_slider", 12f, AnnotationRenderSpec.BRUSH_MIN_WIDTH_DP)
        composeTestRule.onNodeWithText("12dp").assertIsDisplayed()

        // Dragging up on the slider raises the width and is consumed before the sketch surface.
        brushWidthChanges.clear()
        composeTestRule.onNodeWithTag("editor_brush_width_slider").performTouchInput { swipeUp() }
        composeTestRule.waitForIdle()
        assertTrue("Expected drag to change brush width", brushWidthChanges.isNotEmpty())
        assertTrue(
            "Expected upward drag to end wider than it started: $brushWidthChanges",
            brushWidthChanges.last() > brushWidthChanges.first(),
        )
        assertEquals(0, sketchStrokeCount)
    }

    @Test
    fun edgeSlider_isHiddenWhileDraggingTextToTrash_andReturnsAfterDrop() {
        val state =
            setStudioContent(
                baseState(ActiveAnnotationTool.TEXT).copy(
                    doc = AnnotationDoc(textOverlays = listOf(TextOverlayItem(id = "t1", text = "Hi"))),
                ),
            )
        composeTestRule.onNodeWithTag("editor_text_size_slider").assertIsDisplayed()

        state.value = state.value.copy(draggingTextId = "t1")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("drag_to_trash_zone").assertIsDisplayed()
        composeTestRule.onNodeWithTag("editor_text_size_slider").assertDoesNotExist()

        state.value = state.value.copy(draggingTextId = null)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editor_text_size_slider").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun saveCta_showsLabelledPillAtWideWidths_withSaveContentDescription() {
        setStudioContent(baseState(ActiveAnnotationTool.TEXT))

        composeTestRule
            .onNodeWithTag("save_snap_button")
            .assertIsDisplayed()
            .assertContentDescriptionEquals("Save & Export")
            .assertTouchSizeAtLeast(width = 48.dp, height = 48.dp)
        // The visible "Save" label is cleared from semantics (A6: no duplicate TalkBack readout), so the
        // labelled pill is located by its layout tag instead of its text.
        composeTestRule.onNodeWithTag("save_snap_label", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun saveCta_collapsesToIconOnlyBelow360dp() {
        setStudioContent(baseState(ActiveAnnotationTool.TEXT))

        composeTestRule.onNodeWithTag("save_snap_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("save_snap_label", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun valueAtY_mapsTopToMaxAndBottomToMin() {
        val range = 2f..22f
        assertEquals(22f, valueAtY(y = 0f, heightPx = 200f, trackInsetPx = 20f, valueRange = range))
        assertEquals(2f, valueAtY(y = 200f, heightPx = 200f, trackInsetPx = 20f, valueRange = range))
        assertEquals(12f, valueAtY(y = 100f, heightPx = 200f, trackInsetPx = 20f, valueRange = range), 0.001f)
        assertEquals(0.5f, valueFraction(12f, range), 0.001f)
    }

    // D3: while saving, the edge slider exposes disabled semantics, drops SetProgress, and ignores drags.
    @Test
    fun edgeSlider_whileSaving_isDisabled_andIgnoresDragsAndProgress() {
        val state = setStudioContent(baseState(ActiveAnnotationTool.TEXT).copy(isSaving = true))

        composeTestRule
            .onNodeWithTag("editor_text_size_slider")
            .assertIsDisplayed()
            .assertIsNotEnabled()
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.SetProgress))
            .performTouchInput { swipeUp() }
        composeTestRule.waitForIdle()

        assertTrue("Disabled slider must not change text size: $textSizeChanges", textSizeChanges.isEmpty())
        assertEquals(0, textSizeFinishedCount)
        assertEquals(24f, state.value.pendingTextSizeSp)
        assertRange("editor_text_size_slider", 24f, AnnotationRenderSpec.TEXT_MIN_FONT_SIZE_SP)

        state.value = state.value.copy(activeTool = ActiveAnnotationTool.SKETCH)
        composeTestRule.waitForIdle()
        composeTestRule
            .onNodeWithTag("editor_brush_width_slider")
            .assertIsNotEnabled()
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.SetProgress))
            .performTouchInput { swipeUp() }
        composeTestRule.waitForIdle()

        assertTrue("Disabled slider must not change brush width: $brushWidthChanges", brushWidthChanges.isEmpty())
        assertEquals(6f, state.value.brushWidthDp)
        assertEquals("Disabled slider drag must not leak into the sketch surface", 0, sketchStrokeCount)
    }

    // D3: on an ultra-short stage (< 112dp, e.g. IME open in landscape) the slider shrinks to the stage instead of
    // overflowing above/below it, even though edgeSliderHeightFor() floors at 112dp.
    @Test
    fun edgeSlider_inUltraShortStage_staysWithinStageBounds() {
        val stageHeight = 96.dp
        assertTrue(
            "Precondition: requested slider height must exceed the stage",
            edgeSliderHeightFor(stageHeight) > stageHeight,
        )
        listOf(ActiveAnnotationTool.TEXT, ActiveAnnotationTool.SKETCH).forEach { tool ->
            setShortStage(baseState(tool), stageHeight)
            val sliderTag = if (tool == ActiveAnnotationTool.TEXT) "editor_text_size_slider" else "editor_brush_width_slider"

            val stage = composeTestRule.onNodeWithTag("captured_frame_canvas").fetchSemanticsNode().boundsInRoot
            val slider =
                composeTestRule
                    .onNodeWithTag(sliderTag)
                    .assertIsDisplayed()
                    .fetchSemanticsNode()
                    .boundsInRoot
            assertTrue("[$tool] slider top ${slider.top} above stage top ${stage.top}", slider.top >= stage.top - 0.5f)
            assertTrue(
                "[$tool] slider bottom ${slider.bottom} below stage bottom ${stage.bottom}",
                slider.bottom <= stage.bottom + 0.5f,
            )
            assertTrue("[$tool] slider left ${slider.left} outside stage", slider.left >= stage.left - 0.5f)
            assertTrue("[$tool] slider collapsed to zero height", slider.height > 0f)
        }
    }

    // D3 / A4: at large font scales the live value badge grows instead of clipping its text.
    @Test
    fun edgeSliderReadout_atLargeFontScale_isNotClipped() {
        val maxWidth = AnnotationRenderSpec.BRUSH_MAX_WIDTH_DP
        val readout = "${maxWidth.roundToInt()}dp"
        listOf(1.3f, 1.5f, 2f).forEach { scale ->
            setStudioContent(baseState(ActiveAnnotationTool.SKETCH).copy(brushWidthDp = maxWidth), fontScale = scale)

            val node = composeTestRule.onNodeWithText(readout, useUnmergedTree = true).assertIsDisplayed()
            val box = node.fetchSemanticsNode().boundsInRoot
            val layout = node.textLayout()
            val lineWidth = layout.multiParagraph.getLineWidth(0)
            assertEquals("[fontScale=$scale] readout wrapped", 1, layout.lineCount)
            assertTrue(
                "[fontScale=$scale] readout clipped horizontally ($lineWidth > ${box.width})",
                lineWidth <= box.width + 0.5f,
            )
            assertTrue(
                "[fontScale=$scale] readout clipped vertically (${layout.multiParagraph.height} > ${box.height})",
                layout.multiParagraph.height <= box.height + 0.5f,
            )
        }
    }

    private fun baseState(tool: ActiveAnnotationTool): StudioUiState =
        StudioUiState(
            draftId = "edge-slider-draft",
            baseBitmap = bitmap,
            isLoading = false,
            activeTool = tool,
            pendingTextSizeSp = 24f,
            brushWidthDp = 6f,
        )

    private fun setStudioContent(
        initial: StudioUiState,
        fontScale: Float = 1f,
    ): MutableState<StudioUiState> {
        val state = mutableStateOf(initial)
        composeTestRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                val baseDensity = LocalDensity.current
                CompositionLocalProvider(
                    LocalDensity provides Density(baseDensity.density, fontScale),
                    LocalFontProvider provides fontProvider,
                ) {
                    SnapNoteTheme {
                        StudioScreen(
                            uiState = state.value,
                            annotationRenderer = annotationRenderer,
                            fontProvider = fontProvider,
                            onRetake = {},
                            onSelectTool = {},
                            onAddNewTextAt = { _, _ -> },
                            onFocusTextOverlay = {},
                            onUpdateActiveText = {},
                            onFinishTextEditing = {},
                            onDeleteTextOverlay = {},
                            onBeginTextTransform = {},
                            onMoveTextOverlay = { _, _, _ -> },
                            onScaleTextOverlay = { _, _ -> },
                            onUpdateTextDragState = { _, _ -> },
                            onCompleteTextDrag = {},
                            onCancelTextDrag = {},
                            onSelectTextColor = {},
                            onSelectTextBgStyle = {},
                            onSelectTextFont = {},
                            onChangeTextSize = { size ->
                                textSizeChanges += size
                                state.value = state.value.copy(pendingTextSizeSp = size)
                            },
                            onTextSizeChangeFinished = { textSizeFinishedCount++ },
                            onSelectBrushType = {},
                            onSelectBrushColor = {},
                            onChangeBrushWidth = { width ->
                                brushWidthChanges += width
                                state.value = state.value.copy(brushWidthDp = width)
                            },
                            onAddSketchStroke = { _, _, _ -> sketchStrokeCount++ },
                            onUndo = {},
                            onRedo = {},
                            onClearAll = {},
                            onSaveSnap = {},
                            onShareSnap = {},
                            onOpenSettings = {},
                            onDismissSavedBanner = {},
                            onKeepEditing = {},
                            onConfirmDiscard = {},
                            onSnackbarHandled = {},
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        return state
    }

    private fun setShortStage(
        uiState: StudioUiState,
        stageHeight: Dp,
    ) {
        composeTestRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                CompositionLocalProvider(LocalFontProvider provides fontProvider) {
                    SnapNoteTheme {
                        Box(modifier = Modifier.fillMaxWidth().height(stageHeight)) {
                            StudioCanvasStage(
                                uiState = uiState,
                                annotationRenderer = annotationRenderer,
                                fontProvider = fontProvider,
                                focusRequester = remember { FocusRequester() },
                                snackbarHostState = remember { SnackbarHostState() },
                                liveDragPoints = remember { mutableStateListOf() },
                                onAddNewTextAt = { _, _ -> },
                                onFocusTextOverlay = {},
                                onUpdateActiveText = {},
                                onFinishTextEditing = {},
                                onDeleteTextOverlay = {},
                                onBeginTextTransform = {},
                                onMoveTextOverlay = { _, _, _ -> },
                                onScaleTextOverlay = { _, _ -> },
                                onUpdateTextDragState = { _, _ -> },
                                onCompleteTextDrag = {},
                                onCancelTextDrag = {},
                                onAddSketchStroke = { _, _, _ -> },
                                onChangeTextSize = {},
                                onTextSizeChangeFinished = {},
                                onChangeBrushWidth = {},
                                onDismissSavedBanner = {},
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun SemanticsNodeInteraction.textLayout(): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        val action = fetchSemanticsNode().config.getOrNull(SemanticsActions.GetTextLayoutResult)
        assertNotNull("Readout exposes no text layout", action)
        action!!.action?.invoke(results)
        return results.single()
    }

    private fun assertRange(
        tag: String,
        expectedCurrent: Float,
        expectedStart: Float,
    ) {
        val info =
            composeTestRule
                .onNodeWithTag(tag)
                .fetchSemanticsNode()
                .config[SemanticsProperties.ProgressBarRangeInfo]
        assertEquals(expectedCurrent, info.current, 0.001f)
        assertEquals(expectedStart, info.range.start, 0.001f)
    }

    private fun SemanticsNodeInteraction.assertTouchSizeAtLeast(
        width: Dp,
        height: Dp,
    ): SemanticsNodeInteraction {
        val node = fetchSemanticsNode()
        val touchBounds = node.touchBoundsInRoot
        val widthDp = with(node.layoutInfo.density) { touchBounds.width.toDp() }
        val heightDp = with(node.layoutInfo.density) { touchBounds.height.toDp() }
        assertTrue("Expected touch width >= $width, was $widthDp", widthDp >= width)
        assertTrue("Expected touch height >= $height, was $heightDp", heightDp >= height)
        return this
    }
}
