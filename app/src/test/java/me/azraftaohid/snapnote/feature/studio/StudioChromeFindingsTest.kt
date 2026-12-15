package me.azraftaohid.snapnote.feature.studio

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import me.azraftaohid.snapnote.MainActivity
import me.azraftaohid.snapnote.core.designsystem.AnnotationPalette
import me.azraftaohid.snapnote.core.designsystem.LocalFontProvider
import me.azraftaohid.snapnote.core.designsystem.ShutterAmber
import me.azraftaohid.snapnote.core.designsystem.SnapNoteTheme
import me.azraftaohid.snapnote.core.designsystem.StudioCyan
import me.azraftaohid.snapnote.core.model.ActiveAnnotationTool
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.TextBgStyle
import me.azraftaohid.snapnote.core.rendering.FontProvider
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

/** Regression tests for the Studio UI-redesign review findings (A1, A4, A5, A6, A12, B4, B9). */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h780dp", application = HiltTestApplication::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StudioChromeFindingsTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var fontProvider: FontProvider

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    private fun setThemedContent(
        fontScale: Float = 1f,
        content: @Composable () -> Unit,
    ) {
        composeTestRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                val base = LocalDensity.current
                CompositionLocalProvider(
                    LocalDensity provides Density(base.density, fontScale),
                    LocalFontProvider provides fontProvider,
                ) {
                    SnapNoteTheme { Box { content() } }
                }
            }
        }
        composeTestRule.waitForIdle()
    }

    @Composable
    private fun TopBar(
        isLoading: Boolean = false,
        isSaving: Boolean = false,
    ) {
        StudioTopBar(
            canUndo = true,
            canRedo = true,
            hasAnnotations = true,
            isLoading = isLoading,
            isSaving = isSaving,
            isSharing = false,
            onRetake = {},
            onUndo = {},
            onRedo = {},
            onShare = {},
            onSave = {},
            onClearAll = {},
            onOpenSettings = {},
        )
    }

    @Composable
    private fun Dock(state: StudioUiState) {
        StudioBottomToolDock(
            uiState = state,
            fontProvider = fontProvider,
            onSelectTool = {},
            onAddNewText = {},
            onSelectTextColor = {},
            onSelectTextBgStyle = {},
            onSelectTextFont = {},
            onSelectBrushType = {},
            onSelectBrushColor = {},
        )
    }

    // A1: the labelled Save pill must show on a 360dp phone, at 1.0x and 1.3x font scale, without overlap.
    @Test
    fun topBar_at360dp_showsLabelledSavePill_withoutOverlap() {
        listOf(1f, 1.3f).forEach { scale ->
            setThemedContent(fontScale = scale) { TopBar() }

            val save = composeTestRule.onNodeWithTag("save_snap_button").boundsDp()
            val share = composeTestRule.onNodeWithTag("share_snap_button").boundsDp()
            val overflow = composeTestRule.onNodeWithTag("studio_overflow_button").boundsDp()
            val redo = composeTestRule.onNodeWithTag("redo_button").boundsDp()

            assertTrue("Save should be the labelled pill at scale $scale, width=${save.width}", save.width > 60.dp)
            assertTrue("Share overlaps Undo/Redo at scale $scale", share.left >= redo.right)
            assertTrue("Save overlaps Share at scale $scale", save.left >= share.right)
            assertTrue("Overflow overlaps Save at scale $scale", overflow.left >= save.right)
            assertTrue("Overflow is clipped at scale $scale (right=${overflow.right})", overflow.right <= 360.dp)
        }
    }

    // A6: the visible "Save" label must not be announced in addition to "Save & Export".
    @Test
    fun saveButton_announcesOnlyItsContentDescription() {
        setThemedContent { TopBar() }

        composeTestRule
            .onNodeWithTag("save_snap_button")
            .assertContentDescriptionEquals("Save & Export")
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Text))
    }

    // B4: the Save CTA dims whenever it is disabled, including while the draft is still loading.
    @Test
    fun saveButton_isDisabledAndDimmedWhileLoading() {
        setThemedContent { TopBar(isLoading = true) }

        composeTestRule.onNodeWithTag("save_snap_button").assertIsNotEnabled()
        assertEquals(ShutterAmber, saveCtaFill(enabled = true))
        assertTrue(saveCtaFill(enabled = false).alpha < 1f)
    }

    // A6: "Add Text" pill is announced once, not as "Text, Add Text".
    @Test
    fun addTextPill_announcesOnlyItsContentDescription() {
        setThemedContent { Dock(dockState(ActiveAnnotationTool.TEXT)) }

        composeTestRule
            .onNodeWithTag("add_another_text_button")
            .assertContentDescriptionEquals("Add Text")
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Text))
    }

    // A5: Studio's dock uses the short SCREEN_SPECS §2.3 labels.
    @Test
    fun textDock_usesShortStyleLabels() {
        setThemedContent { Dock(dockState(ActiveAnnotationTool.TEXT)) }

        mapOf(
            TextBgStyle.TRANSLUCENT_PILL to "Glass",
            TextBgStyle.SOLID_BANNER to "Solid",
            TextBgStyle.OUTLINE_SHADOW to "Shadow",
            TextBgStyle.TECHNICAL_STAMP to "Stamp",
        ).forEach { (style, label) ->
            composeTestRule.onNodeWithTag("editor_text_bg_${style.name.lowercase()}").assertTextEquals(label)
        }
    }

    @Test
    fun sketchDock_usesShortBrushLabels() {
        setThemedContent { Dock(dockState(ActiveAnnotationTool.SKETCH)) }

        mapOf(
            BrushType.INK_PEN to "Pen",
            BrushType.HIGHLIGHTER to "Marker",
            BrushType.ARROW_CALLOUT to "Arrow",
            BrushType.NEON_GLOW to "Glow",
        ).forEach { (brush, label) ->
            composeTestRule.onNodeWithTag("editor_brush_type_${brush.name.lowercase()}").assertTextEquals(label)
        }
    }

    // A12: mode tabs run on the shared segmented control, keep their tags, expose Role.Tab.
    @Test
    fun modeTabs_exposeTabRole_selection_andDisableWhileSaving() {
        setThemedContent { Dock(dockState(ActiveAnnotationTool.SKETCH)) }

        composeTestRule
            .onNodeWithTag("mode_tab_sketch")
            .assertIsSelected()
            .assertIsEnabled()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
        composeTestRule
            .onNodeWithTag("mode_tab_text")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))

        setThemedContent { Dock(dockState(ActiveAnnotationTool.SKETCH, isSaving = true)) }

        composeTestRule.onNodeWithTag("mode_tab_text").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("mode_tab_sketch").assertIsNotEnabled()
    }

    // Device finding: in the 248dp landscape side dock at 1.3x font scale, 14dp segment padding clipped "Sketch" to
    // "Sket…". The mode tabs use 8dp so both labels fit on one unclipped line.
    @Test
    @Config(qualifiers = "w640dp-h360dp-land")
    fun sideDockModeTabs_at1_3xFontScale_doNotEllipsizeLabels() {
        listOf(ActiveAnnotationTool.TEXT, ActiveAnnotationTool.SKETCH).forEach { tool ->
            setThemedContent(fontScale = 1.3f) {
                StudioSideToolDock(
                    uiState = dockState(tool),
                    fontProvider = fontProvider,
                    onSelectTool = {},
                    onAddNewText = {},
                    onSelectTextColor = {},
                    onSelectTextBgStyle = {},
                    onSelectTextFont = {},
                    onSelectBrushType = {},
                    onSelectBrushColor = {},
                )
            }
            listOf("Text", "Sketch").forEach { label ->
                val node = composeTestRule.onNodeWithText(label, useUnmergedTree = true)
                val layout = node.textLayout()
                assertEquals("[$tool] \"$label\" wrapped", 1, layout.lineCount)
                assertTrue("[$tool] \"$label\" ellipsized", !layout.isLineEllipsized(0))
                val lineWidth = layout.multiParagraph.getLineWidth(0)
                assertTrue(
                    "[$tool] \"$label\" clipped: line $lineWidth > box ${layout.size.width}",
                    lineWidth <= layout.size.width + 0.5f,
                )
            }
        }
    }

    // B9: color swatches are disabled while saving, in both Text and Sketch docks.
    @Test
    fun colorSwatches_areDisabledWhileSaving() {
        setThemedContent { Dock(dockState(ActiveAnnotationTool.TEXT, isSaving = true)) }
        AnnotationPalette.indices.forEach { composeTestRule.onNodeWithTag("editor_text_color_$it").assertIsNotEnabled() }

        setThemedContent { Dock(dockState(ActiveAnnotationTool.SKETCH, isSaving = true)) }
        AnnotationPalette.indices.forEach { composeTestRule.onNodeWithTag("editor_brush_color_$it").assertIsNotEnabled() }

        setThemedContent { Dock(dockState(ActiveAnnotationTool.SKETCH)) }
        composeTestRule.onNodeWithTag("editor_brush_color_0").assertIsEnabled()
    }

    // A4: the slider value badge must not clip vertically (>= 1.15x) or horizontally (>= 1.5x).
    @Test
    fun edgeSliderReadout_doesNotClip_atLargeFontScales() {
        listOf(1f, 1.15f, 1.5f, 2f).forEach { scale ->
            setThemedContent(fontScale = scale) {
                StudioVerticalEdgeSlider(
                    value = 22f,
                    valueRange = 2f..22f,
                    readout = "22dp",
                    accentColor = StudioCyan,
                    contentDescription = "Brush stroke width",
                    testTag = "slider",
                    height = 184.dp,
                    enabled = true,
                    onValueChange = {},
                )
            }

            val readout = composeTestRule.onNodeWithText("22dp", useUnmergedTree = true)
            val box = readout.fetchSemanticsNode().boundsInRoot
            val layout = readout.textLayout()
            val lineWidth = layout.multiParagraph.getLineWidth(0)
            // The text box (inside the badge padding) must be at least as large as the laid-out text.
            assertTrue("Readout clipped horizontally at font scale $scale ($lineWidth > ${box.width})", lineWidth <= box.width + 0.5f)
            assertTrue(
                "Readout clipped vertically at font scale $scale (${layout.multiParagraph.height} > ${box.height})",
                layout.multiParagraph.height <= box.height + 0.5f,
            )
            assertEquals("Readout wrapped at font scale $scale", 1, layout.lineCount)
        }
    }

    private fun dockState(
        tool: ActiveAnnotationTool,
        isSaving: Boolean = false,
    ): StudioUiState = StudioUiState(draftId = "chrome-findings", isLoading = false, activeTool = tool, isSaving = isSaving)

    private data class DpRect(
        val left: Dp,
        val right: Dp,
    ) {
        val width: Dp get() = right - left
    }

    private fun SemanticsNodeInteraction.boundsDp(): DpRect {
        val node = fetchSemanticsNode()
        val bounds = node.boundsInRoot
        return with(node.layoutInfo.density) { DpRect(bounds.left.toDp(), bounds.right.toDp()) }
    }

    private fun SemanticsNodeInteraction.textLayout(): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        val action = fetchSemanticsNode().config.getOrNull(SemanticsActions.GetTextLayoutResult)
        assertNotNull("Readout exposes no text layout", action)
        action!!.action?.invoke(results)
        return results.single()
    }
}
