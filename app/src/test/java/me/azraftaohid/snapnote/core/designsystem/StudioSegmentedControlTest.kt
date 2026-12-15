package me.azraftaohid.snapnote.core.designsystem

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.GridView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onParent
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import me.azraftaohid.snapnote.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w320dp-h640dp", application = HiltTestApplication::class)
class StudioSegmentedControlTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    private enum class Mode { TEXT, SKETCH, OFF }

    private val textSegments =
        listOf(
            StudioSegment(Mode.TEXT, "Text", testTag = "seg_text"),
            StudioSegment(Mode.SKETCH, "Sketch", testTag = "seg_sketch"),
            StudioSegment(Mode.OFF, "Off", testTag = "seg_off"),
        )

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    private fun setThemedContent(content: @Composable () -> Unit) {
        composeTestRule.activityRule.scenario.onActivity { activity ->
            activity.setContent { SnapNoteTheme { Box { content() } } }
        }
        composeTestRule.waitForIdle()
    }

    @Test
    fun everySegment_hasAtLeast48dpTouchTarget_evenWhenWrappedAtW320dp() {
        setThemedContent {
            StudioSegmentedControl(
                segments = textSegments,
                selected = Mode.TEXT,
                onSelect = {},
                fillWidth = false,
            )
        }

        listOf("seg_text", "seg_sketch", "seg_off").forEach { tag ->
            composeTestRule
                .onNodeWithTag(tag)
                .assertTouchSizeAtLeast(48.dp)
        }
    }

    @Test
    fun selection_exposesRadioButtonRole_selectedState_andSelectableGroup() {
        setThemedContent {
            StudioSegmentedControl(segments = textSegments, selected = Mode.SKETCH, onSelect = {})
        }

        composeTestRule.onNodeWithTag("seg_sketch").assertIsSelected()
        composeTestRule.onNodeWithTag("seg_text").assertIsNotSelected()
        composeTestRule.onNodeWithTag("seg_off").assertIsNotSelected()
        composeTestRule
            .onNodeWithTag("seg_text")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
        composeTestRule
            .onNodeWithTag("seg_text")
            .onParent()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup))
    }

    @Test
    fun tabRole_isExposedWhenRequested() {
        setThemedContent {
            StudioSegmentedControl(
                segments = textSegments,
                selected = Mode.TEXT,
                onSelect = {},
                role = Role.Tab,
                activeContainerColor = StudioCyan,
                activeContentColor = OnStudioCyan,
            )
        }

        composeTestRule
            .onNodeWithTag("seg_off")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
        composeTestRule.onNodeWithTag("seg_text").assertIsSelected()
    }

    @Test
    fun clickingSegment_invokesCallbackWithValue_andHoistedSelectionMoves() {
        val selections = mutableListOf<Mode>()
        setThemedContent {
            var selected by remember { mutableStateOf(Mode.TEXT) }
            StudioSegmentedControl(
                segments = textSegments,
                selected = selected,
                onSelect = {
                    selections += it
                    selected = it
                },
            )
        }

        composeTestRule.onNodeWithTag("seg_off").performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf(Mode.OFF), selections)
        composeTestRule.onNodeWithTag("seg_off").assertIsSelected()
        composeTestRule.onNodeWithTag("seg_text").assertIsNotSelected()
    }

    @Test
    fun disabledControl_ignoresClicks() {
        val selections = mutableListOf<Mode>()
        setThemedContent {
            StudioSegmentedControl(
                segments = textSegments,
                selected = Mode.TEXT,
                onSelect = { selections += it },
                enabled = false,
            )
        }

        composeTestRule.onNodeWithTag("seg_sketch").assertIsNotEnabled().performClick()
        composeTestRule.waitForIdle()

        assertEquals(emptyList<Mode>(), selections)
        composeTestRule.onNodeWithTag("seg_text").assertIsNotEnabled().assertIsSelected()
        composeTestRule.onNodeWithTag("seg_sketch").assertIsNotSelected()
    }

    @Test
    fun disabledSelectedSegment_dropsFullStrengthAccentFill() {
        listOf(ShutterAmber, StudioCyan).forEach { accent ->
            val disabledFill = segmentContainerColor(selected = true, enabled = false, activeContainerColor = accent)
            assertNotEquals(accent, disabledFill)
            assertTrue("Disabled fill should be muted, alpha=${disabledFill.alpha}", disabledFill.alpha < 0.5f)
            assertEquals(accent, segmentContainerColor(selected = true, enabled = true, activeContainerColor = accent))
        }
        assertEquals(Color.Transparent, segmentContainerColor(selected = false, enabled = false, activeContainerColor = ShutterAmber))
    }

    @Test
    fun disabledSegments_dimContentTo38Percent() {
        val selectedInk = segmentContentColor(true, false, OnShutterAmber, TextSecondaryDark)
        val unselectedInk = segmentContentColor(false, false, OnShutterAmber, TextSecondaryDark)
        assertEquals(0.38f, selectedInk.alpha, 0.01f)
        assertEquals(0.38f, unselectedInk.alpha, 0.01f)
        assertEquals(TextSecondaryDark.copy(alpha = 1f), unselectedInk.copy(alpha = 1f))
        assertEquals(OnShutterAmber, segmentContentColor(true, true, OnShutterAmber, TextSecondaryDark))
        assertEquals(TextSecondaryDark, segmentContentColor(false, true, OnShutterAmber, TextSecondaryDark))
    }

    @Test
    fun iconOnlySegments_exposeLabelAsContentDescription_with48dpTargets() {
        setThemedContent {
            StudioSegmentedControl(
                segments =
                    listOf(
                        StudioSegment("grid", "Grid view", Icons.Default.GridView, iconOnly = true, testTag = "seg_grid"),
                        StudioSegment("list", "List view", Icons.AutoMirrored.Filled.List, iconOnly = true, testTag = "seg_list"),
                    ),
                selected = "grid",
                onSelect = {},
                fillWidth = false,
            )
        }

        composeTestRule
            .onNodeWithTag("seg_list")
            .assertContentDescriptionEquals("List view")
            .assertTouchSizeAtLeast(48.dp)
        composeTestRule.onNodeWithTag("seg_grid").assertIsSelected()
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
