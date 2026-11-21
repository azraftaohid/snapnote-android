package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.data.PostCaptureBehavior
import com.example.data.SnapNoteRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsRobolectricTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<SettingsActivity>()

    private fun repo(): SnapNoteRepository {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return SnapNoteRepository.getInstance(context)
    }

    @Before
    fun setUp() = runBlocking {
        repo().resetSettingsToDefaults()
    }

    @After
    fun tearDown() = runBlocking {
        repo().resetSettingsToDefaults()
    }

    @Test
    fun settings_headerAndCleanSectionTitles_omitNumberedKickersAndTopResetButton() {
        composeTestRule.waitForIdle()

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
        composeTestRule.waitForIdle()

        // Modify a setting away from default
        composeTestRule.onNodeWithTag("setting_behavior_freehand_sketch").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("setting_behavior_freehand_sketch").assertIsSelected()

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
            assertEquals(PostCaptureBehavior.FREEHAND_SKETCH, repo().settingsFlow.first().postCaptureBehavior)
        }

        // Open dialog again and confirm reset
        composeTestRule.onNodeWithTag("reset_settings_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("confirm_reset_settings_button").performClick()
        composeTestRule.waitForIdle()

        // Confirmation snackbar appears and setting returns to INSTANT_TEXT
        composeTestRule.onNodeWithText("Settings restored to defaults").assertIsDisplayed()
        runBlocking {
            assertEquals(PostCaptureBehavior.INSTANT_TEXT, repo().settingsFlow.first().postCaptureBehavior)
        }
    }
}
