package me.azraftaohid.snapnote.feature.settings

import android.app.Application
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import kotlinx.coroutines.runBlocking
import me.azraftaohid.snapnote.MainActivity
import me.azraftaohid.snapnote.core.data.SettingsRepository
import me.azraftaohid.snapnote.core.data.SnapRepository
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import javax.inject.Inject

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "land", application = HiltTestApplication::class)
class SettingsScreenLandscapeTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var settingsRepository: SettingsRepository

    @Inject
    lateinit var snapRepository: SnapRepository

    @Before
    fun setUp() {
        hiltRule.inject()
        runBlocking {
            settingsRepository.resetToDefaults()
            snapRepository.clearAllSnaps()
        }
    }

    @After
    fun tearDown() {
        runBlocking {
            settingsRepository.resetToDefaults()
            snapRepository.clearAllSnaps()
        }
    }

    @Test
    fun landscapeSettings_headerAndControlsFitWithinViewport_meet48dp_andSurviveRecreate() {
        val displayMetrics = ApplicationProvider.getApplicationContext<Application>().resources.displayMetrics
        val viewportWidthPx = displayMetrics.widthPixels.toFloat()
        val viewportHeightPx = displayMetrics.heightPixels.toFloat()
        assertTrue(viewportWidthPx > viewportHeightPx)

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("open_settings_button").performClick()
        composeTestRule.waitForIdle()

        val headerBounds = composeTestRule.onNodeWithTag("settings_header").fetchSemanticsNode().boundsInRoot
        val listBounds = composeTestRule.onNodeWithTag("settings_list").fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Settings list (${listBounds.top}) must sit below header (${headerBounds.bottom})",
            listBounds.top >= headerBounds.bottom - 1f,
        )

        composeTestRule
            .onNodeWithTag("settings_back_button")
            .assertIsDisplayed()
            .assertContentDescriptionEquals("Navigate back")
            .assertTouchSizeAtLeast(48.dp)

        composeTestRule
            .onNodeWithTag("setting_behavior_instant_text")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
            .assertTouchSizeAtLeast(48.dp)

        val list = composeTestRule.onNodeWithTag("settings_list")
        list.performScrollToNode(hasTestTag("setting_auto_keyboard_switch"))
        composeTestRule.waitForIdle()
        composeTestRule
            .onNodeWithTag("setting_auto_keyboard_switch")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
            .assertTouchSizeAtLeast(48.dp)

        list.performScrollToNode(hasTestTag("clear_all_snaps_button"))
        composeTestRule.waitForIdle()
        composeTestRule
            .onNodeWithTag("clear_all_snaps_button")
            .assertIsDisplayed()
            .assertTouchSizeAtLeast(48.dp)

        list.performScrollToNode(hasTestTag("reset_settings_button"))
        composeTestRule.waitForIdle()
        composeTestRule
            .onNodeWithTag("reset_settings_button")
            .assertIsDisplayed()
            .assertTouchSizeAtLeast(48.dp)

        // Recreate preserves Settings route in landscape
        composeTestRule.activityRule.scenario.recreate()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_list").assertIsDisplayed()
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
