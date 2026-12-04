package me.azraftaohid.snapnote

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import me.azraftaohid.snapnote.core.designsystem.descriptionRes
import me.azraftaohid.snapnote.core.designsystem.labelRes
import me.azraftaohid.snapnote.core.designsystem.titleRes
import me.azraftaohid.snapnote.core.designsystem.toComposeFontFamily
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.CameraAspectRatio
import me.azraftaohid.snapnote.core.model.PostCaptureBehavior
import me.azraftaohid.snapnote.core.model.SnapNoteSettings
import me.azraftaohid.snapnote.core.model.TextBgStyle
import me.azraftaohid.snapnote.core.model.TextFontOption
import me.azraftaohid.snapnote.data.SnapNoteRepository
import me.azraftaohid.snapnote.ui.StudioScreenHeader
import me.azraftaohid.snapnote.ui.theme.AnnotationPalette
import me.azraftaohid.snapnote.ui.theme.MyApplicationTheme
import me.azraftaohid.snapnote.ui.theme.ObsidianBackground
import me.azraftaohid.snapnote.ui.theme.ObsidianElevated
import me.azraftaohid.snapnote.ui.theme.ObsidianSurface
import me.azraftaohid.snapnote.ui.theme.ShutterAmber
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@AndroidEntryPoint
class SettingsActivity : ComponentActivity() {
    @Inject
    lateinit var repository: SnapNoteRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            MyApplicationTheme {
                val settings by repository.settingsFlow.collectAsStateWithLifecycle(
                    initialValue = SnapNoteSettings()
                )
                val scope = rememberCoroutineScope()

                SettingsScreen(
                    settings = settings,
                    onNavigateBack = { finish() },
                    onSelectPostCaptureBehavior = { behavior ->
                        scope.launch { repository.updatePostCaptureBehavior(behavior) }
                    },
                    onToggleAutoKeyboard = { enabled ->
                        scope.launch { repository.updateAutoShowKeyboard(enabled) }
                    },
                    onSelectDefaultTextBg = { bg ->
                        scope.launch { repository.updateDefaultTextBgStyle(bg) }
                    },
                    onSelectDefaultTextFont = { font ->
                        scope.launch { repository.updateDefaultTextFont(font) }
                    },
                    onChangeDefaultTextSize = { size ->
                        scope.launch { repository.updateDefaultTextSize(size) }
                    },
                    onSelectDefaultTextColor = { color ->
                        scope.launch { repository.updateDefaultTextColor(color) }
                    },
                    onSelectDefaultBrushType = { brush ->
                        scope.launch { repository.updateDefaultBrushType(brush) }
                    },
                    onSelectDefaultBrushColor = { color ->
                        scope.launch { repository.updateDefaultBrushColor(color) }
                    },
                    onChangeDefaultBrushWidth = { width ->
                        scope.launch { repository.updateDefaultBrushWidth(width) }
                    },
                    onSelectCameraAspectRatio = { ratio ->
                        scope.launch { repository.updateCameraAspectRatio(ratio) }
                    },
                    onToggleTimestamp = { enabled ->
                        scope.launch { repository.updateAutoStampTimestamp(enabled) }
                    },
                    onToggleGrid = { enabled ->
                        scope.launch { repository.updateShowCompositionGrid(enabled) }
                    },
                    onToggleHaptics = { enabled ->
                        scope.launch { repository.updateHapticFeedback(enabled) }
                    },
                    onToggleWorkflowHints = { enabled ->
                        scope.launch { repository.updateShowWorkflowHints(enabled) }
                    },
                    onResetDefaults = {
                        scope.launch { repository.resetSettingsToDefaults() }
                    }
                )
            }
        }
    }
}

