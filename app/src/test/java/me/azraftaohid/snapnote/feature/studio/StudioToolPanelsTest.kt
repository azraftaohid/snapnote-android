package me.azraftaohid.snapnote.feature.studio

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onParent
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import me.azraftaohid.snapnote.MainActivity
import me.azraftaohid.snapnote.core.designsystem.AnnotationPalette
import me.azraftaohid.snapnote.core.designsystem.LocalFontProvider
import me.azraftaohid.snapnote.core.designsystem.SnapNoteTheme
import me.azraftaohid.snapnote.core.designsystem.labelRes
import me.azraftaohid.snapnote.core.model.ActiveAnnotationTool
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.TextBgStyle
import me.azraftaohid.snapnote.core.model.TextFontOption
import me.azraftaohid.snapnote.core.rendering.FontProvider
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
 * D2: Studio dock panels (Text + Sketch) — short dock labels, selection, radio/button semantics, 48dp targets,
 * and the disabled state while a save is in flight.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h780dp", application = HiltTestApplication::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StudioToolPanelsTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var fontProvider: FontProvider

    private val toolSelections = mutableListOf<ActiveAnnotationTool>()
    private val bgSelections = mutableListOf<TextBgStyle>()
    private val fontSelections = mutableListOf<TextFontOption>()
    private val brushSelections = mutableListOf<BrushType>()
    private val textColorSelections = mutableListOf<Int>()
    private val brushColorSelections = mutableListOf<Int>()
    private var addTextClicks = 0

    private val shortBgLabels =
        mapOf(
            TextBgStyle.TRANSLUCENT_PILL to "Glass",
            TextBgStyle.SOLID_BANNER to "Solid",
            TextBgStyle.OUTLINE_SHADOW to "Shadow",
            TextBgStyle.TECHNICAL_STAMP to "Stamp",
        )

    private val shortBrushLabels =
        mapOf(
            BrushType.INK_PEN to "Pen",
            BrushType.HIGHLIGHTER to "Marker",
            BrushType.ARROW_CALLOUT to "Arrow",
            BrushType.NEON_GLOW to "Glow",
        )

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    @Test
    fun textBgSegments_useShortLabels_radioSemantics_48dpTargets_andSelectionMoves() {
        val state = setDock(dockState(ActiveAnnotationTool.TEXT))

        shortBgLabels.forEach { (style, label) ->
            composeTestRule
                .onNodeWithTag(bgTag(style))
                // Off-screen pills in the scrolling row report clipped (zero) touch bounds until scrolled in.
                .performScrollTo()
                .assertTextEquals(label)
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
                .assertTouchSizeAtLeast(48.dp)
        }
        composeTestRule.onNodeWithTag(bgTag(TextBgStyle.TRANSLUCENT_PILL)).assertIsSelected()
        composeTestRule
            .onNodeWithTag(bgTag(TextBgStyle.TRANSLUCENT_PILL))
            .onParent()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup))

        composeTestRule.onNodeWithTag(bgTag(TextBgStyle.TECHNICAL_STAMP)).performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf(TextBgStyle.TECHNICAL_STAMP), bgSelections)
        assertEquals(TextBgStyle.TECHNICAL_STAMP, state.value.pendingTextBgStyle)
        composeTestRule.onNodeWithTag(bgTag(TextBgStyle.TECHNICAL_STAMP)).assertIsSelected()
        composeTestRule.onNodeWithTag(bgTag(TextBgStyle.TRANSLUCENT_PILL)).assertIsNotSelected()
    }

    @Test
    fun textFontSegments_useFontLabels_radioSemantics_48dpTargets_andSelectionMoves() {
        val state = setDock(dockState(ActiveAnnotationTool.TEXT))
        val resources = composeTestRule.activity.resources

        TextFontOption.entries.forEach { font ->
            composeTestRule
                .onNodeWithTag(fontTag(font))
                // Off-screen pills in the scrolling row report clipped (zero) touch bounds until scrolled in.
                .performScrollTo()
                .assertTextEquals(resources.getString(font.labelRes()))
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
                .assertTouchSizeAtLeast(48.dp)
        }
        composeTestRule.onNodeWithTag(fontTag(TextFontOption.DISPLAY_GROTESK)).assertIsSelected()

        val target = TextFontOption.entries.last()
        composeTestRule.onNodeWithTag(fontTag(target)).performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf(target), fontSelections)
        assertEquals(target, state.value.pendingTextFont)
        composeTestRule.onNodeWithTag(fontTag(target)).assertIsSelected()
        composeTestRule.onNodeWithTag(fontTag(TextFontOption.DISPLAY_GROTESK)).assertIsNotSelected()
    }

    @Test
    fun addTextPill_isA48dpButton_withSingleDescription_andInvokesCallback() {
        setDock(dockState(ActiveAnnotationTool.TEXT))

        composeTestRule
            .onNodeWithTag("add_another_text_button")
            .assertContentDescriptionEquals("Add Text")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Text))
            .assertTouchSizeAtLeast(48.dp)
            .assertIsEnabled()
            .performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, addTextClicks)
    }

    @Test
    fun brushPills_useShortLabels_radioSemantics_48dpTargets_andSelectionMoves() {
        val state = setDock(dockState(ActiveAnnotationTool.SKETCH))

        shortBrushLabels.forEach { (brush, label) ->
            composeTestRule
                .onNodeWithTag(brushTag(brush))
                // Off-screen pills in the scrolling row report clipped (zero) touch bounds until scrolled in.
                .performScrollTo()
                .assertTextEquals(label)
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
                .assertTouchSizeAtLeast(48.dp)
        }
        composeTestRule.onNodeWithTag(brushTag(BrushType.INK_PEN)).assertIsSelected()
        composeTestRule
            .onNodeWithTag(brushTag(BrushType.INK_PEN))
            .onParent()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup))

        composeTestRule.onNodeWithTag(brushTag(BrushType.NEON_GLOW)).performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf(BrushType.NEON_GLOW), brushSelections)
        assertEquals(BrushType.NEON_GLOW, state.value.brushType)
        composeTestRule.onNodeWithTag(brushTag(BrushType.NEON_GLOW)).assertIsSelected()
        composeTestRule.onNodeWithTag(brushTag(BrushType.INK_PEN)).assertIsNotSelected()
    }

    @Test
    fun modeTabs_switchTool_withTabRoleAnd48dpTargets() {
        val state = setDock(dockState(ActiveAnnotationTool.TEXT))

        listOf("mode_tab_text", "mode_tab_sketch").forEach { tag ->
            composeTestRule
                .onNodeWithTag(tag)
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
                .assertTouchSizeAtLeast(48.dp)
        }
        composeTestRule.onNodeWithTag("mode_tab_text").assertIsSelected()

        composeTestRule.onNodeWithTag("mode_tab_sketch").performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf(ActiveAnnotationTool.SKETCH), toolSelections)
        composeTestRule.onNodeWithTag("mode_tab_sketch").assertIsSelected()
        composeTestRule.onNodeWithTag(brushTag(BrushType.INK_PEN)).assertIsSelected()
        assertEquals(ActiveAnnotationTool.SKETCH, state.value.activeTool)
    }

    @Test
    fun textDock_whileSaving_disablesEveryControl_andIgnoresClicks() {
        setDock(dockState(ActiveAnnotationTool.TEXT, isSaving = true))

        val tags =
            listOf("add_another_text_button", "mode_tab_text", "mode_tab_sketch") +
                TextBgStyle.entries.map(::bgTag) +
                TextFontOption.entries.map(::fontTag) +
                AnnotationPalette.indices.map { "editor_text_color_$it" }
        tags.forEach { tag -> composeTestRule.onNodeWithTag(tag).assertIsNotEnabled() }

        composeTestRule.onNodeWithTag("add_another_text_button").performClick()
        composeTestRule.onNodeWithTag(bgTag(TextBgStyle.SOLID_BANNER)).performScrollTo().performClick()
        composeTestRule.onNodeWithTag(fontTag(TextFontOption.entries.last())).performScrollTo().performClick()
        composeTestRule.onNodeWithTag("editor_text_color_3").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("mode_tab_sketch").performClick()
        composeTestRule.waitForIdle()

        assertEquals(0, addTextClicks)
        assertTrue(bgSelections.isEmpty())
        assertTrue(fontSelections.isEmpty())
        assertTrue(textColorSelections.isEmpty())
        assertTrue(toolSelections.isEmpty())
    }

    @Test
    fun sketchDock_whileSaving_disablesEveryControl_andIgnoresClicks() {
        setDock(dockState(ActiveAnnotationTool.SKETCH, isSaving = true))

        val tags =
            listOf("mode_tab_text", "mode_tab_sketch") +
                BrushType.entries.map(::brushTag) +
                AnnotationPalette.indices.map { "editor_brush_color_$it" }
        tags.forEach { tag -> composeTestRule.onNodeWithTag(tag).assertIsNotEnabled() }

        composeTestRule.onNodeWithTag(brushTag(BrushType.HIGHLIGHTER)).performScrollTo().performClick()
        composeTestRule.onNodeWithTag("editor_brush_color_2").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("mode_tab_text").performClick()
        composeTestRule.waitForIdle()

        assertTrue(brushSelections.isEmpty())
        assertTrue(brushColorSelections.isEmpty())
        assertTrue(toolSelections.isEmpty())
    }

    @Test
    fun colorSwatches_selectAndRemainEnabled_whenNotSaving() {
        val state = setDock(dockState(ActiveAnnotationTool.SKETCH))

        composeTestRule
            .onNodeWithTag("editor_brush_color_3")
            .performScrollTo()
            .assertIsEnabled()
            .performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf(AnnotationPalette[3]), brushColorSelections)
        assertEquals(AnnotationPalette[3], state.value.brushColorArgb)
        composeTestRule.onNodeWithTag("editor_brush_color_3").assertIsSelected()
    }

    private fun dockState(
        tool: ActiveAnnotationTool,
        isSaving: Boolean = false,
    ): StudioUiState =
        StudioUiState(
            draftId = "tool-panels",
            isLoading = false,
            activeTool = tool,
            isSaving = isSaving,
        )

    private fun setDock(initial: StudioUiState): MutableState<StudioUiState> {
        val state = mutableStateOf(initial)
        composeTestRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                CompositionLocalProvider(LocalFontProvider provides fontProvider) {
                    SnapNoteTheme {
                        Box {
                            StudioBottomToolDock(
                                uiState = state.value,
                                fontProvider = fontProvider,
                                onSelectTool = { tool ->
                                    toolSelections += tool
                                    state.value = state.value.copy(activeTool = tool)
                                },
                                onAddNewText = { addTextClicks++ },
                                onSelectTextColor = { color ->
                                    textColorSelections += color
                                    state.value = state.value.copy(pendingTextColorArgb = color)
                                },
                                onSelectTextBgStyle = { style ->
                                    bgSelections += style
                                    state.value = state.value.copy(pendingTextBgStyle = style)
                                },
                                onSelectTextFont = { font ->
                                    fontSelections += font
                                    state.value = state.value.copy(pendingTextFont = font)
                                },
                                onSelectBrushType = { brush ->
                                    brushSelections += brush
                                    state.value = state.value.copy(brushType = brush)
                                },
                                onSelectBrushColor = { color ->
                                    brushColorSelections += color
                                    state.value = state.value.copy(brushColorArgb = color)
                                },
                            )
                        }
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        return state
    }

    private fun bgTag(style: TextBgStyle): String = "editor_text_bg_${style.name.lowercase()}"

    private fun fontTag(font: TextFontOption): String = "editor_text_font_${font.name.lowercase()}"

    private fun brushTag(brush: BrushType): String = "editor_brush_type_${brush.name.lowercase()}"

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
