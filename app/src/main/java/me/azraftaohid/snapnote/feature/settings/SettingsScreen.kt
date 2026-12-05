package me.azraftaohid.snapnote.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.azraftaohid.snapnote.R
import me.azraftaohid.snapnote.core.designsystem.ColorSwatchRow
import me.azraftaohid.snapnote.core.designsystem.CoralAlert
import me.azraftaohid.snapnote.core.designsystem.ObsidianBackground
import me.azraftaohid.snapnote.core.designsystem.ObsidianElevated
import me.azraftaohid.snapnote.core.designsystem.ShutterAmber
import me.azraftaohid.snapnote.core.designsystem.StudioScreenHeader
import me.azraftaohid.snapnote.core.designsystem.labelRes
import me.azraftaohid.snapnote.core.designsystem.toComposeFontFamily
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.CameraAspectRatio
import me.azraftaohid.snapnote.core.model.PostCaptureBehavior
import me.azraftaohid.snapnote.core.model.TextBgStyle
import me.azraftaohid.snapnote.core.model.TextFontOption
import kotlin.math.roundToInt

@Composable
fun SettingsRoute(
    onNavigateBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    SettingsScreen(
        uiState = uiState,
        onNavigateBack = onNavigateBack,
        onSelectPostCaptureBehavior = viewModel::onSelectPostCaptureBehavior,
        onToggleAutoKeyboard = viewModel::onToggleAutoKeyboard,
        onSelectDefaultTextBg = viewModel::onSelectDefaultTextBg,
        onSelectDefaultTextFont = viewModel::onSelectDefaultTextFont,
        onChangeDefaultTextSize = viewModel::onChangeDefaultTextSize,
        onSelectDefaultTextColor = viewModel::onSelectDefaultTextColor,
        onSelectDefaultBrushType = viewModel::onSelectDefaultBrushType,
        onSelectDefaultBrushColor = viewModel::onSelectDefaultBrushColor,
        onChangeDefaultBrushWidth = viewModel::onChangeDefaultBrushWidth,
        onSelectCameraAspectRatio = viewModel::onSelectCameraAspectRatio,
        onToggleTimestamp = viewModel::onToggleTimestamp,
        onToggleGrid = viewModel::onToggleGrid,
        onToggleHaptics = viewModel::onToggleHaptics,
        onToggleWorkflowHints = viewModel::onToggleWorkflowHints,
        onResetDefaults = viewModel::onResetDefaults,
        onClearAllSnaps = viewModel::onClearAllSnaps,
        onSnackbarHandled = viewModel::onSnackbarHandled,
    )
}

