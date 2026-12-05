package me.azraftaohid.snapnote.feature.studio

import android.graphics.Bitmap
import android.graphics.Color
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import me.azraftaohid.snapnote.MainActivity
import me.azraftaohid.snapnote.core.designsystem.LocalFontProvider
import me.azraftaohid.snapnote.core.model.ActiveAnnotationTool
import me.azraftaohid.snapnote.core.model.AnnotationDoc
import me.azraftaohid.snapnote.core.model.TextOverlayItem
import me.azraftaohid.snapnote.core.rendering.AnnotationRenderer
import me.azraftaohid.snapnote.core.rendering.FontProvider
import me.azraftaohid.snapnote.ui.theme.MyApplicationTheme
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

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    @Test
    fun topBar_atW320dpH640dp_fitsAllVisible48dpActionsWithoutOverlap_andOverflowExposesClearAndSettings() {
        val bitmap = Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.DKGRAY) }
        var clearClicked = false
        var settingsClicked = false

        composeTestRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                CompositionLocalProvider(LocalFontProvider provides fontProvider) {
                    MyApplicationTheme {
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
