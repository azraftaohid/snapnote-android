package me.azraftaohid.snapnote.feature.studio

import android.graphics.Bitmap
import android.graphics.Color
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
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

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w320dp-h640dp", application = HiltTestApplication::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StudioCompactTopBarTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var annotationRenderer: AnnotationRenderer

    @Inject
    lateinit var fontProvider: FontProvider

    private val fixtureBitmap: Bitmap =
        Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.DKGRAY) }

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    @After
    fun tearDown() {
        fixtureBitmap.recycle()
    }

    @Test
    fun topBar_atW320dpH640dp_fitsAllVisible48dpActionsWithoutOverlap_andOverflowExposesClearAndSettings() {
        val bitmap = Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.DKGRAY) }
        var clearClicked = false
        var settingsClicked = false

        composeTestRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                CompositionLocalProvider(LocalFontProvider provides fontProvider) {
                    SnapNoteTheme {
                        StudioScreen(
                            uiState =
                                StudioUiState(
                                    draftId = "compact-draft",
                                    baseBitmap = bitmap,
                                    isLoading = false,
                                    activeTool = ActiveAnnotationTool.TEXT,
                                    doc =
                                        AnnotationDoc(
                                            textOverlays = listOf(TextOverlayItem(id = "t1", text = "Hi")),
                                        ),
                                    undoStack = listOf(AnnotationDoc()),
                                    redoStack = listOf(AnnotationDoc()),
                                ),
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
                            onChangeTextSize = {},
                            onTextSizeChangeFinished = {},
                            onSelectBrushType = {},
                            onSelectBrushColor = {},
                            onChangeBrushWidth = {},
                            onAddSketchStroke = { _, _, _ -> },
                            onUndo = {},
                            onRedo = {},
                            onClearAll = { clearClicked = true },
                            onSaveSnap = {},
                            onShareSnap = {},
                            onOpenSettings = { settingsClicked = true },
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

        val visibleTopTags =
            listOf(
                "retake_photo_button",
                "undo_button",
                "redo_button",
                "share_snap_button",
                "save_snap_button",
                "studio_overflow_button",
            )

        var previousRightPx = -1f
        for (tag in visibleTopTags) {
            val interaction = composeTestRule.onNodeWithTag(tag).assertIsDisplayed().assertTouchSizeAtLeast(48.dp)
            val node = interaction.fetchSemanticsNode()
            val bounds = node.boundsInRoot
            val rightDp = with(node.layoutInfo.density) { bounds.right.toDp() }
            assertTrue("Expected $tag left >= 0, was ${bounds.left}", bounds.left >= 0f)
            assertTrue("Expected $tag right ($rightDp) <= 320.dp without clipping", rightDp <= 320.5.dp)
            if (previousRightPx >= 0f) {
                assertTrue(
                    "Expected $tag (left=${bounds.left}) not to overlap previous button (right=$previousRightPx)",
                    bounds.left >= previousRightPx - 0.5f,
                )
            }
            previousRightPx = bounds.right
        }

        // Settings and Clear live in overflow menu, not cluttering the top bar
        composeTestRule.onNodeWithTag("clear_annotations_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("editor_settings_button").assertDoesNotExist()

        // Open overflow menu -> Clear All & Settings both visible and >= 48dp tall
        composeTestRule.onNodeWithTag("studio_overflow_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("clear_annotations_button").assertIsDisplayed().assertTouchHeightAtLeast(48.dp)
        composeTestRule.onNodeWithTag("editor_settings_button").assertIsDisplayed().assertTouchHeightAtLeast(48.dp)

        composeTestRule.onNodeWithTag("clear_annotations_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(clearClicked)

        composeTestRule.onNodeWithTag("studio_overflow_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("editor_settings_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(settingsClicked)

        bitmap.recycle()
    }

    // D1 / A1: the labelled Save pill must show on the most common 360dp width, at 1.0x and 1.3x font scale,
    // with every top-bar action still on screen and non-overlapping.
    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun topBar_atW360dp_showsSaveLabel_atDefaultAndLargeFontScale() {
        listOf(1f, 1.3f).forEach { scale ->
            setStudioScreen(loadedState(), fontScale = scale)

            composeTestRule.onNodeWithTag("save_snap_label", useUnmergedTree = true).assertIsDisplayed()
            composeTestRule
                .onNodeWithTag("save_snap_button")
                .assertIsDisplayed()
                .assertIsEnabled()
                .assertTouchSizeAtLeast(48.dp)
            assertTopBarFitsWithoutOverlap(maxRight = 360.dp, label = "fontScale=$scale")
        }
    }

    // D1 / B4: Save is inert (and exposes disabled semantics) while the draft is still loading.
    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun saveCta_isDisabledWhileLoading_andIgnoresClicks() {
        var saveClicks = 0
        setStudioScreen(loadedState().copy(isLoading = true), onSaveSnap = { saveClicks++ })

        composeTestRule.onNodeWithTag("save_snap_button").assertIsNotEnabled().performClick()
        composeTestRule.waitForIdle()
        assertEquals(0, saveClicks)
        assertTrue("Disabled Save CTA must be dimmed", saveCtaFill(enabled = false).alpha < saveCtaFill(enabled = true).alpha)

        setStudioScreen(loadedState(), onSaveSnap = { saveClicks++ })
        composeTestRule.onNodeWithTag("save_snap_button").assertIsEnabled().performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, saveClicks)
    }

    // D1 / A6: the Save pill and Add Text pill each expose exactly one description and no visible-label text,
    // so TalkBack announces them once.
    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun saveAndAddTextPills_exposeSingleDescription_withoutDuplicateLabelText() {
        setStudioScreen(loadedState())

        composeTestRule.onNodeWithTag("save_snap_label", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule
            .onNodeWithTag("save_snap_button")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("Save & Export")))
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Text))
        composeTestRule
            .onNodeWithTag("add_another_text_button")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("Add Text")))
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Text))
    }

    private fun loadedState(): StudioUiState =
        StudioUiState(
            draftId = "compact-draft",
            baseBitmap = fixtureBitmap,
            isLoading = false,
            activeTool = ActiveAnnotationTool.TEXT,
            doc = AnnotationDoc(textOverlays = listOf(TextOverlayItem(id = "t1", text = "Hi"))),
            undoStack = listOf(AnnotationDoc()),
            redoStack = listOf(AnnotationDoc()),
        )

    private fun setStudioScreen(
        uiState: StudioUiState,
        fontScale: Float = 1f,
        onSaveSnap: () -> Unit = {},
    ) {
        composeTestRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                val baseDensity = LocalDensity.current
                CompositionLocalProvider(
                    LocalDensity provides Density(baseDensity.density, fontScale),
                    LocalFontProvider provides fontProvider,
                ) {
                    SnapNoteTheme {
                        StudioScreen(
                            uiState = uiState,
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
                            onChangeTextSize = {},
                            onTextSizeChangeFinished = {},
                            onSelectBrushType = {},
                            onSelectBrushColor = {},
                            onChangeBrushWidth = {},
                            onAddSketchStroke = { _, _, _ -> },
                            onUndo = {},
                            onRedo = {},
                            onClearAll = {},
                            onSaveSnap = onSaveSnap,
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
    }

    private fun assertTopBarFitsWithoutOverlap(
        maxRight: Dp,
        label: String,
    ) {
        var previousRightPx = -1f
        listOf(
            "retake_photo_button",
            "undo_button",
            "redo_button",
            "share_snap_button",
            "save_snap_button",
            "studio_overflow_button",
        ).forEach { tag ->
            val node = composeTestRule.onNodeWithTag(tag).assertIsDisplayed().fetchSemanticsNode()
            val bounds = node.boundsInRoot
            val rightDp = with(node.layoutInfo.density) { bounds.right.toDp() }
            assertTrue("[$label] Expected $tag left >= 0, was ${bounds.left}", bounds.left >= 0f)
            assertTrue("[$label] Expected $tag right ($rightDp) <= $maxRight", rightDp <= maxRight + 0.5.dp)
            if (previousRightPx >= 0f) {
                assertTrue(
                    "[$label] Expected $tag (left=${bounds.left}) not to overlap previous (right=$previousRightPx)",
                    bounds.left >= previousRightPx - 0.5f,
                )
            }
            previousRightPx = bounds.right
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

    private fun SemanticsNodeInteraction.assertTouchHeightAtLeast(minHeight: Dp): SemanticsNodeInteraction {
        val node = fetchSemanticsNode()
        val touchBounds = node.touchBoundsInRoot
        val heightDp = with(node.layoutInfo.density) { touchBounds.height.toDp() }
        assertTrue("Expected touch height >= $minHeight, was $heightDp", heightDp >= minHeight)
        return this
    }
}
