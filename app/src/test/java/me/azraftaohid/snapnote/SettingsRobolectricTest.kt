package me.azraftaohid.snapnote

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import me.azraftaohid.snapnote.core.data.SettingsRepository
import me.azraftaohid.snapnote.core.model.CameraAspectRatio
import me.azraftaohid.snapnote.core.model.PostCaptureBehavior
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import javax.inject.Inject

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApplication::class)
class SettingsRobolectricTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var settingsRepository: SettingsRepository

    private fun openSettingsFromCamera() {
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("open_settings_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_list").assertIsDisplayed()
    }

    @Before
    fun setUp() {
        hiltRule.inject()
        runBlocking {
            settingsRepository.resetToDefaults()
        }
    }

    @After
    fun tearDown() {
        runBlocking {
            settingsRepository.resetToDefaults()
        }
    }

    @Test
    fun settings_headerAndCleanSectionTitles_omitNumberedKickersAndTopResetButton() {
        openSettingsFromCamera()

        // Clean title with no subtitle and no duplicate top-bar reset button
        composeTestRule.onNodeWithText("Settings").assertIsDisplayed()
        composeTestRule.onNodeWithText("POST-SHUTTER WORKFLOW", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithTag("reset_settings_top_button").assertDoesNotExist()

        // Section 1 visible immediately without "01 /" prefix
        composeTestRule.onNodeWithText("After Capture").assertIsDisplayed()
        composeTestRule.onNodeWithText("01 /", substring = true).assertDoesNotExist()

        // Scroll through remaining sections and verify clean titles without numbered prefixes
        val list = composeTestRule.onNodeWithTag("settings_list")
        list.performScrollToNode(hasText("Text Defaults"))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Text Defaults").assertIsDisplayed()
        composeTestRule.onNodeWithText("02 /", substring = true).assertDoesNotExist()

        list.performScrollToNode(hasText("Sketch Defaults"))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Sketch Defaults").assertIsDisplayed()
        composeTestRule.onNodeWithText("03 /", substring = true).assertDoesNotExist()

        list.performScrollToNode(hasText("Camera & Export"))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Camera & Export").assertIsDisplayed()
        composeTestRule.onNodeWithText("04 /", substring = true).assertDoesNotExist()
    }

    @Test
    fun settings_resetToDefaults_requiresConfirmationAndRestoresDefaults() {
        openSettingsFromCamera()

        // Modify a setting away from default
        composeTestRule.onNodeWithTag("setting_behavior_freehand_sketch").performClick()
        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            runCatching {
                composeTestRule.onNodeWithTag("setting_behavior_freehand_sketch").assertIsSelected()
                true
            }.getOrDefault(false)
        }

        // Scroll to bottom Reset to Defaults button and open confirmation dialog
        val list = composeTestRule.onNodeWithTag("settings_list")
        list.performScrollToNode(hasTestTag("reset_settings_button"))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("reset_settings_button").performClick()
        composeTestRule.waitForIdle()

        // Dialog appears; cancelling keeps the modified setting
        composeTestRule.onNodeWithText("Reset all settings?").assertIsDisplayed()
        composeTestRule.onNodeWithTag("cancel_reset_settings_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Reset all settings?").assertDoesNotExist()
        runBlocking {
            assertEquals(PostCaptureBehavior.FREEHAND_SKETCH, settingsRepository.settings.first().postCaptureBehavior)
        }

        // Open dialog again and confirm reset
        composeTestRule.onNodeWithTag("reset_settings_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("confirm_reset_settings_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            runBlocking {
                settingsRepository.settings.first().postCaptureBehavior == PostCaptureBehavior.INSTANT_TEXT
            }
        }

        // Confirmation snackbar appears and setting returns to INSTANT_TEXT
        composeTestRule.onNodeWithText("Settings restored to defaults").assertIsDisplayed()
        runBlocking {
            assertEquals(PostCaptureBehavior.INSTANT_TEXT, settingsRepository.settings.first().postCaptureBehavior)
        }
    }

    @Test
    fun settings_aspectRatioSelector_persistsAndResetsTo4By3() {
        openSettingsFromCamera()

        val list = composeTestRule.onNodeWithTag("settings_list")
        list.performScrollToNode(hasTestTag("setting_aspect_ratio_ratio_16_9"))
        composeTestRule.waitForIdle()

        // Default is 4:3; selecting 16:9 persists to repository
        composeTestRule.onNodeWithTag("setting_aspect_ratio_ratio_4_3").assertIsSelected()
        composeTestRule.onNodeWithTag("setting_aspect_ratio_ratio_16_9").performClick()
        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            runCatching {
                composeTestRule.onNodeWithTag("setting_aspect_ratio_ratio_16_9").assertIsSelected()
                true
            }.getOrDefault(false)
        }
        runBlocking {
            assertEquals(CameraAspectRatio.RATIO_16_9, settingsRepository.settings.first().cameraAspectRatio)
        }

        // Reset to Defaults restores 4:3
        list.performScrollToNode(hasTestTag("reset_settings_button"))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("reset_settings_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("confirm_reset_settings_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            runBlocking {
                settingsRepository.settings.first().cameraAspectRatio == CameraAspectRatio.RATIO_4_3
            }
        }
        composeTestRule.waitForIdle()

        runBlocking {
            assertEquals(CameraAspectRatio.RATIO_4_3, settingsRepository.settings.first().cameraAspectRatio)
        }
    }
}
