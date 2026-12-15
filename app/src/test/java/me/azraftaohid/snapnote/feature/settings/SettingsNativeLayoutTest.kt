package me.azraftaohid.snapnote.feature.settings

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import me.azraftaohid.snapnote.MainActivity
import me.azraftaohid.snapnote.core.designsystem.LocalFontProvider
import me.azraftaohid.snapnote.core.designsystem.SnapNoteTheme
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.SnapNoteSettings
import me.azraftaohid.snapnote.core.model.TextBgStyle
import me.azraftaohid.snapnote.core.model.TextFontOption
import me.azraftaohid.snapnote.core.rendering.FontProvider
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import javax.inject.Inject

/** Layout checks that need real (native) text metrics at the narrowest supported width (w320dp). */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w320dp-h640dp", application = HiltTestApplication::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SettingsNativeLayoutTest {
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

    @Test
    fun maxSizeBadge_staysInsideBanner_forEveryFontAndStyle_atW320GroupWidth() {
        var font by mutableStateOf(TextFontOption.DISPLAY_GROTESK)
        var style by mutableStateOf(TextBgStyle.TRANSLUCENT_PILL)
        var sizeSp by mutableStateOf(SnapNoteSettings.MIN_TEXT_SIZE_SP)

        composeTestRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                CompositionLocalProvider(LocalFontProvider provides fontProvider) {
                    SnapNoteTheme {
                        // 320dp screen - 2×16dp list margins - 2×16dp group padding.
                        Box(modifier = Modifier.width(256.dp)) {
                            TextLivePreviewBanner(
                                bgStyle = style,
                                font = font,
                                colorArgb = 0xFFFFFFFF.toInt(),
                                textSizeSp = sizeSp,
                            )
                        }
                    }
                }
            }
        }

        TextFontOption.entries.forEach { option ->
            TextBgStyle.entries.forEach { bgStyle ->
                font = option
                style = bgStyle
                sizeSp = SnapNoteSettings.MIN_TEXT_SIZE_SP
                composeTestRule.waitForIdle()
                // SemanticsNode.size reads live layout, so snapshot it before changing state.
                val minBadgeHeight = badge().size.height

                sizeSp = SnapNoteSettings.MAX_TEXT_SIZE_SP
                composeTestRule.waitForIdle()
                val banner = composeTestRule.onNodeWithTag("settings_text_live_preview").fetchSemanticsNode()
                val maxBadge = badge()
                val label = "$option/$bgStyle"

                assertTrue(
                    "$label badge should grow with size ($minBadgeHeight -> ${maxBadge.size.height})",
                    maxBadge.size.height > minBadgeHeight,
                )
                assertTrue("$label badge top clipped", maxBadge.positionInRoot.y >= banner.positionInRoot.y)
                assertTrue(
                    "$label badge bottom clipped",
                    maxBadge.positionInRoot.y + maxBadge.size.height <= banner.positionInRoot.y + banner.size.height,
                )
                assertTrue("$label badge left clipped", maxBadge.positionInRoot.x >= banner.positionInRoot.x)
                assertTrue(
                    "$label badge right clipped",
                    maxBadge.positionInRoot.x + maxBadge.size.width <= banner.positionInRoot.x + banner.size.width,
                )
            }
        }
    }

    @Test
    fun selectedPillPastScrollEdge_isScrolledIntoViewWithinItsRow() {
        val uiState =
            SettingsUiState(
                settings =
                    SnapNoteSettings(
                        defaultBrushType = BrushType.NEON_GLOW,
                        defaultTextFont = TextFontOption.MONO_CODE,
                    ),
            )
        composeTestRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                CompositionLocalProvider(LocalFontProvider provides fontProvider) {
                    SnapNoteTheme {
                        SettingsScreen(
                            uiState = uiState,
                            onNavigateBack = {},
                            onSelectPostCaptureBehavior = {},
                            onToggleAutoKeyboard = {},
                            onSelectDefaultTextBg = {},
                            onSelectDefaultTextFont = {},
                            onChangeDefaultTextSize = {},
                            onSelectDefaultTextColor = {},
                            onSelectDefaultBrushType = {},
                            onSelectDefaultBrushColor = {},
                            onChangeDefaultBrushWidth = {},
                            onSelectCameraAspectRatio = {},
                            onToggleTimestamp = {},
                            onToggleGrid = {},
                            onToggleHaptics = {},
                            onToggleWorkflowHints = {},
                            onResetDefaults = {},
                            onClearAllSnaps = {},
                            onSnackbarHandled = {},
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        val list = composeTestRule.onNodeWithTag("settings_list")

        // Touch bounds are clipped to the pill row's viewport: a partly hidden pill measures < its width.
        list.performScrollToNode(hasTestTag("setting_text_size_slider"))
        composeTestRule.waitForIdle()
        assertFullyVisible("setting_text_font_mono_code")

        list.performScrollToNode(hasTestTag("setting_brush_width_slider"))
        composeTestRule.waitForIdle()
        assertFullyVisible("setting_brush_type_neon_glow")
    }

    private fun assertFullyVisible(tag: String) {
        val node = composeTestRule.onNodeWithTag(tag).assertIsSelected().fetchSemanticsNode()
        val visibleWidth = node.touchBoundsInRoot.width
        assertTrue(
            "$tag visible width $visibleWidth must equal its laid-out width ${node.size.width}",
            visibleWidth >= node.size.width - 1f,
        )
    }

    private fun badge(): SemanticsNode =
        composeTestRule
            .onNodeWithTag("settings_text_live_preview_badge", useUnmergedTree = true)
            .fetchSemanticsNode()
}
