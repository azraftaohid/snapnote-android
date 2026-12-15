package me.azraftaohid.snapnote.feature.captures

import android.view.View
import android.view.ViewGroup
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GridView
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import me.azraftaohid.snapnote.MainActivity
import me.azraftaohid.snapnote.core.designsystem.SnapNoteTheme
import me.azraftaohid.snapnote.core.designsystem.StudioCircleIconButton
import me.azraftaohid.snapnote.core.designsystem.StudioScreenHeader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A8 follow-up: on a landscape phone with 3-button navigation the nav bar sits on one side. Captures
 * content centres its 640dp column inside `navigationBars ∪ displayCutout`, so the shared header must
 * use the same horizontal frame or it drifts by half the nav-bar width and its trailing toggle slides
 * under the nav bar.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w780dp-h360dp-land", application = HiltTestApplication::class)
class CapturesHeaderInsetsTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    @Test
    fun sideNavigationBar_headerClearsItAndSharesContentLeadingEdge() {
        val navBarWidth = 48.dp
        composeTestRule.activity.setContent {
            SnapNoteTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    StudioScreenHeader(
                        title = "Recent Captures",
                        backContentDescription = "Back",
                        backButtonTestTag = "header_back",
                        onNavigateBack = {},
                        trailingContent = {
                            StudioCircleIconButton(
                                icon = Icons.Default.GridView,
                                contentDescription = "Grid",
                                testTag = "header_trailing",
                                onClick = {},
                            )
                        },
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        val density = rootNode().layoutInfo.density
        val navBarPx = with(density) { navBarWidth.roundToPx() }
        composeTestRule.runOnUiThread {
            val insets =
                WindowInsetsCompat
                    .Builder()
                    .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, navBarPx, 0))
                    .build()
            val composeView: View =
                composeTestRule.activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
            ViewCompat.dispatchApplyWindowInsets(composeView, insets)
        }
        composeTestRule.waitForIdle()

        val root = rootNode().boundsInRoot
        val backLeft = boundsOf("header_back").left
        val trailingRight = boundsOf("header_trailing").right

        assertTrue(
            "Trailing header action must clear the right nav bar: right=$trailingRight, limit=${root.right - navBarPx}",
            trailingRight <= root.right - navBarPx + 0.5f,
        )

        // Leading edge of the 640dp Captures column (filter bar / grid / list) under the same insets.
        val rootWidthDp = with(density) { root.width.toDp() }
        val contentInsets = PaddingValues(end = navBarWidth)
        val expectedLeft =
            with(density) {
                (CapturesContentGutter + capturesCenteringPadding(rootWidthDp, contentInsets, LayoutDirection.Ltr)).toPx()
            }
        assertEquals("Header must share the content's leading edge", expectedLeft, backLeft, 0.5f)
        val headerWidthDp = with(density) { (trailingRight - backLeft).toDp() }
        assertEquals("Header row stays capped at 640dp", CapturesContentMaxWidth.value, headerWidthDp.value, 0.5f)
    }

    private fun rootNode(): SemanticsNode = composeTestRule.onRoot().fetchSemanticsNode()

    private fun nodeOf(tag: String): SemanticsNode = composeTestRule.onNodeWithTag(tag).fetchSemanticsNode()

    private fun boundsOf(tag: String): Rect = nodeOf(tag).boundsInRoot
}
