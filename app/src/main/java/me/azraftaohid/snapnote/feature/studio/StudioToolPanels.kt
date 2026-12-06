package me.azraftaohid.snapnote.feature.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.azraftaohid.snapnote.R
import me.azraftaohid.snapnote.core.designsystem.ColorSwatchRow
import me.azraftaohid.snapnote.core.designsystem.ObsidianElevated
import me.azraftaohid.snapnote.core.designsystem.ShutterAmber
import me.azraftaohid.snapnote.core.designsystem.StudioCyan
import me.azraftaohid.snapnote.core.designsystem.labelRes
import me.azraftaohid.snapnote.core.designsystem.toComposeFontFamily
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.TextBgStyle
import me.azraftaohid.snapnote.core.model.TextFontOption
import me.azraftaohid.snapnote.core.rendering.AnnotationRenderSpec
import me.azraftaohid.snapnote.core.rendering.FontProvider
import kotlin.math.roundToInt

@Composable
internal fun TextToolControlPanel(
    uiState: StudioUiState,
    fontProvider: FontProvider,
    onAddNewText: () -> Unit,
    onSelectTextColor: (Int) -> Unit,
    onSelectTextBgStyle: (TextBgStyle) -> Unit,
    onSelectTextFont: (TextFontOption) -> Unit,
    onChangeTextSize: (Float) -> Unit,
    onTextSizeChangeFinished: () -> Unit,
    compactSidePanel: Boolean = false,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .widthIn(max = 640.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = ObsidianElevated,
                border = BorderStroke(1.dp, ShutterAmber),
                modifier =
                    Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(50))
                        .clickable(
                            enabled = !uiState.isSaving,
                            role = Role.Button,
                            onClick = onAddNewText,
                        ).testTag("add_another_text_button"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        tint = ShutterAmber,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.add_text_layer),
                        style = MaterialTheme.typography.labelMedium,
                        color = ShutterAmber,
                    )
                }
            }

            TextBgStyle.entries.forEach { bg ->
                val selected = uiState.pendingTextBgStyle == bg
                FilterChip(
                    selected = selected,
                    onClick = { onSelectTextBgStyle(bg) },
                    enabled = !uiState.isSaving,
                    label = { Text(stringResource(bg.labelRes()), fontSize = 12.sp) },
                    colors =
                        FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ShutterAmber,
                            selectedLabelColor = Color(0xFF140B00),
                        ),
                    modifier =
                        Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("editor_text_bg_${bg.name.lowercase()}"),
                )
            }

            TextFontOption.entries.forEach { fontOpt ->
                val selected = uiState.pendingTextFont == fontOpt
                val chipFontFamily = remember(fontProvider, fontOpt) { fontProvider.toComposeFontFamily(fontOpt) }
                FilterChip(
                    selected = selected,
                    onClick = { onSelectTextFont(fontOpt) },
                    enabled = !uiState.isSaving,
                    label = {
                        Text(
                            text = stringResource(fontOpt.labelRes()),
                            fontFamily = chipFontFamily,
                            fontSize = 12.sp,
                        )
                    },
                    colors =
                        FilterChipDefaults.filterChipColors(
                            selectedContainerColor = StudioCyan,
                            selectedLabelColor = Color(0xFF001E2C),
                        ),
                    modifier =
                        Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("editor_text_font_${fontOpt.name.lowercase()}"),
                )
            }
        }

        if (compactSidePanel) {
            ColorSwatchRow(
                selectedColorArgb = uiState.pendingTextColorArgb,
                onSelectColor = onSelectTextColor,
                tagPrefix = "editor_text_color",
            )
            TextSizeSliderRow(
                textSizeSp = uiState.pendingTextSizeSp,
                enabled = !uiState.isSaving,
                onChangeTextSize = onChangeTextSize,
                onTextSizeChangeFinished = onTextSizeChangeFinished,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    ColorSwatchRow(
                        selectedColorArgb = uiState.pendingTextColorArgb,
                        onSelectColor = onSelectTextColor,
                        tagPrefix = "editor_text_color",
                    )
                }
                TextSizeSliderRow(
                    textSizeSp = uiState.pendingTextSizeSp,
                    enabled = !uiState.isSaving,
                    onChangeTextSize = onChangeTextSize,
                    onTextSizeChangeFinished = onTextSizeChangeFinished,
                    modifier = Modifier.width(120.dp),
                )
            }
        }
    }
}

