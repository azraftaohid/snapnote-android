package me.azraftaohid.snapnote.core.designsystem

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import me.azraftaohid.snapnote.R

@StringRes
fun annotationColorNameRes(colorArgb: Int): Int =
    when (colorArgb) {
        0xFFFFFFFF.toInt() -> R.string.color_name_white
        0xFFFF8A2B.toInt() -> R.string.color_name_amber
        0xFFFFE600.toInt() -> R.string.color_name_yellow
        0xFF38BDF8.toInt() -> R.string.color_name_cyan
        0xFF2DD4BF.toInt() -> R.string.color_name_mint
        0xFFFF4D6D.toInt() -> R.string.color_name_crimson
        0xFFA855F7.toInt() -> R.string.color_name_violet
        0xFF111318.toInt() -> R.string.color_name_black
        else -> R.string.selected_color_cd
    }

private val SwatchDotSize = 30.dp
private val SwatchRingWidth = 2.dp
private val SwatchRingGap = 2.dp
private val SwatchRingSize = SwatchDotSize + (SwatchRingGap + SwatchRingWidth) * 2
private const val DISABLED_SWATCH_ALPHA = 0.38f

/** Dark check ink; matches `AnnotationRenderSpec.SOLID_BANNER_DARK_TEXT_ARGB` (Ink Black). */
internal val SwatchCheckDark = Color(0xFF111318)

/** Light check ink; matches `AnnotationRenderSpec.SOLID_BANNER_LIGHT_TEXT_ARGB`. */
internal val SwatchCheckLight = Color.White

/** WCAG 2.x contrast ratio between two opaque colors (1:1 to 21:1). */
internal fun wcagContrastRatio(
    first: Color,
    second: Color,
): Float {
    val l1 = first.luminance()
    val l2 = second.luminance()
    return (maxOf(l1, l2) + 0.05f) / (minOf(l1, l2) + 0.05f)
}

/**
 * Check-mark tint for a selected swatch: whichever of [SwatchCheckDark] / [SwatchCheckLight] has the
 * higher WCAG contrast against [swatch] (same rule as `AnnotationRenderSpec.solidBannerTextColorArgb`).
 */
internal fun swatchCheckTint(swatch: Color): Color =
    if (wcagContrastRatio(SwatchCheckDark, swatch) >= wcagContrastRatio(SwatchCheckLight, swatch)) {
        SwatchCheckDark
    } else {
        SwatchCheckLight
    }

/**
 * Horizontal radio group over the fixed [AnnotationPalette]. Each swatch is a 48.dp touch target
 * holding a 30.dp color dot; the selected dot gets a crisp [activeRingColor] outer ring separated
 * from it by a dark gap, plus a contrast-aware check mark.
 *
 * @param enabled when false, swatches ignore clicks, expose a disabled state to TalkBack, and dim.
 */
@Composable
fun ColorSwatchRow(
    selectedColorArgb: Int,
    onSelectColor: (Int) -> Unit,
    tagPrefix: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    activeRingColor: Color = TextPrimaryDark,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnnotationPalette.forEachIndexed { index, colorArgb ->
            val selected = selectedColorArgb == colorArgb
            val composeColor = Color(colorArgb)
            val colorName = stringResource(annotationColorNameRes(colorArgb))
            Box(
                modifier =
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .semantics { contentDescription = colorName }
                        .selectable(
                            selected = selected,
                            enabled = enabled,
                            role = Role.RadioButton,
                            onClick = { onSelectColor(colorArgb) },
                        ).testTag("${tagPrefix}_$index"),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier =
                        Modifier
                            .requiredSize(SwatchRingSize)
                            .alpha(if (enabled) 1f else DISABLED_SWATCH_ALPHA)
                            .then(
                                if (selected) {
                                    Modifier
                                        .background(ObsidianBackground, CircleShape)
                                        .border(SwatchRingWidth, activeRingColor, CircleShape)
                                } else {
                                    Modifier
                                },
                            ),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier =
                            Modifier
                                .requiredSize(SwatchDotSize)
                                .clip(CircleShape)
                                .background(composeColor, CircleShape)
                                .border(width = 1.dp, color = Color.White.copy(alpha = 0.2f), shape = CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = swatchCheckTint(composeColor),
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
