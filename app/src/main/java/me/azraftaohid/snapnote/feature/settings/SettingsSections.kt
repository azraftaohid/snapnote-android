package me.azraftaohid.snapnote.feature.settings

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import me.azraftaohid.snapnote.R
import me.azraftaohid.snapnote.core.designsystem.ColorSwatchRow
import me.azraftaohid.snapnote.core.designsystem.ObsidianSurfaceVariant
import me.azraftaohid.snapnote.core.designsystem.OnShutterAmber
import me.azraftaohid.snapnote.core.designsystem.OnStudioCyan
import me.azraftaohid.snapnote.core.designsystem.ShutterAmber
import me.azraftaohid.snapnote.core.designsystem.StudioCyan
import me.azraftaohid.snapnote.core.designsystem.StudioHairlineDivider
import me.azraftaohid.snapnote.core.designsystem.StudioSectionGroup
import me.azraftaohid.snapnote.core.designsystem.StudioSegment
import me.azraftaohid.snapnote.core.designsystem.StudioSegmentedControl
import me.azraftaohid.snapnote.core.designsystem.TextSecondaryDark
import me.azraftaohid.snapnote.core.designsystem.cameraModeLabelRes
import me.azraftaohid.snapnote.core.designsystem.descriptionRes
import me.azraftaohid.snapnote.core.designsystem.labelRes
import me.azraftaohid.snapnote.core.designsystem.toComposeFontFamily
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.CameraAspectRatio
import me.azraftaohid.snapnote.core.model.PostCaptureBehavior
import me.azraftaohid.snapnote.core.model.SnapNoteSettings
import me.azraftaohid.snapnote.core.model.TextBgStyle
import me.azraftaohid.snapnote.core.model.TextFontOption
import kotlin.math.roundToInt

/** Width at which the eight 48.dp color swatches fit inline beside their label without scrolling. */
private val InlineSwatchMinWidth = 470.dp

/** Above this width, After Capture segments also show their icons without truncating labels. */
private val SegmentIconMinWidth = 340.dp

private val SettingsGroupModifier = Modifier.widthIn(max = 640.dp)

@Composable
internal fun AfterCaptureSection(
    settings: SnapNoteSettings,
    onSelectPostCaptureBehavior: (PostCaptureBehavior) -> Unit,
    onToggleAutoKeyboard: (Boolean) -> Unit,
) {
    StudioSectionGroup(
        eyebrow = stringResource(R.string.settings_section_after_capture),
        modifier = SettingsGroupModifier,
    ) {
        BoxWithConstraints(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(SettingsGroupContentPadding),
        ) {
            val showIcons = maxWidth >= SegmentIconMinWidth
            val segments =
                listOf(
                    Triple(PostCaptureBehavior.INSTANT_TEXT, Icons.Default.TextFields, "setting_behavior_instant_text"),
                    Triple(PostCaptureBehavior.FREEHAND_SKETCH, Icons.Default.Brush, "setting_behavior_freehand_sketch"),
                    Triple(PostCaptureBehavior.ASK_EVERY_TIME, Icons.Default.TouchApp, "setting_behavior_ask_every_time"),
                ).map { (behavior, icon, tag) ->
                    StudioSegment(
                        value = behavior,
                        label = stringResource(behavior.cameraModeLabelRes()),
                        icon = if (showIcons) icon else null,
                        testTag = tag,
                    )
                }
            val isSketch = settings.postCaptureBehavior == PostCaptureBehavior.FREEHAND_SKETCH
            Column {
                StudioSegmentedControl(
                    segments = segments,
                    selected = settings.postCaptureBehavior,
                    onSelect = onSelectPostCaptureBehavior,
                    activeContainerColor = if (isSketch) StudioCyan else ShutterAmber,
                    activeContentColor = if (isSketch) OnStudioCyan else OnShutterAmber,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = stringResource(settings.postCaptureBehavior.descriptionRes()),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondaryDark,
                    modifier =
                        Modifier
                            .padding(horizontal = 4.dp)
                            .testTag("setting_behavior_description"),
                )
            }
        }
        StudioHairlineDivider()
        SettingSwitchRow(
            icon = Icons.Default.Keyboard,
            title = stringResource(R.string.settings_auto_keyboard_title),
            subtitle = stringResource(R.string.settings_auto_keyboard_subtitle),
            checked = settings.autoShowKeyboardInTextMode,
            testTag = "setting_auto_keyboard_switch",
            onCheckedChange = onToggleAutoKeyboard,
        )
    }
}

