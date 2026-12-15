package me.azraftaohid.snapnote.core.designsystem

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import me.azraftaohid.snapnote.MainActivity
import me.azraftaohid.snapnote.core.rendering.AnnotationRenderSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w320dp-h640dp", application = HiltTestApplication::class)
class ColorSwatchRowTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    private fun setThemedContent(content: @Composable () -> Unit) {
        composeTestRule.activityRule.scenario.onActivity { activity ->
            activity.setContent { SnapNoteTheme { Box { content() } } }
        }
        composeTestRule.waitForIdle()
    }

    @Test
    fun checkTint_meetsWcagNonTextContrast_forEveryPaletteColor() {
        AnnotationPalette.forEach { argb ->
            val swatch = Color(argb)
            val ratio = wcagContrastRatio(swatchCheckTint(swatch), swatch)
            assertTrue(
                "Check on #${Integer.toHexString(argb)} has contrast $ratio, expected >= 3:1",
                ratio >= 3f,
            )
        }
    }

    @Test
    fun checkTint_picksHigherContrastInk_matchingAnnotationRenderSpec() {
        AnnotationPalette.forEach { argb ->
            val swatch = Color(argb)
            val tint = swatchCheckTint(swatch)
            val other = if (tint == SwatchCheckDark) SwatchCheckLight else SwatchCheckDark
            assertTrue(wcagContrastRatio(tint, swatch) >= wcagContrastRatio(other, swatch))
            assertEquals(
                "Ink mismatch for #${Integer.toHexString(argb)}",
                AnnotationRenderSpec.solidBannerTextColorArgb(argb),
                tint.toArgb(),
            )
        }
    }

    @Test
    fun checkTint_isDark_onAmberCyanCrimsonAndViolet() {
        listOf(0xFFFF8A2B, 0xFF38BDF8, 0xFFFF4D6D, 0xFFA855F7).forEach { argb ->
            assertEquals(SwatchCheckDark, swatchCheckTint(Color(argb.toInt())))
        }
        assertEquals(SwatchCheckLight, swatchCheckTint(Color(0xFF111318)))
        assertEquals(SwatchCheckDark, swatchCheckTint(Color.White))
    }

    @Test
    fun wcagContrastRatio_matchesAnnotationRenderSpec() {
        AnnotationPalette.forEach { argb ->
            val expected = AnnotationRenderSpec.contrastRatio(SwatchCheckLight.toArgb(), argb)
            assertEquals(expected.toFloat(), wcagContrastRatio(SwatchCheckLight, Color(argb)), 0.01f)
        }
    }

    @Test
    fun enabledRow_exposesRadioSemantics_andClicksSelect() {
        val selections = mutableListOf<Int>()
        setThemedContent {
            ColorSwatchRow(
                selectedColorArgb = AnnotationPalette[0],
                onSelectColor = { selections += it },
                tagPrefix = "swatch",
            )
        }

        composeTestRule
            .onNodeWithTag("swatch_0")
            .assertIsSelected()
            .assertIsEnabled()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
        composeTestRule.onNodeWithTag("swatch_1").assertIsNotSelected().performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf(AnnotationPalette[1]), selections)
    }

    @Test
    fun disabledRow_exposesDisabledSemantics_andIgnoresClicks() {
        val selections = mutableListOf<Int>()
        setThemedContent {
            ColorSwatchRow(
                selectedColorArgb = AnnotationPalette[2],
                onSelectColor = { selections += it },
                tagPrefix = "swatch",
                enabled = false,
            )
        }

        AnnotationPalette.indices.forEach { index ->
            composeTestRule.onNodeWithTag("swatch_$index").assertIsNotEnabled()
        }
        composeTestRule.onNodeWithTag("swatch_2").assertIsSelected()
        composeTestRule.onNodeWithTag("swatch_4").performClick()
        composeTestRule.waitForIdle()

        assertEquals(emptyList<Int>(), selections)
        composeTestRule.onNodeWithTag("swatch_2").assertIsSelected()
        composeTestRule.onNodeWithTag("swatch_4").assertIsNotSelected()
    }
}
