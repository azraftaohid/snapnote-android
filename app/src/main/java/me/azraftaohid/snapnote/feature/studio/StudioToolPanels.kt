package me.azraftaohid.snapnote.feature.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NorthEast
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import me.azraftaohid.snapnote.R
import me.azraftaohid.snapnote.core.designsystem.ColorSwatchRow
import me.azraftaohid.snapnote.core.designsystem.HairlineBorder
import me.azraftaohid.snapnote.core.designsystem.ObsidianElevated
import me.azraftaohid.snapnote.core.designsystem.ObsidianSurfaceVariant
import me.azraftaohid.snapnote.core.designsystem.ShutterAmber
import me.azraftaohid.snapnote.core.designsystem.ShutterAmberContainer
import me.azraftaohid.snapnote.core.designsystem.StudioCyan
import me.azraftaohid.snapnote.core.designsystem.StudioCyanContainer
import me.azraftaohid.snapnote.core.designsystem.TextPrimaryDark
import me.azraftaohid.snapnote.core.designsystem.TextSecondaryDark
import me.azraftaohid.snapnote.core.designsystem.dockLabelRes
import me.azraftaohid.snapnote.core.designsystem.labelRes
import me.azraftaohid.snapnote.core.designsystem.toComposeFontFamily
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.TextBgStyle
import me.azraftaohid.snapnote.core.model.TextFontOption
import me.azraftaohid.snapnote.core.rendering.FontProvider

private val PillShape = RoundedCornerShape(50)
private val PillVisualHeight = 34.dp

/**
 * Text dock: `[+ Text] [style capsule] [font capsule]` strip above a full-width color rail.
 * Text size lives on the floating canvas edge slider ([StudioVerticalEdgeSlider]).
 */
@Composable
internal fun TextToolControlPanel(
    uiState: StudioUiState,
    fontProvider: FontProvider,
    onAddNewText: () -> Unit,
    onSelectTextColor: (Int) -> Unit,
    onSelectTextBgStyle: (TextBgStyle) -> Unit,
    onSelectTextFont: (TextFontOption) -> Unit,
) {
    val enabled = !uiState.isSaving
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .widthIn(max = 640.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AddTextPill(enabled = enabled, onClick = onAddNewText)

            HairlineCapsuleGroup {
                TextBgStyle.entries.forEach { bg ->
                    DockSegment(
                        label = stringResource(bg.dockLabelRes()),
                        selected = uiState.pendingTextBgStyle == bg,
                        enabled = enabled,
                        activeContainer = ShutterAmberContainer,
                        activeBorder = ShutterAmber,
                        activeContent = TextPrimaryDark,
                        testTag = "editor_text_bg_${bg.name.lowercase()}",
                        onClick = { onSelectTextBgStyle(bg) },
                    )
                }
            }

            HairlineCapsuleGroup {
                TextFontOption.entries.forEach { fontOpt ->
                    val chipFontFamily = remember(fontProvider, fontOpt) { fontProvider.toComposeFontFamily(fontOpt) }
                    DockSegment(
                        label = stringResource(fontOpt.labelRes()),
                        fontFamily = chipFontFamily,
                        selected = uiState.pendingTextFont == fontOpt,
                        enabled = enabled,
                        activeContainer = ObsidianElevated,
                        activeBorder = HairlineBorder,
                        activeContent = ShutterAmber,
                        testTag = "editor_text_font_${fontOpt.name.lowercase()}",
                        onClick = { onSelectTextFont(fontOpt) },
                    )
                }
            }
        }

        ColorSwatchRow(
            selectedColorArgb = uiState.pendingTextColorArgb,
            onSelectColor = onSelectTextColor,
            tagPrefix = "editor_text_color",
            enabled = enabled,
        )
    }
}

/**
 * Sketch dock: tactile icon + label brush pills above a full-width color rail.
 * Brush width lives on the floating canvas edge slider ([StudioVerticalEdgeSlider]).
 */