@Composable
private fun TextSizeSliderRow(
    textSizeSp: Float,
    enabled: Boolean,
    onChangeTextSize: (Float) -> Unit,
    onTextSizeChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sizeSliderCd = stringResource(R.string.studio_text_size_slider_cd)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        Text(
            text =
                stringResource(
                    R.string.studio_text_size_value_format,
                    textSizeSp.roundToInt(),
                ),
            style = MaterialTheme.typography.labelSmall,
            color = ShutterAmber,
        )
        Slider(
            value = textSizeSp,
            onValueChange = onChangeTextSize,
            onValueChangeFinished = onTextSizeChangeFinished,
            enabled = enabled,
            valueRange = AnnotationRenderSpec.TEXT_MIN_FONT_SIZE_SP..AnnotationRenderSpec.TEXT_MAX_FONT_SIZE_SP,
            colors =
                SliderDefaults.colors(
                    thumbColor = ShutterAmber,
                    activeTrackColor = ShutterAmber,
                ),
            modifier =
                Modifier
                    .semantics { contentDescription = sizeSliderCd }
                    .testTag("editor_text_size_slider"),
        )
    }
}

@Composable
internal fun SketchToolControlPanel(
    uiState: StudioUiState,
    onSelectBrushType: (BrushType) -> Unit,
    onSelectBrushColor: (Int) -> Unit,
    onChangeBrushWidth: (Float) -> Unit,
    compactSidePanel: Boolean = false,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .widthIn(max = 640.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BrushType.entries.forEach { brush ->
                val selected = uiState.brushType == brush
                FilterChip(
                    selected = selected,
                    onClick = { onSelectBrushType(brush) },
                    enabled = !uiState.isSaving,
                    label = { Text(stringResource(brush.labelRes()), fontSize = 12.sp) },
                    colors =
                        FilterChipDefaults.filterChipColors(
                            selectedContainerColor = StudioCyan,
                            selectedLabelColor = Color(0xFF001E2C),
                        ),
                    modifier =
                        Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("editor_brush_type_${brush.name.lowercase()}"),
                )
            }
        }

        if (compactSidePanel) {
            ColorSwatchRow(
                selectedColorArgb = uiState.brushColorArgb,
                onSelectColor = onSelectBrushColor,
                tagPrefix = "editor_brush_color",
            )
            BrushWidthSliderRow(
                brushWidthDp = uiState.brushWidthDp,
                enabled = !uiState.isSaving,
                onChangeBrushWidth = onChangeBrushWidth,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    ColorSwatchRow(
                        selectedColorArgb = uiState.brushColorArgb,
                        onSelectColor = onSelectBrushColor,
                        tagPrefix = "editor_brush_color",
                    )
                }
                BrushWidthSliderRow(
                    brushWidthDp = uiState.brushWidthDp,
                    enabled = !uiState.isSaving,
                    onChangeBrushWidth = onChangeBrushWidth,
                    modifier = Modifier.width(120.dp),
                )
            }
        }
    }
}

@Composable
private fun BrushWidthSliderRow(
    brushWidthDp: Float,
    enabled: Boolean,
    onChangeBrushWidth: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val widthSliderCd = stringResource(R.string.studio_brush_width_slider_cd)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        Text(
            text =
                stringResource(
                    R.string.studio_brush_width_value_format,
                    brushWidthDp.roundToInt(),
                ),
            style = MaterialTheme.typography.labelSmall,
            color = StudioCyan,
        )
        Slider(
            value = brushWidthDp,
            onValueChange = onChangeBrushWidth,
            enabled = enabled,
            valueRange = AnnotationRenderSpec.BRUSH_MIN_WIDTH_DP..AnnotationRenderSpec.BRUSH_MAX_WIDTH_DP,
            colors =
                SliderDefaults.colors(
                    thumbColor = StudioCyan,
                    activeTrackColor = StudioCyan,
                ),
            modifier =
                Modifier
                    .semantics { contentDescription = widthSliderCd }
                    .testTag("editor_brush_width_slider"),
        )
    }
}
