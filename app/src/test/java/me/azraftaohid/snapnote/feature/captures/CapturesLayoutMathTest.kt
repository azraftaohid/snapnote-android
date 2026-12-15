package me.azraftaohid.snapnote.feature.captures

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class CapturesLayoutMathTest {
    @Test
    fun centeringPadding_isZeroOnPhones_andCentersA640dpColumnOnWideScreens() {
        val noInsets = PaddingValues(0.dp)
        assertEquals(0.dp, capturesCenteringPadding(360.dp, noInsets, LayoutDirection.Ltr))
        // 672dp = 640dp + 2 * 16dp gutter: the threshold where centering starts.
        assertEquals(0.dp, capturesCenteringPadding(672.dp, noInsets, LayoutDirection.Ltr))
        // 960dp - 32dp gutters - 640dp = 288dp, split evenly → leading edge at 16 + 144 = 160dp = (960 - 640) / 2.
        assertEquals(144.dp, capturesCenteringPadding(960.dp, noInsets, LayoutDirection.Ltr))
    }

    @Test
    fun centeringPadding_subtractsHorizontalInsetsBeforeCentering() {
        val insets = PaddingValues(start = 48.dp, end = 0.dp)
        assertEquals(120.dp, capturesCenteringPadding(960.dp, insets, LayoutDirection.Ltr))
    }

    @Test
    fun gridThumbDecodeSize_followsMeasuredTile_andStaysBounded() {
        // 360dp phone, 2 columns: ~146 x 160dp photo tile decodes at its longest edge, not 320dp.
        assertEquals(160.dp, gridThumbDecodeSize(146.dp, 160.dp))
        // Oversized and unbounded constraints are clamped to the ceiling.
        assertEquals(320.dp, gridThumbDecodeSize(600.dp, 660.dp))
        assertEquals(320.dp, gridThumbDecodeSize(146.dp, Dp.Infinity))
    }
}