@Composable
internal fun TextDefaultsSection(
    settings: SnapNoteSettings,
    writeFailureCount: Int,
    onSelectDefaultTextBg: (TextBgStyle) -> Unit,
    onSelectDefaultTextFont: (TextFontOption) -> Unit,
    onChangeDefaultTextSize: (Float) -> Unit,
    onSelectDefaultTextColor: (Int) -> Unit,
) {
    var textSizeSliderValue by remember(settings.defaultTextSizeSp, writeFailureCount) {
        mutableFloatStateOf(
            settings.defaultTextSizeSp.coerceIn(
                SnapNoteSettings.MIN_TEXT_SIZE_SP,
                SnapNoteSettings.MAX_TEXT_SIZE_SP,
            ),
        )
    }
    StudioSectionGroup(
        eyebrow = stringResource(R.string.settings_section_text_defaults),
        modifier = SettingsGroupModifier,
    ) {
        TextLivePreviewBanner(
            bgStyle = settings.defaultTextBgStyle,
            font = settings.defaultTextFont,
            colorArgb = settings.defaultTextColorArgb,
            textSizeSp = textSizeSliderValue,
            modifier = Modifier.padding(SettingsGroupContentPadding),
        )
        StudioHairlineDivider()
        SettingsPillRow(
            label = stringResource(R.string.settings_badge_style_label),
            pills =
                TextBgStyle.entries.map { style ->
                    SettingsPill(style, stringResource(style.labelRes()), "setting_text_bg_${style.name.lowercase()}")
                },
            selected = settings.defaultTextBgStyle,
            onSelect = onSelectDefaultTextBg,
        )
        StudioHairlineDivider()
        SettingsPillRow(
            label = stringResource(R.string.settings_font_label),
            pills =
                TextFontOption.entries.map { font ->
                    SettingsPill(
                        value = font,
                        label = stringResource(font.labelRes()),
                        testTag = "setting_text_font_${font.name.lowercase()}",
                        fontFamily = font.toComposeFontFamily(),
                    )
                },
            selected = settings.defaultTextFont,
            onSelect = onSelectDefaultTextFont,
        )
        StudioHairlineDivider()
        SettingsSliderRow(
            label = stringResource(R.string.settings_text_size_label),
            readout = stringResource(R.string.settings_text_size_value_format, textSizeSliderValue.roundToInt()),
            value = textSizeSliderValue,
            onValueChange = { textSizeSliderValue = it },
            onValueChangeFinished = { onChangeDefaultTextSize(textSizeSliderValue) },
            valueRange = SnapNoteSettings.MIN_TEXT_SIZE_SP..SnapNoteSettings.MAX_TEXT_SIZE_SP,
            accent = ShutterAmber,
            sliderContentDescription = stringResource(R.string.studio_text_size_slider_cd),
            testTag = "setting_text_size_slider",
        )
        StudioHairlineDivider()
        SettingsSwatchRow(
            label = stringResource(R.string.settings_text_color_label),
            selectedColorArgb = settings.defaultTextColorArgb,
            onSelectColor = onSelectDefaultTextColor,
            tagPrefix = "setting_text_color",
        )
    }
}

@Composable
internal fun SketchDefaultsSection(
    settings: SnapNoteSettings,
    writeFailureCount: Int,
    onSelectDefaultBrushType: (BrushType) -> Unit,
    onChangeDefaultBrushWidth: (Float) -> Unit,
    onSelectDefaultBrushColor: (Int) -> Unit,
) {
    var brushWidthSliderValue by remember(settings.defaultBrushWidthDp, writeFailureCount) {
        mutableFloatStateOf(
            settings.defaultBrushWidthDp.coerceIn(
                SnapNoteSettings.MIN_BRUSH_WIDTH_DP,
                SnapNoteSettings.MAX_BRUSH_WIDTH_DP,
            ),
        )
    }
    StudioSectionGroup(
        eyebrow = stringResource(R.string.settings_section_sketch_defaults),
        modifier = SettingsGroupModifier,
    ) {
        BrushLivePreviewBanner(
            brushType = settings.defaultBrushType,
            colorArgb = settings.defaultBrushColorArgb,
            widthDp = brushWidthSliderValue,
            modifier = Modifier.padding(SettingsGroupContentPadding),
        )
        StudioHairlineDivider()
        SettingsPillRow(
            label = stringResource(R.string.settings_brush_tool_label),
            pills =
                BrushType.entries.map { brush ->
                    SettingsPill(brush, stringResource(brush.labelRes()), "setting_brush_type_${brush.name.lowercase()}")
                },
            selected = settings.defaultBrushType,
            onSelect = onSelectDefaultBrushType,
            activeColor = StudioCyan,
            activeContentColor = OnStudioCyan,
        )
        StudioHairlineDivider()
        SettingsSliderRow(
            label = stringResource(R.string.settings_stroke_width_label),
            readout = stringResource(R.string.settings_stroke_width_value_format, brushWidthSliderValue.roundToInt()),
            value = brushWidthSliderValue,
            onValueChange = { brushWidthSliderValue = it },
            onValueChangeFinished = { onChangeDefaultBrushWidth(brushWidthSliderValue) },
            valueRange = SnapNoteSettings.MIN_BRUSH_WIDTH_DP..SnapNoteSettings.MAX_BRUSH_WIDTH_DP,
            accent = StudioCyan,
            sliderContentDescription = stringResource(R.string.studio_brush_width_slider_cd),
            testTag = "setting_brush_width_slider",
        )
        StudioHairlineDivider()
        SettingsSwatchRow(
            label = stringResource(R.string.settings_ink_color_label),
            selectedColorArgb = settings.defaultBrushColorArgb,
            onSelectColor = onSelectDefaultBrushColor,
            tagPrefix = "setting_brush_color",
        )
    }
}

