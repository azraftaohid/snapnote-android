package me.azraftaohid.snapnote.feature.captures

import android.Manifest
import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Looper
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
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
import me.azraftaohid.snapnote.core.common.AppResult
import me.azraftaohid.snapnote.core.data.SnapRepository
import me.azraftaohid.snapnote.core.model.AnnotationDoc
import me.azraftaohid.snapnote.core.model.Snap
import me.azraftaohid.snapnote.core.model.TextOverlayItem
import me.azraftaohid.snapnote.feature.camera.FakeCameraSessionController
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
@Config(sdk = [35], qualifiers = "land", application = HiltTestApplication::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CapturesScreenLandscapeTest {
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
    lateinit var snapRepository: SnapRepository

    @Inject
    lateinit var fakeCameraController: FakeCameraSessionController

    @Before
    fun setUp() {
        hiltRule.inject()
        fakeCameraController.reset()
        runBlocking {
            snapRepository.clearAllSnaps()
        }
    }

    @After
    fun tearDown() {
        fakeCameraController.reset()
        runBlocking {
            snapRepository.clearAllSnaps()
        }
    }

    private fun seedSnap(caption: String): Snap =
        runBlocking {
            val bitmap = Bitmap.createBitmap(200, 250, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.DKGRAY) }
            try {
                val result =
                    snapRepository.saveSnap(
                        baseFileWriter = { out -> bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out) },
                        renderFileWriter = { out -> bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out) },
                        width = 200,
                        height = 250,
                        caption = caption,
                        annotations = AnnotationDoc(textOverlays = listOf(TextOverlayItem(id = "t1", text = caption))),
                    )
                (result as AppResult.Success).value
            } finally {
                bitmap.recycle()
            }
        }

    @Test
    fun landscapeCaptures_emptyAndPopulated_fitWithoutClipping_meet48dp_andSurviveRecreate() {
        val displayMetrics = ApplicationProvider.getApplicationContext<Application>().resources.displayMetrics
        val viewportWidthPx = displayMetrics.widthPixels.toFloat()
        val viewportHeightPx = displayMetrics.heightPixels.toFloat()
        assertTrue(viewportWidthPx > viewportHeightPx)

        // Open empty Captures
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("open_recent_snaps_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule
            .onNodeWithTag("recent_captures_back_button")
            .assertIsDisplayed()
            .assertContentDescriptionEquals("Back to Camera")
            .assertTouchSizeAtLeast(48.dp)
        val emptyBtnBounds =
            composeTestRule
                .onNodeWithTag("recent_captures_empty_camera_button")
                .assertIsDisplayed()
                .assertTouchSizeAtLeast(48.dp)
                .fetchSemanticsNode()
                .boundsInRoot
        assertTrue("Empty CTA clipped at bottom", emptyBtnBounds.bottom <= viewportHeightPx + 0.5f)

        // Seed a snap and verify populated card, TalkBack semantics, 48dp actions, and recreate()
        val snap = seedSnap("Landscape Card")
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            runCatching {
                composeTestRule.onNodeWithTag("saved_snap_card_${snap.id}").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        composeTestRule.onNodeWithText("1 SAVED PHOTO").assertIsDisplayed()
        composeTestRule
            .onNodeWithTag("saved_snap_card_${snap.id}")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .assert(
                SemanticsMatcher("OnClick label is Edit snap") { node ->
                    node.config.getOrNull(SemanticsActions.OnClick)?.label == "Edit snap"
                },
            ).assertTouchSizeAtLeast(48.dp)
        // Grid photo cards are taller than the 320dp-high landscape viewport: bring the footer actions into view.
        composeTestRule
            .onNodeWithTag("recent_captures_list")
            .performScrollToNode(hasTestTag("delete_snap_card_${snap.id}"))
        composeTestRule
            .onNodeWithTag("share_snap_card_${snap.id}")
            .assertContentDescriptionEquals("Share photo")
            .assertTouchSizeAtLeast(48.dp)
        composeTestRule
            .onNodeWithTag("delete_snap_card_${snap.id}")
            .assertContentDescriptionEquals("Delete photo")
            .assertTouchSizeAtLeast(48.dp)

        composeTestRule.activityRule.scenario.recreate()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            runCatching {
                composeTestRule.onNodeWithTag("saved_snap_card_${snap.id}").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
    }

    // A8: on a tablet-width landscape window the 640dp-capped header, filter bar, grid, and list share edges.
    @Test
    @Config(qualifiers = "w960dp-h600dp-land")
    fun wideLandscapeCaptures_headerFilterBarGridAndList_shareLeadingEdge() {
        val snap = seedSnap("Wide Card")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("open_recent_snaps_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            runCatching {
                composeTestRule.onNodeWithTag("saved_snap_card_${snap.id}").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        val density = nodeOf("recent_captures_back_button").layoutInfo.density
        val headerLeft = leftOf("recent_captures_back_button")
        val headerRight = rightOf("captures_view_mode_toggle")
        val filterLeft = leftOf("captures_filter_all")
        val gridCardLeft = leftOf("saved_snap_card_${snap.id}")

        // Content is actually centered (not hugging the 16dp gutter) at this width.
        val gutterPx = with(density) { 16.dp.toPx() }
        assertTrue("Header should be centered on wide screens, left=$headerLeft", headerLeft > gutterPx * 2)
        assertEquals("Filter bar must align with header", headerLeft, filterLeft, 0.5f)
        assertEquals("Grid must align with header", headerLeft, gridCardLeft, 0.5f)
        val contentWidthDp = with(density) { (headerRight - headerLeft).toDp() }
        assertEquals("Header row capped at 640dp", 640f, contentWidthDp.value, 0.5f)

        // Switch to list and check the card spans the same 640dp column.
        composeTestRule.onNodeWithTag("captures_view_mode_toggle").performClick()
        composeTestRule.waitForIdle()
        assertEquals("List must align with header", headerLeft, leftOf("saved_snap_card_${snap.id}"), 0.5f)
        assertEquals("List trailing edge must align with header", headerRight, rightOf("saved_snap_card_${snap.id}"), 0.5f)
        assertEquals("Filter bar must stay aligned in list mode", headerLeft, leftOf("captures_filter_all"), 0.5f)
    }

    private fun nodeOf(tag: String): SemanticsNode = composeTestRule.onNodeWithTag(tag).fetchSemanticsNode()

    private fun leftOf(tag: String): Float = nodeOf(tag).boundsInRoot.left

    private fun rightOf(tag: String): Float = nodeOf(tag).boundsInRoot.right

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
