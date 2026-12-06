package me.azraftaohid.snapnote.feature.camera

import androidx.compose.ui.unit.dp
import me.azraftaohid.snapnote.core.model.CameraAspectRatio
import org.junit.Assert.assertEquals
import org.junit.Test

class CameraViewfinderLayoutTest {
    @Test
    fun computeViewfinderFrameSize_portraitTallContainer_allRatios() {
        val maxWidth = 411.dp
        val maxHeight = 891.dp
        val widthPx = 411f
        val heightPx = 891f

        val size4x3 =
            computeViewfinderFrameSize(
                ratio = CameraAspectRatio.RATIO_4_3,
                maxWidth = maxWidth,
                maxHeight = maxHeight,
                containerWidthPx = widthPx,
                containerHeightPx = heightPx,
            )
        assertEquals(411f, size4x3.width.value, 0.01f)
        assertEquals(548f, size4x3.height.value, 0.01f)

        val size16x9 =
            computeViewfinderFrameSize(
                ratio = CameraAspectRatio.RATIO_16_9,
                maxWidth = maxWidth,
                maxHeight = maxHeight,
                containerWidthPx = widthPx,
                containerHeightPx = heightPx,
            )
        assertEquals(411f, size16x9.width.value, 0.01f)
        assertEquals(411f * 16f / 9f, size16x9.height.value, 0.01f)

        val size1x1 =
            computeViewfinderFrameSize(
                ratio = CameraAspectRatio.RATIO_1_1,
                maxWidth = maxWidth,
                maxHeight = maxHeight,
                containerWidthPx = widthPx,
                containerHeightPx = heightPx,
            )
        assertEquals(411f, size1x1.width.value, 0.01f)
        assertEquals(411f, size1x1.height.value, 0.01f)

        val sizeFull =
            computeViewfinderFrameSize(
                ratio = CameraAspectRatio.FULL,
                maxWidth = maxWidth,
                maxHeight = maxHeight,
                containerWidthPx = widthPx,
                containerHeightPx = heightPx,
            )
        assertEquals(411f, sizeFull.width.value, 0.01f)
        assertEquals(891f, sizeFull.height.value, 0.01f)
    }

    @Test
    fun computeViewfinderFrameSize_landscapeContainer_allRatios() {
        // 480x300dp stage (aspect 1.6): 16:9 (1.778) letterboxes vertically, 4:3 (1.333) & 1:1 pillarbox
        val maxWidth = 480.dp
        val maxHeight = 300.dp
        val widthPx = 480f
        val heightPx = 300f

        val size4x3 =
            computeViewfinderFrameSize(
                ratio = CameraAspectRatio.RATIO_4_3,
                maxWidth = maxWidth,
                maxHeight = maxHeight,
                containerWidthPx = widthPx,
                containerHeightPx = heightPx,
            )
        assertEquals(400f, size4x3.width.value, 0.01f)
        assertEquals(300f, size4x3.height.value, 0.01f)

        val size16x9 =
            computeViewfinderFrameSize(
                ratio = CameraAspectRatio.RATIO_16_9,
                maxWidth = maxWidth,
                maxHeight = maxHeight,
                containerWidthPx = widthPx,
                containerHeightPx = heightPx,
            )
        assertEquals(480f, size16x9.width.value, 0.01f)
        assertEquals(270f, size16x9.height.value, 0.01f)

        val size1x1 =
            computeViewfinderFrameSize(
                ratio = CameraAspectRatio.RATIO_1_1,
                maxWidth = maxWidth,
                maxHeight = maxHeight,
                containerWidthPx = widthPx,
                containerHeightPx = heightPx,
            )
        assertEquals(300f, size1x1.width.value, 0.01f)
        assertEquals(300f, size1x1.height.value, 0.01f)

        val sizeFull =
            computeViewfinderFrameSize(
                ratio = CameraAspectRatio.FULL,
                maxWidth = maxWidth,
                maxHeight = maxHeight,
                containerWidthPx = widthPx,
                containerHeightPx = heightPx,
            )
        assertEquals(480f, sizeFull.width.value, 0.01f)
        assertEquals(300f, sizeFull.height.value, 0.01f)
    }

    @Test
    fun computeZoomPillBottomPx_tracksFrameBottomAndClampsAboveControls() {
        // Tall portrait 4:3: frame bottom = (891 + 548) / 2 = 719.5; controls top - 12 = 779
        val unclamped =
            computeZoomPillBottomPx(
                containerHeightPx = 891f,
                frameHeightPx = 548f,
                frameBottomMarginPx = 16f,
                maxBottomPx = 779f,
            )
        assertEquals(703.5f, unclamped, 0.01f)

        // Tall portrait 16:9: frame bottom = (891 + 730.67) / 2 = 810.835; clamped to controls top - 12 = 779
        val clamped =
            computeZoomPillBottomPx(
                containerHeightPx = 891f,
                frameHeightPx = 730.67f,
                frameBottomMarginPx = 16f,
                maxBottomPx = 779f,
            )
        assertEquals(779f, clamped, 0.01f)
    }
}