@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    onNavigateBack: () -> Unit,
    onSelectPostCaptureBehavior: (PostCaptureBehavior) -> Unit,
    onToggleAutoKeyboard: (Boolean) -> Unit,
    onSelectDefaultTextBg: (TextBgStyle) -> Unit,
    onSelectDefaultTextFont: (TextFontOption) -> Unit,
    onChangeDefaultTextSize: (Float) -> Unit,
    onSelectDefaultTextColor: (Int) -> Unit,
    onSelectDefaultBrushType: (BrushType) -> Unit,
    onSelectDefaultBrushColor: (Int) -> Unit,
    onChangeDefaultBrushWidth: (Float) -> Unit,
    onSelectCameraAspectRatio: (CameraAspectRatio) -> Unit,
    onToggleTimestamp: (Boolean) -> Unit,
    onToggleGrid: (Boolean) -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onToggleWorkflowHints: (Boolean) -> Unit,
    onResetDefaults: () -> Unit,
    onClearAllSnaps: () -> Unit,
    onSnackbarHandled: () -> Unit,
) {
    val settings = uiState.settings
    var showResetDialog by remember { mutableStateOf(false) }
    var showClearSnapsDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    val restoredMessage = stringResource(R.string.settings_restored_snackbar)
    val clearedMessage = stringResource(R.string.clear_all_snaps_snackbar)
    val failedMessage = stringResource(R.string.settings_update_failed_snackbar)

    LaunchedEffect(uiState.snackbarEvent) {
        val event = uiState.snackbarEvent ?: return@LaunchedEffect
        val message =
            when (event) {
                SettingsSnackbarEvent.SETTINGS_RESTORED -> restoredMessage
                SettingsSnackbarEvent.SNAPS_CLEARED -> clearedMessage
                SettingsSnackbarEvent.UPDATE_FAILED -> failedMessage
            }
        snackbarHostState.currentSnackbarData?.dismiss()
        snackbarHostState.showSnackbar(
            message = message,
            duration = SnackbarDuration.Short,
        )
        onSnackbarHandled()
    }

    val navAndHorizontalCutout =
        WindowInsets.navigationBars
            .union(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .asPaddingValues()
    val layoutDirection = LocalLayoutDirection.current

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = ObsidianBackground,
        topBar = {
            StudioScreenHeader(
                title = stringResource(R.string.settings_title),
                subtitle = null,
                backContentDescription = stringResource(R.string.navigate_back),
                backButtonTestTag = "settings_back_button",
                onNavigateBack = onNavigateBack,
                modifier = Modifier.testTag("settings_header"),
            )
        },
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier =
                    Modifier.padding(
                        start = navAndHorizontalCutout.calculateLeftPadding(layoutDirection),
                        end = navAndHorizontalCutout.calculateRightPadding(layoutDirection),
                        bottom = navAndHorizontalCutout.calculateBottomPadding() + 8.dp,
                    ),
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = ObsidianElevated,
                    contentColor = Color.White,
                    actionColor = ShutterAmber,
                    shape = RoundedCornerShape(14.dp),
                )
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding())
                    .testTag("settings_list"),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding =
                PaddingValues(
                    start = 16.dp + navAndHorizontalCutout.calculateLeftPadding(layoutDirection),
                    end = 16.dp + navAndHorizontalCutout.calculateRightPadding(layoutDirection),
                    top = 8.dp,
                    bottom = navAndHorizontalCutout.calculateBottomPadding() + 24.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "section_after_capture") {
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

            item(key = "section_text_defaults") {
                var textSizeSliderValue by remember(settings.defaultTextSizeSp) {
                    mutableFloatStateOf(settings.defaultTextSizeSp.coerceIn(14f, 48f))
                }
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
                        valueRange = 14f..48f,
                        colors =
                            SliderDefaults.colors(
                                thumbColor = ShutterAmber,
                                activeTrackColor = ShutterAmber,
                            ),
                        modifier = Modifier.testTag("setting_text_size_slider"),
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

            item(key = "section_sketch_defaults") {
                var brushWidthSliderValue by remember(settings.defaultBrushWidthDp) {
                    mutableFloatStateOf(settings.defaultBrushWidthDp.coerceIn(2f, 22f))
                }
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
                        valueRange = 2f..22f,
                        colors =
                            SliderDefaults.colors(
                                thumbColor = ShutterAmber,
                                activeTrackColor = ShutterAmber,
                            ),
                        modifier = Modifier.testTag("setting_brush_width_slider"),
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

            item(key = "section_camera_export") {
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

            item(key = "section_clear_snaps") {
                OutlinedButton(
                    onClick = { showClearSnapsDialog = true },
                    enabled = !uiState.isClearingSnaps,
                    modifier =
                        Modifier
                            .widthIn(max = 640.dp)
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("clear_all_snaps_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, CoralAlert.copy(alpha = 0.4f)),
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteSweep,
                        contentDescription = null,
                        tint = CoralAlert,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.clear_all_snaps),
                        style = MaterialTheme.typography.labelLarge,
                        color = CoralAlert,
                    )
                }
            }

            item(key = "section_reset") {
                OutlinedButton(
                    onClick = { showResetDialog = true },
                    modifier =
                        Modifier
                            .widthIn(max = 640.dp)
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("reset_settings_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                ) {
                    Icon(
                        imageVector = Icons.Default.RestartAlt,
                        contentDescription = null,
                        tint = ShutterAmber,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.reset_to_defaults),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }

    if (showClearSnapsDialog) {
        SettingsConfirmDialog(
            title = stringResource(R.string.clear_all_snaps_dialog_title),
            message = stringResource(R.string.clear_all_snaps_dialog_message),
            cancelLabel = stringResource(R.string.cancel_action),
            confirmLabel = stringResource(R.string.clear_all_snaps_confirm_action),
            confirmColor = CoralAlert,
            cancelTestTag = "cancel_clear_all_snaps_button",
            confirmTestTag = "confirm_clear_all_snaps_button",
            onDismiss = { showClearSnapsDialog = false },
            onConfirm = {
                showClearSnapsDialog = false
                onClearAllSnaps()
            },
        )
    }

    if (showResetDialog) {
        SettingsConfirmDialog(
            title = stringResource(R.string.reset_settings_dialog_title),
            message = stringResource(R.string.reset_settings_dialog_message),
            cancelLabel = stringResource(R.string.cancel_action),
            confirmLabel = stringResource(R.string.reset_confirm_action),
            confirmColor = ShutterAmber,
            cancelTestTag = "cancel_reset_settings_button",
            confirmTestTag = "confirm_reset_settings_button",
            onDismiss = { showResetDialog = false },
            onConfirm = {
                showResetDialog = false
                onResetDefaults()
            },
        )
    }
}
