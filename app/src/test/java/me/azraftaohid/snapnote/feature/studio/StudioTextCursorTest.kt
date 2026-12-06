package me.azraftaohid.snapnote.feature.studio

import android.Manifest
import android.app.Application
import android.os.Looper
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import androidx.test.core.app.ApplicationProvider
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import kotlinx.coroutines.runBlocking
import me.azraftaohid.snapnote.MainActivity
import me.azraftaohid.snapnote.core.data.SettingsRepository
import me.azraftaohid.snapnote.core.data.SnapRepository
import me.azraftaohid.snapnote.core.designsystem.LocalFontProvider
import me.azraftaohid.snapnote.core.designsystem.SnapNoteTheme
import me.azraftaohid.snapnote.core.model.PostCaptureBehavior
import me.azraftaohid.snapnote.core.model.TextOverlayItem
import me.azraftaohid.snapnote.core.rendering.FontProvider
import me.azraftaohid.snapnote.feature.camera.CameraBindState
import me.azraftaohid.snapnote.feature.camera.FakeCameraSessionController
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import javax.inject.Inject

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApplication::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StudioTextCursorTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val grantCameraPermissionRule =
        object : ExternalResource() {
            override fun before() {
                val app = ApplicationProvider.getApplicationContext<Application>()
                Shadows.shadowOf(app).grantPermissions(Manifest.permission.CAMERA)
            }
        }

    @get:Rule(order = 2)
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var fakeCameraController: FakeCameraSessionController

    @Inject
    lateinit var settingsRepository: SettingsRepository

    @Inject
    lateinit var snapRepository: SnapRepository

    @Inject
    lateinit var fontProvider: FontProvider

    @Before
    fun setUp() {
        hiltRule.inject()
        fakeCameraController.reset()
        runBlocking {
            settingsRepository.resetToDefaults()
            settingsRepository.updatePostCaptureBehavior(PostCaptureBehavior.INSTANT_TEXT)
            snapRepository.clearAllSnaps()
        }
    }

    @After
    fun tearDown() {
        fakeCameraController.reset()
        runBlocking {
            settingsRepository.resetToDefaults()
            snapRepository.clearAllSnaps()
        }
    }

    private fun captureAndWaitForStudio() {
        composeTestRule.waitForIdle()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            fakeCameraController.sessionState.value.bindState == CameraBindState.Bound
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("capture_shutter_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            runCatching {
                composeTestRule.onNodeWithTag("captured_frame_canvas").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
        composeTestRule.waitForIdle()
    }

    @Test
    fun reEditingExistingTextOverlay_placesCursorAtEndAndAppendsTyping() {
        captureAndWaitForStudio()

        composeTestRule.onNodeWithTag("on_image_text_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("on_image_text_input").performTextInput("Hello")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("done_text_editing_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("on_image_text_input").assertDoesNotExist()

        val committedBadgeMatcher =
            SemanticsMatcher("committed text badge") { node ->
                node.config
                    .getOrNull(SemanticsProperties.TestTag)
                    ?.startsWith("committed_text_badge_") == true
            }
        composeTestRule.onNode(committedBadgeMatcher).assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        composeTestRule
            .onNodeWithTag("on_image_text_input")
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.TextSelectionRange, TextRange(5)))

        composeTestRule.onNodeWithTag("on_image_text_input").performTextInput(" world")
        composeTestRule.waitForIdle()

        composeTestRule
            .onNodeWithTag("on_image_text_input")
            .assertTextEquals("Hello world")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.TextSelectionRange, TextRange(11)))
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun midTextEditing_insertsAtSelectionWithoutJumpingCursorToEnd() {
        captureAndWaitForStudio()

        composeTestRule.onNodeWithTag("on_image_text_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("on_image_text_input").performTextInput("Hello")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("on_image_text_input").performTextInputSelection(TextRange(2))
        composeTestRule.waitForIdle()
        composeTestRule
            .onNodeWithTag("on_image_text_input")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.TextSelectionRange, TextRange(2)))

        composeTestRule.onNodeWithTag("on_image_text_input").performTextInput("X")
        composeTestRule.waitForIdle()

        composeTestRule
            .onNodeWithTag("on_image_text_input")
            .assertTextEquals("HeXllo")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.TextSelectionRange, TextRange(3)))
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun externalTextChangeWhileEditing_reconcilesTextAndPlacesCursorAtEnd() {
        var itemState by mutableStateOf(TextOverlayItem(id = "text-1", text = "Hello"))
        var valueChangeCalls = 0

        composeTestRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                CompositionLocalProvider(LocalFontProvider provides fontProvider) {
                    SnapNoteTheme {
                        val focusRequester = remember { FocusRequester() }
                        DirectOnImageTextField(
                            item = itemState,
                            scaleFactor = 1f,
                            fontProvider = fontProvider,
                            focusRequester = focusRequester,
                            onValueChange = { updated ->
                                valueChangeCalls += 1
                                itemState = itemState.copy(text = updated)
                            },
                            onDone = {},
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()

        // Selection-only change must not dispatch to ViewModel
        composeTestRule.onNodeWithTag("on_image_text_input").performTextInputSelection(TextRange(2))
        composeTestRule.waitForIdle()
        assertEquals(0, valueChangeCalls)

        // External clear empties the field with cursor at 0
        composeTestRule.runOnUiThread {
            itemState = itemState.copy(text = "")
        }
        composeTestRule.waitForIdle()
        composeTestRule
            .onNodeWithTag("on_image_text_input")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.TextSelectionRange, TextRange(0)))
        assertEquals("", itemState.text)

        // Typing continues to work after external clear
        composeTestRule.onNodeWithTag("on_image_text_input").performTextInput("Fresh")
        composeTestRule.waitForIdle()
        assertEquals("Fresh", itemState.text)
        composeTestRule
            .onNodeWithTag("on_image_text_input")
            .assertTextEquals("Fresh")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.TextSelectionRange, TextRange(5)))

        // External replacement places cursor at the end of the new text
        composeTestRule.runOnUiThread {
            itemState = itemState.copy(text = "External")
        }
        composeTestRule.waitForIdle()
        composeTestRule
            .onNodeWithTag("on_image_text_input")
            .assertTextEquals("External")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.TextSelectionRange, TextRange(8)))
    }

    @Test
    fun recreateWhileEditingText_preservesTextWithCursorAtEnd() {
        captureAndWaitForStudio()

        composeTestRule.onNodeWithTag("on_image_text_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("on_image_text_input").performTextInput("Restore Me")
        composeTestRule.waitForIdle()

        composeTestRule.activityRule.scenario.recreate()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            runCatching {
                composeTestRule.onNodeWithTag("on_image_text_input").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
        composeTestRule.waitForIdle()

        composeTestRule
            .onNodeWithTag("on_image_text_input")
            .assertTextEquals("Restore Me")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.TextSelectionRange, TextRange(10)))

        composeTestRule.onNodeWithTag("on_image_text_input").performTextInput("!")
        composeTestRule.waitForIdle()
        composeTestRule
            .onNodeWithTag("on_image_text_input")
            .assertTextEquals("Restore Me!")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.TextSelectionRange, TextRange(11)))
    }
}