@Composable
internal fun SketchToolControlPanel(
    uiState: StudioUiState,
    onSelectBrushType: (BrushType) -> Unit,
    onSelectBrushColor: (Int) -> Unit,
) {
    val enabled = !uiState.isSaving
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .widthIn(max = 640.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BrushType.entries.forEach { brush ->
                BrushPill(
                    brush = brush,
                    selected = uiState.brushType == brush,
                    enabled = enabled,
                    onClick = { onSelectBrushType(brush) },
                )
            }
        }

        ColorSwatchRow(
            selectedColorArgb = uiState.brushColorArgb,
            onSelectColor = onSelectBrushColor,
            tagPrefix = "editor_brush_color",
            enabled = enabled,
        )
    }
}

@Composable
private fun AddTextPill(
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val addTextCd = stringResource(R.string.add_text_layer)
    Box(
        modifier =
            Modifier
                .heightIn(min = 48.dp)
                .widthIn(min = 48.dp)
                .clip(PillShape)
                .semantics { contentDescription = addTextCd }
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .testTag("add_another_text_button"),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier =
                Modifier
                    .height(PillVisualHeight)
                    .clip(PillShape)
                    .background(ObsidianSurfaceVariant, PillShape)
                    .border(1.dp, HairlineBorder, PillShape)
                    .padding(start = 8.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val tint = if (enabled) ShutterAmber else ShutterAmber.copy(alpha = 0.38f)
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = stringResource(R.string.studio_mode_text_short),
                style = MaterialTheme.typography.labelLarge,
                color = tint,
                maxLines = 1,
                // The clickable parent already announces "Add Text"; avoid a second readout.
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
    }
}

/** Dark hairline capsule drawn behind a row of 48dp-tall segments (visual 40dp tall). */
@Composable
private fun HairlineCapsuleGroup(content: @Composable RowScope.() -> Unit) {
    Box(contentAlignment = Alignment.Center) {
        Box(
            modifier =
                Modifier
                    .matchParentSize()
                    .padding(vertical = 4.dp)
                    .clip(PillShape)
                    .background(ObsidianSurfaceVariant, PillShape)
                    .border(1.dp, HairlineBorder, PillShape),
        )
        Row(
            modifier =
                Modifier
                    .padding(horizontal = 3.dp)
                    .selectableGroup(),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

@Composable
private fun DockSegment(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    activeContainer: Color,
    activeBorder: Color,
    activeContent: Color,
    testTag: String,
    onClick: () -> Unit,
    fontFamily: FontFamily? = null,
) {
    val contentColor =
        (if (selected) activeContent else TextSecondaryDark)
            .let { if (enabled) it else it.copy(alpha = 0.38f) }
    Box(
        modifier =
            Modifier
                .heightIn(min = 48.dp)
                .widthIn(min = 48.dp)
                .clip(PillShape)
                .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
                .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier
                    .height(32.dp)
                    .clip(PillShape)
                    .then(
                        if (selected) {
                            Modifier
                                .background(activeContainer, PillShape)
                                .border(1.dp, activeBorder, PillShape)
                        } else {
                            Modifier
                        },
                    ).padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontFamily = fontFamily,
                color = contentColor,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun BrushPill(
    brush: BrushType,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val baseContent = if (selected) StudioCyan else TextPrimaryDark
    val contentColor = if (enabled) baseContent else baseContent.copy(alpha = 0.38f)
    Box(
        modifier =
            Modifier
                .heightIn(min = 48.dp)
                .widthIn(min = 48.dp)
                .clip(PillShape)
                .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
                .testTag("editor_brush_type_${brush.name.lowercase()}"),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier =
                Modifier
                    .height(PillVisualHeight)
                    .clip(PillShape)
                    .background(if (selected) StudioCyanContainer else ObsidianSurfaceVariant, PillShape)
                    .border(1.dp, if (selected) StudioCyan else HairlineBorder, PillShape)
                    .padding(start = 10.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = brush.icon(),
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = stringResource(brush.dockLabelRes()),
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
                maxLines = 1,
            )
        }
    }
}

private fun BrushType.icon(): ImageVector =
    when (this) {
        BrushType.INK_PEN -> Icons.Default.Edit
        BrushType.HIGHLIGHTER -> Icons.Default.BorderColor
        BrushType.ARROW_CALLOUT -> Icons.Default.NorthEast
        BrushType.NEON_GLOW -> Icons.Default.AutoAwesome
    }