@Composable
fun SettingsScreen(
    settings: SnapNoteSettings,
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
    onResetDefaults: () -> Unit
) {
    var showResetDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val uiScope = rememberCoroutineScope()
    val restoredMessage = stringResource(R.string.settings_restored_snackbar)

    val navAndCutoutPadding = WindowInsets.navigationBars.union(WindowInsets.displayCutout).asPaddingValues()
    val layoutDirection = LocalLayoutDirection.current

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = ObsidianBackground,
        topBar = {
            StudioScreenHeader(
                title = stringResource(R.string.settings_title),
                subtitle = null,
                backContentDescription = stringResource(R.string.back_to_camera),
                backButtonTestTag = "settings_back_button",
                onNavigateBack = onNavigateBack,
                modifier = Modifier.testTag("settings_header")
            )
        },
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(bottom = navAndCutoutPadding.calculateBottomPadding() + 8.dp)
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = ObsidianElevated,
                    contentColor = Color.White,
                    actionColor = ShutterAmber,
                    shape = RoundedCornerShape(14.dp)
                )
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .testTag("settings_list"),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(
                start = 16.dp + navAndCutoutPadding.calculateLeftPadding(layoutDirection),
                end = 16.dp + navAndCutoutPadding.calculateRightPadding(layoutDirection),
                top = 8.dp,
                bottom = navAndCutoutPadding.calculateBottomPadding() + 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. After Capture
            item(key = "section_after_capture") {
                SectionCard(title = stringResource(R.string.settings_section_after_capture)) {
                    val behaviors = listOf(
                        Triple(
                            PostCaptureBehavior.INSTANT_TEXT,
                            Icons.Default.TextFields,
                            "setting_behavior_instant_text"
                        ),
                        Triple(
                            PostCaptureBehavior.FREEHAND_SKETCH,
                            Icons.Default.Brush,
                            "setting_behavior_freehand_sketch"
                        ),
                        Triple(
                            PostCaptureBehavior.ASK_EVERY_TIME,
                            Icons.Default.TouchApp,
                            "setting_behavior_ask_every_time"
                        )
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        behaviors.forEach { (behavior, icon, tag) ->
                            val isSelected = settings.postCaptureBehavior == behavior
                            BehaviorOptionRow(
                                behavior = behavior,
                                icon = icon,
                                selected = isSelected,
                                testTag = tag,
                                onClick = { onSelectPostCaptureBehavior(behavior) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    SettingSwitchRow(
                        icon = Icons.Default.Keyboard,
                        title = "Auto-Open Keyboard",
                        subtitle = "Focus text input and raise keyboard automatically.",
                        checked = settings.autoShowKeyboardInTextMode,
                        testTag = "setting_auto_keyboard_switch",
                        onCheckedChange = onToggleAutoKeyboard
                    )
                }
            }

            // 2. Text Defaults
            item(key = "section_text_defaults") {
                SectionCard(title = stringResource(R.string.settings_section_text_defaults)) {
                    Text(
                        text = "Badge Style",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TextBgStyle.entries.forEach { style ->
                            val selected = settings.defaultTextBgStyle == style
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectDefaultTextBg(style) },
                                label = { Text(stringResource(style.labelRes())) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ShutterAmber,
                                    selectedLabelColor = Color(0xFF140C00)
                                ),
                                modifier = Modifier.testTag("setting_text_bg_${style.name.lowercase()}")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Font",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TextFontOption.entries.forEach { fontOpt ->
                            val selected = settings.defaultTextFont == fontOpt
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectDefaultTextFont(fontOpt) },
                                label = {
                                    Text(
                                        text = stringResource(fontOpt.labelRes()),
                                        fontFamily = fontOpt.toComposeFontFamily()
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ShutterAmber,
                                    selectedLabelColor = Color(0xFF140C00)
                                ),
                                modifier = Modifier.testTag("setting_text_font_${fontOpt.name.lowercase()}")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Text Size",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${settings.defaultTextSizeSp.roundToInt()} sp",
                            style = MaterialTheme.typography.labelMedium,
                            color = ShutterAmber
                        )
                    }
                    Slider(
                        value = settings.defaultTextSizeSp.coerceIn(14f, 48f),
                        onValueChange = onChangeDefaultTextSize,
                        valueRange = 14f..48f,
                        colors = SliderDefaults.colors(
                            thumbColor = ShutterAmber,
                            activeTrackColor = ShutterAmber
                        ),
                        modifier = Modifier.testTag("setting_text_size_slider")
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Text Color",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    ColorSwatchRow(
                        selectedColorArgb = settings.defaultTextColorArgb,
                        onSelectColor = onSelectDefaultTextColor,
                        tagPrefix = "setting_text_color"
                    )
                }
            }

            // 3. Sketch Defaults
            item(key = "section_sketch_defaults") {
                SectionCard(title = stringResource(R.string.settings_section_sketch_defaults)) {
                    Text(
                        text = "Brush Tool",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BrushType.entries.forEach { brush ->
                            val selected = settings.defaultBrushType == brush
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectDefaultBrushType(brush) },
                                label = { Text(stringResource(brush.labelRes())) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ShutterAmber,
                                    selectedLabelColor = Color(0xFF140C00)
                                ),
                                modifier = Modifier.testTag("setting_brush_type_${brush.name.lowercase()}")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Stroke Width",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${settings.defaultBrushWidthDp.roundToInt()} dp",
                            style = MaterialTheme.typography.labelMedium,
                            color = ShutterAmber
                        )
                    }
                    Slider(
                        value = settings.defaultBrushWidthDp.coerceIn(2f, 22f),
                        onValueChange = onChangeDefaultBrushWidth,
                        valueRange = 2f..22f,
                        colors = SliderDefaults.colors(
                            thumbColor = ShutterAmber,
                            activeTrackColor = ShutterAmber
                        ),
                        modifier = Modifier.testTag("setting_brush_width_slider")
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Ink Color",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    ColorSwatchRow(
                        selectedColorArgb = settings.defaultBrushColorArgb,
                        onSelectColor = onSelectDefaultBrushColor,
                        tagPrefix = "setting_brush_color"
                    )
                }
            }

            // 4. Camera & Export
            item(key = "section_camera_export") {
                SectionCard(title = stringResource(R.string.settings_section_camera_export)) {
                    Text(
                        text = stringResource(R.string.settings_aspect_ratio_label),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CameraAspectRatio.entries.forEach { ratio ->
                            val selected = settings.cameraAspectRatio == ratio
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectCameraAspectRatio(ratio) },
                                label = { Text(stringResource(ratio.labelRes())) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ShutterAmber,
                                    selectedLabelColor = Color(0xFF140C00)
                                ),
                                modifier = Modifier.testTag("setting_aspect_ratio_${ratio.name.lowercase()}")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SettingSwitchRow(
                            icon = Icons.Default.Schedule,
                            title = "Timestamp Stamp",
                            subtitle = "Burn date and time into saved photos.",
                            checked = settings.autoStampTimestamp,
                            testTag = "setting_timestamp_switch",
                            onCheckedChange = onToggleTimestamp
                        )

                        SettingSwitchRow(
                            icon = Icons.Default.GridOn,
                            title = "Composition Grid",
                            subtitle = "Show rule-of-thirds lines in viewfinder.",
                            checked = settings.showCompositionGrid,
                            testTag = "setting_grid_switch",
                            onCheckedChange = onToggleGrid
                        )

                        SettingSwitchRow(
                            icon = Icons.Default.Vibration,
                            title = "Haptic Feedback",
                            subtitle = "Vibrate subtly on shutter and mode changes.",
                            checked = settings.hapticFeedback,
                            testTag = "setting_haptics_switch",
                            onCheckedChange = onToggleHaptics
                        )

                        SettingSwitchRow(
                            icon = Icons.Default.TouchApp,
                            title = "Workflow Hints",
                            subtitle = "Show helper banners in viewfinder and editor.",
                            checked = settings.showWorkflowHints,
                            testTag = "setting_workflow_hints_switch",
                            onCheckedChange = onToggleWorkflowHints
                        )
                    }
                }
            }

            // 5. Reset Button (confirmation-guarded)
            item(key = "section_reset") {
                OutlinedButton(
                    onClick = { showResetDialog = true },
                    modifier = Modifier
                        .widthIn(max = 640.dp)
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("reset_settings_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                ) {
                    Icon(
                        imageVector = Icons.Default.RestartAlt,
                        contentDescription = null,
                        tint = ShutterAmber
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.reset_to_defaults),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            containerColor = ObsidianSurface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            shape = RoundedCornerShape(20.dp),
            title = {
                Text(
                    text = stringResource(R.string.reset_settings_dialog_title),
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.reset_settings_dialog_message),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            dismissButton = {
                TextButton(
                    onClick = { showResetDialog = false },
                    modifier = Modifier.testTag("cancel_reset_settings_button")
                ) {
                    Text(
                        text = stringResource(R.string.cancel_action),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetDialog = false
                        onResetDefaults()
                        uiScope.launch {
                            snackbarHostState.currentSnackbarData?.dismiss()
                            snackbarHostState.showSnackbar(
                                message = restoredMessage,
                                duration = SnackbarDuration.Short
                            )
                        }
                    },
                    modifier = Modifier.testTag("confirm_reset_settings_button")
                ) {
                    Text(
                        text = stringResource(R.string.reset_confirm_action),
                        color = ShutterAmber,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        )
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier
            .widthIn(max = 640.dp)
            .fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.06f))
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(14.dp))
            content()
        }
    }
}

@Composable
private fun BehaviorOptionRow(
    behavior: PostCaptureBehavior,
    icon: ImageVector,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val borderColor = if (selected) ShutterAmber else Color(0xFF2B3142)
    val bgColor = if (selected) Color(0xFF281D12) else ObsidianElevated

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(bgColor)
            .border(width = if (selected) 1.5.dp else 1.dp, color = borderColor, shape = RoundedCornerShape(14.dp))
            .semantics { this.selected = selected }
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (selected) ShutterAmber else Color(0xFF1A1E29)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) Color(0xFF140B00) else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(behavior.titleRes()),
                style = MaterialTheme.typography.titleMedium,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = stringResource(behavior.descriptionRes()),
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        RadioButton(
            selected = selected,
            onClick = onClick,
            colors = RadioButtonDefaults.colors(selectedColor = ShutterAmber)
        )
    }
}

@Composable
private fun SettingSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ObsidianElevated)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = ShutterAmber,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF140C00),
                checkedTrackColor = ShutterAmber
            )
        )
    }
}

@Composable
fun ColorSwatchRow(
    selectedColorArgb: Int,
    onSelectColor: (Int) -> Unit,
    tagPrefix: String
) {
    val selectedColorDesc = stringResource(R.string.selected_color_cd)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AnnotationPalette.forEachIndexed { index, colorArgb ->
            val selected = selectedColorArgb == colorArgb
            val composeColor = Color(colorArgb)
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable { onSelectColor(colorArgb) }
                    .testTag("${tagPrefix}_$index"),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .requiredSize(34.dp)
                        .clip(CircleShape)
                        .background(composeColor)
                        .border(
                            width = if (selected) 2.5.dp else 1.dp,
                            color = if (selected) ShutterAmber else Color.White.copy(alpha = 0.35f),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (selected) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = selectedColorDesc,
                            tint = if (colorArgb == 0xFFFFFFFF.toInt() || colorArgb == 0xFFFFE600.toInt()) {
                                Color.Black
                            } else {
                                Color.White
                            },
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
        }
    }
}
