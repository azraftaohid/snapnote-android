package me.azraftaohid.snapnote.feature.settings

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import me.azraftaohid.snapnote.R
import me.azraftaohid.snapnote.core.designsystem.ColorSwatchRow
import me.azraftaohid.snapnote.core.designsystem.ShutterAmber
import me.azraftaohid.snapnote.core.designsystem.labelRes
import me.azraftaohid.snapnote.core.designsystem.toComposeFontFamily
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.CameraAspectRatio
import me.azraftaohid.snapnote.core.model.PostCaptureBehavior
import me.azraftaohid.snapnote.core.model.SnapNoteSettings
import me.azraftaohid.snapnote.core.model.TextBgStyle
import me.azraftaohid.snapnote.core.model.TextFontOption
import kotlin.math.roundToInt

@Composable
internal fun AfterCaptureSection(
    settings: SnapNoteSettings,
    onSelectPostCaptureBehavior: (PostCaptureBehavior) -> Unit,
    onToggleAutoKeyboard: (Boolean) -> Unit,
) {
    SettingsSectionCard(title = stringResource(R.string.settings_section_after_capture)) {
        val behaviors =
            listOf(
                Triple(
                    PostCaptureBehavior.INSTANT_TEXT,
                    Icons.Default.TextFields,
                    "setting_behavior_instant_text",
                ),
                Triple(
                    PostCaptureBehavior.FREEHAND_SKETCH,
                    Icons.Default.Brush,
                    "setting_behavior_freehand_sketch",
                ),
                Triple(
                    PostCaptureBehavior.ASK_EVERY_TIME,
                    Icons.Default.TouchApp,
                    "setting_behavior_ask_every_time",
                ),
            )

        Column(
            modifier = Modifier.selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            behaviors.forEach { (behavior, icon, tag) ->
                BehaviorOptionRow(
                    behavior = behavior,
                    icon = icon,
                    selected = settings.postCaptureBehavior == behavior,
                    testTag = tag,
                    onClick = { onSelectPostCaptureBehavior(behavior) },
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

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
    val textSizeSliderCd = stringResource(R.string.studio_text_size_slider_cd)
    SettingsSectionCard(title = stringResource(R.string.settings_section_text_defaults)) {
        Text(
            text = stringResource(R.string.settings_badge_style_label),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TextBgStyle.entries.forEach { style ->
                FilterChip(
                    selected = settings.defaultTextBgStyle == style,
                    onClick = { onSelectDefaultTextBg(style) },
                    label = { Text(stringResource(style.labelRes())) },
                    colors =
                        FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ShutterAmber,
                            selectedLabelColor = Color(0xFF140C00),
                        ),
                    modifier =
                        Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("setting_text_bg_${style.name.lowercase()}"),
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = stringResource(R.string.settings_font_label),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TextFontOption.entries.forEach { fontOpt ->
                FilterChip(
                    selected = settings.defaultTextFont == fontOpt,
                    onClick = { onSelectDefaultTextFont(fontOpt) },
                    label = {
                        Text(
                            text = stringResource(fontOpt.labelRes()),
                            fontFamily = fontOpt.toComposeFontFamily(),
                        )
                    },
                    colors =
                        FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ShutterAmber,
                            selectedLabelColor = Color(0xFF140C00),
                        ),
                    modifier =
                        Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("setting_text_font_${fontOpt.name.lowercase()}"),
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.settings_text_size_label),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text =
                    stringResource(
                        R.string.settings_text_size_value_format,
                        textSizeSliderValue.roundToInt(),
                    ),
                style = MaterialTheme.typography.labelMedium,
                color = ShutterAmber,
            )
        }
        Slider(
            value = textSizeSliderValue,
            onValueChange = { textSizeSliderValue = it },
            onValueChangeFinished = { onChangeDefaultTextSize(textSizeSliderValue) },
            valueRange = SnapNoteSettings.MIN_TEXT_SIZE_SP..SnapNoteSettings.MAX_TEXT_SIZE_SP,
            colors =
                SliderDefaults.colors(
                    thumbColor = ShutterAmber,
                    activeTrackColor = ShutterAmber,
                ),
            modifier =
                Modifier
                    .semantics { contentDescription = textSizeSliderCd }
                    .testTag("setting_text_size_slider"),
        )

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.settings_text_color_label),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(6.dp))
        ColorSwatchRow(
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
    val brushWidthSliderCd = stringResource(R.string.studio_brush_width_slider_cd)
    SettingsSectionCard(title = stringResource(R.string.settings_section_sketch_defaults)) {
        Text(
            text = stringResource(R.string.settings_brush_tool_label),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BrushType.entries.forEach { brush ->
                FilterChip(
                    selected = settings.defaultBrushType == brush,
                    onClick = { onSelectDefaultBrushType(brush) },
                    label = { Text(stringResource(brush.labelRes())) },
                    colors =
                        FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ShutterAmber,
                            selectedLabelColor = Color(0xFF140C00),
                        ),
                    modifier =
                        Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("setting_brush_type_${brush.name.lowercase()}"),
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.settings_stroke_width_label),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text =
                    stringResource(
                        R.string.settings_stroke_width_value_format,
                        brushWidthSliderValue.roundToInt(),
                    ),
                style = MaterialTheme.typography.labelMedium,
                color = ShutterAmber,
            )
        }
        Slider(
            value = brushWidthSliderValue,
            onValueChange = { brushWidthSliderValue = it },
            onValueChangeFinished = { onChangeDefaultBrushWidth(brushWidthSliderValue) },
            valueRange = SnapNoteSettings.MIN_BRUSH_WIDTH_DP..SnapNoteSettings.MAX_BRUSH_WIDTH_DP,
            colors =
                SliderDefaults.colors(
                    thumbColor = ShutterAmber,
                    activeTrackColor = ShutterAmber,
                ),
            modifier =
                Modifier
                    .semantics { contentDescription = brushWidthSliderCd }
                    .testTag("setting_brush_width_slider"),
        )

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.settings_ink_color_label),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(6.dp))
        ColorSwatchRow(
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
    SettingsSectionCard(title = stringResource(R.string.settings_section_camera_export)) {
        Text(
            text = stringResource(R.string.settings_aspect_ratio_label),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CameraAspectRatio.entries.forEach { ratio ->
                FilterChip(
                    selected = settings.cameraAspectRatio == ratio,
                    onClick = { onSelectCameraAspectRatio(ratio) },
                    label = { Text(stringResource(ratio.labelRes())) },
                    colors =
                        FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ShutterAmber,
                            selectedLabelColor = Color(0xFF140C00),
                        ),
                    modifier =
                        Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("setting_aspect_ratio_${ratio.name.lowercase()}"),
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SettingSwitchRow(
                icon = Icons.Default.Schedule,
                title = stringResource(R.string.settings_timestamp_title),
                subtitle = stringResource(R.string.settings_timestamp_subtitle),
                checked = settings.autoStampTimestamp,
                testTag = "setting_timestamp_switch",
                onCheckedChange = onToggleTimestamp,
            )

            SettingSwitchRow(
                icon = Icons.Default.GridOn,
                title = stringResource(R.string.settings_grid_title),
                subtitle = stringResource(R.string.settings_grid_subtitle),
                checked = settings.showCompositionGrid,
                testTag = "setting_grid_switch",
                onCheckedChange = onToggleGrid,
            )

            SettingSwitchRow(
                icon = Icons.Default.Vibration,
                title = stringResource(R.string.settings_haptics_title),
                subtitle = stringResource(R.string.settings_haptics_subtitle),
                checked = settings.hapticFeedback,
                testTag = "setting_haptics_switch",
                onCheckedChange = onToggleHaptics,
            )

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
}