@Composable
internal fun CameraExportSection(
    settings: SnapNoteSettings,
    onSelectCameraAspectRatio: (CameraAspectRatio) -> Unit,
    onToggleTimestamp: (Boolean) -> Unit,
    onToggleGrid: (Boolean) -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onToggleWorkflowHints: (Boolean) -> Unit,
) {
    StudioSectionGroup(
        eyebrow = stringResource(R.string.settings_section_camera_export),
        modifier = SettingsGroupModifier,
    ) {
        SettingsPillRow(
            label = stringResource(R.string.settings_aspect_ratio_label),
            pills =
                CameraAspectRatio.entries.map { ratio ->
                    SettingsPill(ratio, stringResource(ratio.labelRes()), "setting_aspect_ratio_${ratio.name.lowercase()}")
                },
            selected = settings.cameraAspectRatio,
            onSelect = onSelectCameraAspectRatio,
        )
        StudioHairlineDivider()
        SettingSwitchRow(
            icon = Icons.Default.Schedule,
            title = stringResource(R.string.settings_timestamp_title),
            subtitle = stringResource(R.string.settings_timestamp_subtitle),
            checked = settings.autoStampTimestamp,
            testTag = "setting_timestamp_switch",
            onCheckedChange = onToggleTimestamp,
        )
        StudioHairlineDivider()
        SettingSwitchRow(
            icon = Icons.Default.GridOn,
            title = stringResource(R.string.settings_grid_title),
            subtitle = stringResource(R.string.settings_grid_subtitle),
            checked = settings.showCompositionGrid,
            testTag = "setting_grid_switch",
            onCheckedChange = onToggleGrid,
        )
        StudioHairlineDivider()
        SettingSwitchRow(
            icon = Icons.Default.Vibration,
            title = stringResource(R.string.settings_haptics_title),
            subtitle = stringResource(R.string.settings_haptics_subtitle),
            checked = settings.hapticFeedback,
            testTag = "setting_haptics_switch",
            onCheckedChange = onToggleHaptics,
        )
        StudioHairlineDivider()
        SettingSwitchRow(
            icon = Icons.Default.TouchApp,
            title = stringResource(R.string.settings_workflow_hints_title),
            subtitle = stringResource(R.string.settings_workflow_hints_subtitle),
            checked = settings.showWorkflowHints,
            testTag = "setting_workflow_hints_switch",
            onCheckedChange = onToggleWorkflowHints,
        )
    }
}

/** Label + slim accent slider + right-aligned monospace readout; persists only on release. */
@Composable
private fun SettingsSliderRow(
    label: String,
    readout: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    accent: Color,
    sliderContentDescription: String,
    testTag: String,
) {
    SettingsControlRow(label = label) {
        Slider(
            value = value,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = valueRange,
            colors =
                SliderDefaults.colors(
                    thumbColor = accent,
                    activeTrackColor = accent,
                    inactiveTrackColor = ObsidianSurfaceVariant,
                ),
            modifier =
                Modifier
                    .weight(1f)
                    .semantics { contentDescription = sliderContentDescription }
                    .testTag(testTag),
        )
        Text(
            text = readout,
            style = MaterialTheme.typography.labelMedium,
            color = accent,
            textAlign = TextAlign.End,
            modifier =
                Modifier
                    .widthIn(min = 52.dp)
                    .padding(start = 8.dp),
        )
    }
}

/** Palette row: inline beside its label on wide groups, stacked below it on narrow phones. */
@Composable
private fun SettingsSwatchRow(
    label: String,
    selectedColorArgb: Int,
    onSelectColor: (Int) -> Unit,
    tagPrefix: String,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        if (maxWidth >= InlineSwatchMinWidth) {
            SettingsControlRow(label = label) {
                ColorSwatchRow(
                    selectedColorArgb = selectedColorArgb,
                    onSelectColor = onSelectColor,
                    tagPrefix = tagPrefix,
                    modifier = Modifier.weight(1f),
                )
            }
        } else {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextSecondaryDark,
                )
                Spacer(modifier = Modifier.height(4.dp))
                ColorSwatchRow(
                    selectedColorArgb = selectedColorArgb,
                    onSelectColor = onSelectColor,
                    tagPrefix = tagPrefix,
                )
            }
        }
    }
}
