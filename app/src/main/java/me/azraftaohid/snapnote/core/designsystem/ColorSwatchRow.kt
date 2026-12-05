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
import me.azraftaohid.snapnote.ui.theme.AnnotationPalette
import me.azraftaohid.snapnote.ui.theme.ShutterAmber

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

@Composable
fun ColorSwatchRow(
    selectedColorArgb: Int,
    onSelectColor: (Int) -> Unit,
    tagPrefix: String,
    modifier: Modifier = Modifier,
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
                            role = Role.RadioButton,
                            onClick = { onSelectColor(colorArgb) },
                        ).testTag("${tagPrefix}_$index"),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier =
                        Modifier
                            .requiredSize(34.dp)
                            .clip(CircleShape)
                            .background(composeColor, CircleShape)
                            .border(
                                width = if (selected) 2.5.dp else 1.dp,
                                color = if (selected) ShutterAmber else Color.White.copy(alpha = 0.25f),
                                shape = CircleShape,
                            ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) {
                        val checkTint = if (composeColor.luminance() > 0.5f) Color.Black else Color.White
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = checkTint,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}
