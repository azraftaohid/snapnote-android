package me.azraftaohid.snapnote.feature.captures

import android.Manifest
import android.app.Application
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Looper
import androidx.activity.compose.setContent
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import coil3.SingletonImageLoader
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import me.azraftaohid.snapnote.MainActivity
import me.azraftaohid.snapnote.core.common.AppResult
import me.azraftaohid.snapnote.core.data.SnapRepository
import me.azraftaohid.snapnote.core.designsystem.SnapNoteTheme
import me.azraftaohid.snapnote.core.media.ShareIntentFactory
import me.azraftaohid.snapnote.core.model.AnnotationDoc
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.NormalizedPoint
import me.azraftaohid.snapnote.core.model.SketchStroke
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
// 360dp is the narrowest standard phone width and the 2-column grid target from SCREEN_SPECS §3.3
// (each Adaptive(156.dp) cell is ~158dp wide here), so both seeded cards and their footer actions fit on screen.
@Config(sdk = [35], qualifiers = "w360dp-h740dp", application = HiltTestApplication::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CapturesScreenTest {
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

    @Inject
    lateinit var shareIntentFactory: ShareIntentFactory

    @Before
    fun setUp() {
        clearFileProviderCache()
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

    private fun seedSnap(
        caption: String,
        textCount: Int = 1,
        strokeCount: Int = 1,
    ): Snap =
        runBlocking {
            val bitmap = Bitmap.createBitmap(200, 250, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.DKGRAY) }
            try {
                val overlays =
                    (1..textCount).map { idx ->
                        TextOverlayItem(id = "t_${caption}_$idx", text = "$caption $idx")
                    }
                val strokes =
                    (1..strokeCount).map { idx ->
                        SketchStroke(
                            id = "s_${caption}_$idx",
                            points = listOf(NormalizedPoint(0.2f, 0.2f), NormalizedPoint(0.8f, 0.8f)),
                            colorArgb = Color.YELLOW,
                            strokeWidthDp = 4f,
                            brushType = BrushType.INK_PEN,
                        )
                    }
                val result =
                    snapRepository.saveSnap(
                        baseFileWriter = { out -> bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out) },
                        renderFileWriter = { out -> bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out) },
                        width = 200,
                        height = 250,
                        caption = caption,
                        annotations = AnnotationDoc(textOverlays = overlays, strokes = strokes),
                    )
                (result as AppResult.Success).value
            } finally {
                bitmap.recycle()
            }
        }

    private fun openCapturesFromCamera() {
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("open_recent_snaps_button").performClick()
        composeTestRule.waitForIdle()
    }

    private fun waitForSnapCard(snapId: String) {
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            runCatching {
                composeTestRule.onNodeWithTag("saved_snap_card_$snapId").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
        composeTestRule.waitForIdle()
    }

    @Test
    fun coilImageLoader_decodesSavedSnapFileDirectly() {
        val snap = seedSnap(caption = "Coil Decode")
        val snapFile = java.io.File(ApplicationProvider.getApplicationContext<Context>().filesDir, "snaps/${snap.renderFile}")
        runBlocking {
            val request =
                ImageRequest
                    .Builder(ApplicationProvider.getApplicationContext())
                    .data(snapFile)
                    .size(128)
                    .build()
            val result = SingletonImageLoader.get(ApplicationProvider.getApplicationContext()).execute(request)
            if (result is ErrorResult) {
                throw AssertionError("Coil failed to load ${snapFile.path}: ${result.throwable}", result.throwable)
            }
            assertTrue(result is SuccessResult)
        }

        composeTestRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                SnapNoteTheme {
                    CapturesRoute(
                        listState = rememberLazyListState(),
                        shareIntentFactory = shareIntentFactory,
                        onNavigateBack = {},
                        onOpenStudio = { _, _ -> },
                    )
                }
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            runCatching {
                composeTestRule
                    .onNodeWithTag("snap_card_image_${snap.id}", useUnmergedTree = true)
                    .assert(SemanticsMatcher.expectValue(CapturesSemantics.LoadedRenderFileKey, snap.renderFile))
                true
            }.getOrDefault(false)
        }
    }

    @Test
    fun captures_emptyAndPopulated_displayPluralsTargetsAndTalkBackSemantics() {
        // Empty state: plurals subtitle + 48dp empty CTA + 48dp back button
        openCapturesFromCamera()
        // The first Room emission lands on the IO dispatcher (not tracked by waitForIdle); until then the
        // loading spinner is shown instead of the empty state.
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            runCatching {
                composeTestRule.onNodeWithTag("recent_captures_empty_camera_button").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
        composeTestRule.onNodeWithText("NO SAVED PHOTOS").assertIsDisplayed()
        composeTestRule
            .onNodeWithTag("recent_captures_back_button")
            .assertContentDescriptionEquals("Back to Camera")
            .assertTouchSizeAtLeast(48.dp)
        composeTestRule
            .onNodeWithTag("recent_captures_empty_camera_button")
            .assertIsDisplayed()
            .assertTouchSizeAtLeast(48.dp)

        // Seed 2 snaps (one with 1 text + 1 sketch, one with 2 texts + 2 sketches)
        val singular = seedSnap(caption = "Singular Note", textCount = 1, strokeCount = 1)
        val plural = seedSnap(caption = "Plural Note", textCount = 2, strokeCount = 2)
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            runCatching {
                composeTestRule.onNodeWithText("2 SAVED PHOTOS").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        composeTestRule.onNodeWithText("1 text • 1 sketch").assertIsDisplayed()
        composeTestRule.onNodeWithText("2 texts • 2 sketches").assertIsDisplayed()

        // Verify 48dp touch targets & TalkBack semantics on cards and actions
        listOf(singular.id, plural.id).forEach { id ->
            composeTestRule
                .onNodeWithTag("saved_snap_card_$id")
                .assertIsDisplayed()
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
                .assert(
                    SemanticsMatcher("OnClick label is Edit snap") { node ->
                        node.config.getOrNull(SemanticsActions.OnClick)?.label == "Edit snap"
                    },
                ).assertTouchSizeAtLeast(48.dp)

            composeTestRule
                .onNodeWithTag("share_snap_card_$id")
                .assertContentDescriptionEquals("Share photo")
                .assertTouchSizeAtLeast(48.dp)

            composeTestRule
                .onNodeWithTag("delete_snap_card_$id")
                .assertContentDescriptionEquals("Delete photo")
                .assertTouchSizeAtLeast(48.dp)
        }
    }

    // A9: annotated and plain snaps sit in the same 2-column row; the summary slot is always reserved.
    @Test
    fun gridCards_annotatedAndPlainSnapsInSameRow_haveEqualHeight() {
        val annotated = seedSnap(caption = "Annotated Card", textCount = 1, strokeCount = 1)
        val plain = seedSnap(caption = "Plain Card", textCount = 0, strokeCount = 0)
        openCapturesFromCamera()
        waitForSnapCard(annotated.id)
        waitForSnapCard(plain.id)
        composeTestRule.onNodeWithText("1 text • 1 sketch").assertIsDisplayed()

        val annotatedBounds = composeTestRule.onNodeWithTag("saved_snap_card_${annotated.id}").fetchSemanticsNode().boundsInRoot
        val plainBounds = composeTestRule.onNodeWithTag("saved_snap_card_${plain.id}").fetchSemanticsNode().boundsInRoot
        assertEquals("Cards should share one grid row", annotatedBounds.top, plainBounds.top, 0.5f)
        assertEquals("Annotated and plain grid cards must be equally tall", annotatedBounds.height, plainBounds.height, 0.5f)
    }

    @Test
    fun captures_survivesRecreate_preservingList() {
        val snap = seedSnap(caption = "Recreate Card")
        openCapturesFromCamera()
        waitForSnapCard(snap.id)

        composeTestRule.activityRule.scenario.recreate()
        waitForSnapCard(snap.id)
        composeTestRule.onNodeWithText("1 SAVED PHOTO").assertIsDisplayed()
    }

    @Test
    fun shareCard_launchesChooserWithClipDataAndReadGrant_andHandlesActivityNotFoundWithSnackbar() {
        val snap = seedSnap(caption = "Share Error Shot")
        val initialRenderFile =
            runBlocking {
                snapRepository.snaps
                    .first()
                    .single()
                    .renderFile
            }

        openCapturesFromCamera()
        waitForSnapCard(snap.id)
        composeTestRule.onNodeWithTag("share_snap_card_${snap.id}").assertIsDisplayed().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Shadows.shadowOf(composeTestRule.activity).peekNextStartedActivity() != null
        }

        val startedChooser = Shadows.shadowOf(composeTestRule.activity).nextStartedActivity
        assertEquals(Intent.ACTION_CHOOSER, startedChooser.action)
        assertTrue((startedChooser.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
        val clipData: ClipData? = startedChooser.clipData
        assertTrue(clipData != null && clipData.itemCount == 1)

        // When no Activity can handle the chooser, CapturesRoute catches ActivityNotFoundException -> snackbar
        composeTestRule.activityRule.scenario.onActivity { activity ->
            val failingContext: Context =
                object : ContextWrapper(activity) {
                    override fun startActivity(intent: Intent?) = throw ActivityNotFoundException("No app")
                }
            activity.setContent {
                SnapNoteTheme {
                    CompositionLocalProvider(LocalContext provides failingContext) {
                        CapturesRoute(
                            listState = rememberLazyListState(),
                            shareIntentFactory = shareIntentFactory,
                            onNavigateBack = {},
                            onOpenStudio = { _, _ -> },
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        waitForSnapCard(snap.id)
        composeTestRule.onNodeWithTag("share_snap_card_${snap.id}").assertIsDisplayed().performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            runCatching {
                composeTestRule
                    .onNodeWithText("Couldn't share photo. No compatible app found.")
                    .assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        val currentSnaps = runBlocking { snapRepository.snaps.first() }
        assertEquals(1, currentSnaps.size)
        assertEquals(initialRenderFile, currentSnaps.single().renderFile)
    }

    @Test
    fun transientErrorSnackbar_doesNotPreemptDeleteUndoOrPrematurelyCommitDelete() {
        val toDelete = seedSnap(caption = "Keep Via Undo")
        val shareFailTarget = seedSnap(caption = "Share Fails")

        composeTestRule.activityRule.scenario.onActivity { activity ->
            val failingContext: Context =
                object : ContextWrapper(activity) {
                    override fun startActivity(intent: Intent?) = throw ActivityNotFoundException("No share target")
                }
            activity.setContent {
                SnapNoteTheme {
                    CompositionLocalProvider(LocalContext provides failingContext) {
                        CapturesRoute(
                            listState = rememberLazyListState(),
                            shareIntentFactory = shareIntentFactory,
                            onNavigateBack = {},
                            onOpenStudio = { _, _ -> },
                        )
                    }
                }
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            runCatching {
                composeTestRule.onNodeWithTag("saved_snap_card_${toDelete.id}").assertIsDisplayed()
                composeTestRule.onNodeWithTag("saved_snap_card_${shareFailTarget.id}").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        // 1. Delete first snap -> Undo snackbar appears
        composeTestRule.onNodeWithTag("delete_snap_card_${toDelete.id}").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            runCatching {
                composeTestRule.onNodeWithText("UNDO").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        // 2. Trigger a transient share error snackbar while Undo is active
        composeTestRule.onNodeWithTag("share_snap_card_${shareFailTarget.id}").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            runCatching {
                composeTestRule
                    .onNodeWithText("Couldn't share photo. No compatible app found.")
                    .assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        // 3. Undo snackbar must still be visible and functional (not preempted!)
        composeTestRule.onNodeWithText("UNDO").assertIsDisplayed().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            runCatching {
                composeTestRule.onNodeWithTag("saved_snap_card_${toDelete.id}").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        val remainingIds =
            runBlocking {
                snapRepository.snaps
                    .first()
                    .map { it.id }
                    .toSet()
            }
        assertTrue("Undone snap must remain in repository", toDelete.id in remainingIds)
        assertTrue(shareFailTarget.id in remainingIds)
    }

    @Test
    fun filterPills_switchBetweenAllTextAndSketch_keepTotalCountAndMeet48dpRadioTargets() {
        val textOnly = seedSnap(caption = "Text Only", textCount = 1, strokeCount = 0)
        val sketchOnly = seedSnap(caption = "Sketch Only", textCount = 0, strokeCount = 1)
        openCapturesFromCamera()
        waitForSnapCard(textOnly.id)
        waitForSnapCard(sketchOnly.id)

        listOf("captures_filter_all", "captures_filter_text", "captures_filter_sketch").forEach { tag ->
            composeTestRule
                .onNodeWithTag(tag)
                .assertIsDisplayed()
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
                .assertTouchSizeAtLeast(48.dp)
        }
        composeTestRule.onNodeWithTag("captures_filter_all").assertIsSelected()

        composeTestRule.onNodeWithTag("captures_filter_text").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("captures_filter_text").assertIsSelected()
        composeTestRule.onNodeWithTag("captures_filter_all").assertIsNotSelected()
        composeTestRule.onNodeWithTag("saved_snap_card_${textOnly.id}").assertIsDisplayed()
        composeTestRule.onNodeWithTag("saved_snap_card_${sketchOnly.id}").assertDoesNotExist()
        // Header count reflects every saved snap, not just the filtered subset.
        composeTestRule.onNodeWithText("2 SAVED PHOTOS").assertIsDisplayed()

        composeTestRule.onNodeWithTag("captures_filter_sketch").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("captures_filter_sketch").assertIsSelected()
        composeTestRule.onNodeWithTag("saved_snap_card_${sketchOnly.id}").assertIsDisplayed()
        composeTestRule.onNodeWithTag("saved_snap_card_${textOnly.id}").assertDoesNotExist()
        composeTestRule.onNodeWithText("2 SAVED PHOTOS").assertIsDisplayed()

        composeTestRule.onNodeWithTag("captures_filter_all").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("saved_snap_card_${textOnly.id}").assertIsDisplayed()
        composeTestRule.onNodeWithTag("saved_snap_card_${sketchOnly.id}").assertIsDisplayed()
    }

    @Test
    fun emptyFilter_showsNoMatchingSnaps_andShowAllResetsToAll() {
        val textOnly = seedSnap(caption = "Only Text", textCount = 2, strokeCount = 0)
        openCapturesFromCamera()
        waitForSnapCard(textOnly.id)

        composeTestRule.onNodeWithTag("captures_filter_sketch").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("saved_snap_card_${textOnly.id}").assertDoesNotExist()
        composeTestRule.onNodeWithText("No matching snaps").assertIsDisplayed()
        composeTestRule.onNodeWithText("1 SAVED PHOTO").assertIsDisplayed()
        composeTestRule
            .onNodeWithTag("captures_filter_reset_button")
            .assertIsDisplayed()
            .assertTouchSizeAtLeast(48.dp)
            .performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("captures_filter_all").assertIsSelected()
        composeTestRule.onNodeWithTag("captures_filter_reset_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("saved_snap_card_${textOnly.id}").assertIsDisplayed()
    }

    @Test
    fun viewModeToggle_switchesBetweenTwoColumnGridAndStackedList() {
        val first = seedSnap(caption = "First Grid Card")
        val second = seedSnap(caption = "Second Grid Card")
        openCapturesFromCamera()
        waitForSnapCard(first.id)
        waitForSnapCard(second.id)

        // Default GRID: two cards share a row at 360dp.
        composeTestRule
            .onNodeWithTag("captures_view_mode_toggle")
            .assertContentDescriptionEquals("Switch to list view")
            .assertTouchSizeAtLeast(48.dp)
        val gridFirst = cardBounds(first.id)
        val gridSecond = cardBounds(second.id)
        assertEquals(gridFirst.top, gridSecond.top, 0.5f)
        assertTrue("Grid cards must sit side by side", gridFirst.right <= gridSecond.left || gridSecond.right <= gridFirst.left)
        // Footer actions stay inside the narrow grid card (no clipping at ~158dp cells).
        listOf(first.id, second.id).forEach { id ->
            val card = cardBounds(id)
            listOf("share_snap_card_$id", "delete_snap_card_$id").forEach { tag ->
                val action = composeTestRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
                assertTrue("$tag clipped horizontally", action.left >= card.left - 0.5f && action.right <= card.right + 0.5f)
                assertTrue("$tag clipped vertically", action.top >= card.top - 0.5f && action.bottom <= card.bottom + 0.5f)
            }
        }

        // LIST: cards stack vertically, full row width.
        composeTestRule.onNodeWithTag("captures_view_mode_toggle").performClick()
        composeTestRule.waitForIdle()
        composeTestRule
            .onNodeWithTag("captures_view_mode_toggle")
            .assertContentDescriptionEquals("Switch to grid view")
        composeTestRule.onNodeWithTag("recent_captures_list").assertIsDisplayed()
        val listFirst = cardBounds(first.id)
        val listSecond = cardBounds(second.id)
        assertEquals(listFirst.left, listSecond.left, 0.5f)
        assertTrue("List cards must stack", listFirst.bottom <= listSecond.top || listSecond.bottom <= listFirst.top)
        composeTestRule.onNodeWithTag("share_snap_card_${first.id}").assertTouchSizeAtLeast(48.dp)

        // And back to GRID.
        composeTestRule.onNodeWithTag("captures_view_mode_toggle").performClick()
        composeTestRule.waitForIdle()
        assertEquals(cardBounds(first.id).top, cardBounds(second.id).top, 0.5f)
    }

    @Test
    fun filterAndViewMode_surviveRecreate() {
        val textOnly = seedSnap(caption = "Recreate Text", textCount = 1, strokeCount = 0)
        val sketchOnly = seedSnap(caption = "Recreate Sketch", textCount = 0, strokeCount = 1)
        openCapturesFromCamera()
        waitForSnapCard(textOnly.id)

        composeTestRule.onNodeWithTag("captures_filter_sketch").performClick()
        composeTestRule.onNodeWithTag("captures_view_mode_toggle").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.activityRule.scenario.recreate()
        waitForSnapCard(sketchOnly.id)

        composeTestRule.onNodeWithTag("captures_filter_sketch").assertIsSelected()
        composeTestRule.onNodeWithTag("captures_filter_all").assertIsNotSelected()
        composeTestRule.onNodeWithTag("saved_snap_card_${textOnly.id}").assertDoesNotExist()
        composeTestRule
            .onNodeWithTag("captures_view_mode_toggle")
            .assertContentDescriptionEquals("Switch to grid view")
        composeTestRule.onNodeWithText("2 SAVED PHOTOS").assertIsDisplayed()
    }

    private fun cardBounds(snapId: String): Rect =
        composeTestRule
            .onNodeWithTag("saved_snap_card_$snapId")
            .fetchSemanticsNode()
            .boundsInRoot

    private fun clearFileProviderCache() {
        val field = FileProvider::class.java.getDeclaredField("sCache")
        field.isAccessible = true
        (field.get(null) as? MutableMap<*, *>)?.clear()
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
