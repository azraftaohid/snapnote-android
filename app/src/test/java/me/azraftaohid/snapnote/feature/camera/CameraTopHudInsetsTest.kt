package me.azraftaohid.snapnote.feature.camera

import android.view.View
import android.view.ViewGroup
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import me.azraftaohid.snapnote.MainActivity
import me.azraftaohid.snapnote.core.designsystem.SnapNoteTheme
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Device finding (360x640dp, 3-button nav): in landscape the camera HUD only padded for status-bar/cutout insets,
 * so Settings (right) or Import (left, reverse landscape) sat beneath a side nav bar.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w640dp-h360dp-land", application = HiltTestApplication::class)
class CameraTopHudInsetsTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    @Test
    fun landscape_rightNavBar_settingsStaysLeftOfIt() {
        setHud()
        val navPx = dispatchNavBar(right = true)

        val limit = rootBounds().right - navPx
        val settings = displayedBounds("open_settings_button")
        assertTrue("Settings right=${settings.right} must clear the right nav bar (limit=$limit)", settings.right <= limit + 0.5f)
    }

    @Test
    fun reverseLandscape_leftNavBar_importStaysRightOfIt() {
        setHud()
        val navPx = dispatchNavBar(right = false)

        val limit = rootBounds().left + navPx
        val import = displayedBounds("import_photo_button")
        assertTrue("Import left=${import.left} must clear the left nav bar (limit=$limit)", import.left >= limit - 0.5f)
    }

    private fun setHud() {
        composeTestRule.activity.setContent {
            SnapNoteTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    CameraTopHudBar(
                        uiState = CameraUiState(isSettingsLoaded = true),
                        showFlashStatusPill = false,
                        showAspectStatusPill = false,
                        compactVertical = true,
                        onImportPhoto = {},
                        onCycleAspectRatio = {},
                        onCycleFlashMode = {},
                        onOpenSettings = {},
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun dispatchNavBar(right: Boolean): Int {
        val navPx =
            with(
                composeTestRule
                    .onRoot()
                    .fetchSemanticsNode()
                    .layoutInfo.density,
            ) { 48.dp.roundToPx() }
        composeTestRule.runOnUiThread {
            val insets =
                WindowInsetsCompat
                    .Builder()
                    .setInsets(
                        WindowInsetsCompat.Type.navigationBars(),
                        if (right) Insets.of(0, 0, navPx, 0) else Insets.of(navPx, 0, 0, 0),
                    ).build()
            val composeView: View =
                composeTestRule.activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
            ViewCompat.dispatchApplyWindowInsets(composeView, insets)
        }
        composeTestRule.waitForIdle()
        return navPx
    }

    private fun rootBounds(): Rect = composeTestRule.onRoot().fetchSemanticsNode().boundsInRoot

    private fun displayedBounds(tag: String): Rect =
        composeTestRule
            .onNodeWithTag(tag)
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot
}
