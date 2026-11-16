package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Vibration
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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.BrushType
import com.example.data.PostCaptureBehavior
import com.example.data.SnapNoteRepository
import com.example.data.SnapNoteSettings
import com.example.data.TextBgStyle
import com.example.data.TextFontOption
import com.example.ui.theme.AnnotationPalette
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ShutterAmber
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repository = SnapNoteRepository.getInstance(applicationContext)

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
    onToggleTimestamp: (Boolean) -> Unit,
    onToggleGrid: (Boolean) -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onToggleWorkflowHints: (Boolean) -> Unit,
    onResetDefaults: () -> Unit
) {
    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .requiredSize(42.dp)
                            .clip(CircleShape)
                            .background(ObsidianSurface, CircleShape)
                            .border(1.dp, ShutterAmber.copy(alpha = 0.7f), CircleShape)
                            .clickable(onClick = onNavigateBack)
                            .testTag("settings_back_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to Camera",
                            tint = Color.White,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    Column {
                        Text(
                            text = stringResource(R.string.settings_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "POST-SHUTTER WORKFLOW & TOOL DEFAULTS",
                            style = MaterialTheme.typography.labelSmall,
                            color = ShutterAmber
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .requiredSize(42.dp)
                        .clip(CircleShape)
                        .background(ObsidianSurface, CircleShape)
                        .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                        .clickable(onClick = onResetDefaults)
                        .testTag("reset_settings_top_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.RestartAlt,
                        contentDescription = "Restore Studio Defaults",
                        tint = ShutterAmber,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 1. Primary Section: Default Behavior After Capture
                item {
                    SectionCard(
                        badge = "01 / IMMEDIATE SHUTTER FLOW",
                        title = "Default Behavior After Capture",
                        subtitle = "Choose which tool launches automatically the instant a photo frame is captured."
                    ) {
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
                                val selected = settings.postCaptureBehavior == behavior
                                BehaviorOptionRow(
                                    behavior = behavior,
                                    icon = icon,
                                    selected = selected,
                                    testTag = tag,
                                    onClick = { onSelectPostCaptureBehavior(behavior) }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        SettingSwitchRow(
                            icon = Icons.Default.Keyboard,
                            title = "Auto-Open Keyboard on Text Capture",
                            subtitle = "Immediately focuses the on-image text input and raises the software keyboard.",
                            checked = settings.autoShowKeyboardInTextMode,
                            testTag = "setting_auto_keyboard_switch",
                            onCheckedChange = onToggleAutoKeyboard
                        )
                    }
                }

                // 2. Default Text Annotation Settings
                item {
                    SectionCard(
                        badge = "02 / DIRECT TEXT OVERLAY",
                        title = "Default Text Typography & Badge",
                        subtitle = "Applied automatically when typing directly onto a captured frame."
                    ) {
                        Text(
                            text = "Background Badge Style",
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
                                    label = { Text(style.label) },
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
                            text = "Default Font Family",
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
                                            text = fontOpt.label,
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
                                text = "Default Text Size",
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
                            value = settings.defaultTextSizeSp,
                            onValueChange = onChangeDefaultTextSize,
                            valueRange = 16f..42f,
                            colors = SliderDefaults.colors(
                                thumbColor = ShutterAmber,
                                activeTrackColor = ShutterAmber
                            ),
                            modifier = Modifier.testTag("setting_text_size_slider")
                        )

                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Default Text Color",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        ColorSwatchRow(
                            selectedColorArgb = settings.defaultTextColorArgb,
                            onSelectColor = onSelectDefaultTextColor,
                            tagPrefix = "setting_text_color"
                        )
                    }
                }

                // 3. Default Freehand Sketch Settings
                item {
                    SectionCard(
                        badge = "03 / FREEHAND SKETCH STUDIO",
                        title = "Default Drawing Brush & Ink",
                        subtitle = "Configure your preferred sketch tool for circling details, arrows, or freehand notes."
                    ) {
                        Text(
                            text = "Default Brush Tool",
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
                                    label = { Text(brush.label) },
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
                                text = "Default Stroke Thickness",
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
                            value = settings.defaultBrushWidthDp,
                            onValueChange = onChangeDefaultBrushWidth,
                            valueRange = 2f..20f,
                            colors = SliderDefaults.colors(
                                thumbColor = ShutterAmber,
                                activeTrackColor = ShutterAmber
                            ),
                            modifier = Modifier.testTag("setting_brush_width_slider")
                        )

                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Default Ink Color",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        ColorSwatchRow(
                            selectedColorArgb = settings.defaultBrushColorArgb,
                            onSelectColor = onSelectDefaultBrushColor,
                            tagPrefix = "setting_brush_color"
                        )
                    }
                }

                // 4. Viewfinder & Export Options
                item {
                    SectionCard(
                        badge = "04 / VIEWFINDER & EXPORT",
                        title = "Camera & Metadata Stamp",
                        subtitle = "Customize composition overlays and automatic date/time stamps on exported images."
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            SettingSwitchRow(
                                icon = Icons.Default.Schedule,
                                title = "Burn-In Technical Timestamp",
                                subtitle = "Adds a subtle date & time stamp in the bottom-right corner on save.",
                                checked = settings.autoStampTimestamp,
                                testTag = "setting_timestamp_switch",
                                onCheckedChange = onToggleTimestamp
                            )

                            SettingSwitchRow(
                                icon = Icons.Default.GridOn,
                                title = "Rule-of-Thirds Viewfinder Grid",
                                subtitle = "Displays architectural framing lines in the live camera preview.",
                                checked = settings.showCompositionGrid,
                                testTag = "setting_grid_switch",
                                onCheckedChange = onToggleGrid
                            )

                            SettingSwitchRow(
                                icon = Icons.Default.Vibration,
                                title = "Tactile Haptic Feedback",
                                subtitle = "Subtle vibration response on shutter release and mode changes.",
                                checked = settings.hapticFeedback,
                                testTag = "setting_haptics_switch",
                                onCheckedChange = onToggleHaptics
                            )

                            SettingSwitchRow(
                                icon = Icons.Default.TouchApp,
                                title = "Show Floating Workflow Hints",
                                subtitle = "Display helper banners on the viewfinder and annotation canvas (off by default).",
                                checked = settings.showWorkflowHints,
                                testTag = "setting_workflow_hints_switch",
                                onCheckedChange = onToggleWorkflowHints
                            )
                        }
                    }
                }

                // 5. Reset Button
                item {
                    OutlinedButton(
                        onClick = onResetDefaults,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("reset_settings_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.RestartAlt,
                            contentDescription = null,
                            tint = ShutterAmber
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Restore Studio Defaults",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
private fun SectionCard(
    badge: String,
    title: String,
    subtitle: String,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = ObsidianSurface)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = badge,
                style = MaterialTheme.typography.labelSmall,
                color = ShutterAmber
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(16.dp))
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
            .clip(RoundedCornerShape(16.dp))
            .background(bgColor)
            .border(width = if (selected) 2.dp else 1.dp, color = borderColor, shape = RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (selected) ShutterAmber else Color(0xFF1A1E29)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) Color(0xFF140B00) else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = behavior.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = behavior.description,
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 13.sp,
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
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontSize = 15.sp,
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AnnotationPalette.forEachIndexed { index, colorArgb ->
            val selected = selectedColorArgb == colorArgb
            val composeColor = Color(colorArgb)
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(composeColor)
                    .border(
                        width = if (selected) 3.dp else 1.dp,
                        color = if (selected) ShutterAmber else Color.White.copy(alpha = 0.35f),
                        shape = CircleShape
                    )
                    .clickable { onSelectColor(colorArgb) }
                    .testTag("${tagPrefix}_$index"),
                contentAlignment = Alignment.Center
            ) {
                if (selected) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Selected color",
                        tint = if (colorArgb == 0xFFFFFFFF.toInt() || colorArgb == 0xFFFFE600.toInt()) {
                            Color.Black
                        } else {
                            Color.White
                        },
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
