package me.azraftaohid.snapnote.feature.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.azraftaohid.snapnote.R
import me.azraftaohid.snapnote.core.designsystem.ColorSwatchRow
import me.azraftaohid.snapnote.core.designsystem.CoralAlert
import me.azraftaohid.snapnote.core.designsystem.ObsidianElevated
import me.azraftaohid.snapnote.core.designsystem.ObsidianSurface
import me.azraftaohid.snapnote.core.designsystem.ShutterAmber
import me.azraftaohid.snapnote.core.designsystem.StudioCyan
import me.azraftaohid.snapnote.core.designsystem.labelRes
import me.azraftaohid.snapnote.core.designsystem.toComposeFontFamily
import me.azraftaohid.snapnote.core.model.ActiveAnnotationTool
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.TextBgStyle
import me.azraftaohid.snapnote.core.model.TextFontOption
import me.azraftaohid.snapnote.core.model.TextOverlayItem
import me.azraftaohid.snapnote.core.rendering.AnnotationRenderSpec
import me.azraftaohid.snapnote.core.rendering.FontProvider
import kotlin.math.roundToInt

/**
 * 48dp-accessible top action bar designed to fit without clipping or overflow down to w320dp.
 * Visible actions: Retake (left) + Undo, Redo, Share, Save, Overflow (right).
 * Secondary actions (Clear All, Settings) live inside the overflow menu.
 */
@Composable
internal fun StudioTopBar(
    canUndo: Boolean,
    canRedo: Boolean,
    hasAnnotations: Boolean,
    isLoading: Boolean,
    isSaving: Boolean,
    isSharing: Boolean,
    onRetake: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onShare: () -> Unit,
    onSave: () -> Unit,
    onClearAll: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    var overflowExpanded by remember { mutableStateOf(false) }

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StudioTopIconButton(
            icon = Icons.Default.CameraAlt,
            contentDescription = stringResource(R.string.retake_photo),
            enabled = !isSaving,
            highlightBorder = true,
            testTag = "retake_photo_button",
            onClick = onRetake,
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(0.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StudioTopIconButton(
                icon = Icons.AutoMirrored.Filled.Undo,
                contentDescription = stringResource(R.string.undo_action),
                enabled = canUndo && !isSaving,
                testTag = "undo_button",
                onClick = onUndo,
            )
            StudioTopIconButton(
                icon = Icons.AutoMirrored.Filled.Redo,
                contentDescription = stringResource(R.string.redo_action),
                enabled = canRedo && !isSaving,
                testTag = "redo_button",
                onClick = onRedo,
            )
            StudioTopIconButton(
                icon = Icons.Default.Share,
                contentDescription = stringResource(R.string.share_annotated_photo),
                enabled = !isLoading && !isSaving && !isSharing,
                testTag = "share_snap_button",
                onClick = onShare,
            )

            val saveCd = stringResource(R.string.save_annotated_photo)
            val savingStateText = stringResource(R.string.studio_saving_state)
            Box(
                modifier =
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .semantics {
                            contentDescription = saveCd
                            if (isSaving) {
                                stateDescription = savingStateText
                            }
                        }.clickable(
                            enabled = !isLoading && !isSaving,
                            role = Role.Button,
                            onClick = onSave,
                        ).testTag("save_snap_button"),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier =
                        Modifier
                            .requiredSize(40.dp)
                            .clip(CircleShape)
                            .background(
                                color = if (isSaving) ShutterAmber.copy(alpha = 0.6f) else ShutterAmber,
                                shape = CircleShape,
                            ).border(width = 1.dp, color = ShutterAmber, shape = CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = null,
                        tint = Color(0xFF140B00),
                        modifier = Modifier.size(19.dp),
                    )
                }
            }

            Box {
                StudioTopIconButton(
                    icon = Icons.Default.MoreVert,
                    contentDescription = stringResource(R.string.studio_more_options_cd),
                    enabled = !isSaving,
                    testTag = "studio_overflow_button",
                    onClick = { overflowExpanded = true },
                )

                DropdownMenu(
                    expanded = overflowExpanded && !isSaving,
                    onDismissRequest = { overflowExpanded = false },
                    containerColor = ObsidianElevated,
                    modifier = Modifier.testTag("studio_overflow_menu"),
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(R.string.clear_annotations),
                                color = if (hasAnnotations) Color.White else Color.White.copy(alpha = 0.38f),
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.DeleteSweep,
                                contentDescription = null,
                                tint = if (hasAnnotations) CoralAlert else Color.White.copy(alpha = 0.38f),
                            )
                        },
                        enabled = hasAnnotations && !isSaving,
                        onClick = {
                            overflowExpanded = false
                            onClearAll()
                        },
                        modifier =
                            Modifier
                                .heightIn(min = 48.dp)
                                .testTag("clear_annotations_button"),
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(R.string.settings_title),
                                color = Color.White,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = null,
                                tint = Color.White,
                            )
                        },
                        enabled = !isSaving,
                        onClick = {
                            overflowExpanded = false
                            onOpenSettings()
                        },
                        modifier =
                            Modifier
                                .heightIn(min = 48.dp)
                                .testTag("editor_settings_button"),
                    )
                }
            }
        }
    }
}

@Composable
private fun StudioTopIconButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    testTag: String,
    highlightBorder: Boolean = false,
    onClick: () -> Unit,
) {
    val borderColor =
        when {
            highlightBorder && enabled -> ShutterAmber.copy(alpha = 0.7f)
            enabled -> Color.White.copy(alpha = 0.22f)
            else -> Color.White.copy(alpha = 0.08f)
        }
    Box(
        modifier =
            Modifier
                .size(48.dp)
                .clip(CircleShape)
                .semantics { this.contentDescription = contentDescription }
                .clickable(
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                ).testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier
                    .requiredSize(40.dp)
                    .clip(CircleShape)
                    .background(ObsidianSurface, CircleShape)
                    .border(width = 1.dp, color = borderColor, shape = CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) Color.White else Color.White.copy(alpha = 0.28f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
internal fun DirectOnImageTextField(
    item: TextOverlayItem,
    scaleRatio: Float,
    fontScale: Float,
    fontProvider: FontProvider,
    focusRequester: FocusRequester,
    onValueChange: (String) -> Unit,
    onDone: () -> Unit,
) {
    val fontFamily = remember(fontProvider, item.fontOption) { fontProvider.toComposeFontFamily(item.fontOption) }
    val textColor = Color(AnnotationRenderSpec.textColorArgb(item.bgStyle, item.colorArgb))
    val containerBg = Color(AnnotationRenderSpec.textContainerColorArgb(item.bgStyle, item.colorArgb, isEditing = true))
    val radiusDp = (AnnotationRenderSpec.textCornerRadiusDp(item.bgStyle) * scaleRatio).dp
    val borderShape = RoundedCornerShape(radiusDp)
    val scaledFontSp = ((item.fontSizeSp * scaleRatio) / fontScale.coerceAtLeast(0.5f)).coerceAtLeast(11f)
    val padHDp = (AnnotationRenderSpec.TEXT_PAD_H_DP * scaleRatio).dp
    val padVDp = (AnnotationRenderSpec.TEXT_PAD_V_DP * scaleRatio).dp

    Box(
        modifier =
            Modifier
                .shadow(8.dp, borderShape)
                .clip(borderShape)
                .background(containerBg)
                .border(
                    width = 1.5.dp,
                    color = ShutterAmber,
                    shape = borderShape,
                ).padding(horizontal = padHDp, vertical = padVDp),
    ) {
        BasicTextField(
            value = item.text,
            onValueChange = onValueChange,
            textStyle =
                TextStyle(
                    fontFamily = fontFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = scaledFontSp.sp,
                    color = textColor,
                    textAlign = TextAlign.Center,
                    shadow =
                        if (item.bgStyle == TextBgStyle.OUTLINE_SHADOW) {
                            Shadow(
                                color = Color(AnnotationRenderSpec.OUTLINE_SHADOW_COLOR_ARGB),
                                offset =
                                    Offset(
                                        AnnotationRenderSpec.OUTLINE_SHADOW_DX_DP * scaleRatio,
                                        AnnotationRenderSpec.OUTLINE_SHADOW_DY_DP * scaleRatio,
                                    ),
                                blurRadius = (scaledFontSp * AnnotationRenderSpec.OUTLINE_SHADOW_RADIUS_FACTOR),
                            )
                        } else {
                            null
                        },
                ),
            cursorBrush = SolidColor(ShutterAmber),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
            decorationBox = { innerTextField ->
                Box(contentAlignment = Alignment.Center) {
                    if (item.text.isEmpty()) {
                        Text(
                            text = stringResource(R.string.placeholder_type_on_photo),
                            style =
                                TextStyle(
                                    fontFamily = fontFamily,
                                    fontWeight = FontWeight.Normal,
                                    fontSize = (scaledFontSp * 0.85f).coerceAtLeast(11f).sp,
                                    color = textColor.copy(alpha = 0.55f),
                                    textAlign = TextAlign.Center,
                                ),
                        )
                    }
                    innerTextField()
                }
            },
            modifier =
                Modifier
                    .focusRequester(focusRequester)
                    .testTag("on_image_text_input"),
        )
    }
}

@Composable
internal fun StudioBottomToolDock(
    uiState: StudioUiState,
    fontProvider: FontProvider,
    onSelectTool: (ActiveAnnotationTool) -> Unit,
    onAddNewText: () -> Unit,
    onSelectTextColor: (Int) -> Unit,
    onSelectTextBgStyle: (TextBgStyle) -> Unit,
    onSelectTextFont: (TextFontOption) -> Unit,
    onChangeTextSize: (Float) -> Unit,
    onTextSizeChangeFinished: () -> Unit,
    onSelectBrushType: (BrushType) -> Unit,
    onSelectBrushColor: (Int) -> Unit,
    onChangeBrushWidth: (Float) -> Unit,
) {
    val bottomInsets =
        WindowInsets.navigationBars
            .union(WindowInsets.ime)
            .union(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))

    Surface(
        color = ObsidianSurface,
        tonalElevation = 8.dp,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier =
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(bottomInsets),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when (uiState.activeTool) {
                ActiveAnnotationTool.TEXT -> {
                    TextToolControlPanel(
                        uiState = uiState,
                        fontProvider = fontProvider,
                        onAddNewText = onAddNewText,
                        onSelectTextColor = onSelectTextColor,
                        onSelectTextBgStyle = onSelectTextBgStyle,
                        onSelectTextFont = onSelectTextFont,
                        onChangeTextSize = onChangeTextSize,
                        onTextSizeChangeFinished = onTextSizeChangeFinished,
                    )
                }

                ActiveAnnotationTool.SKETCH -> {
                    SketchToolControlPanel(
                        uiState = uiState,
                        onSelectBrushType = onSelectBrushType,
                        onSelectBrushColor = onSelectBrushColor,
                        onChangeBrushWidth = onChangeBrushWidth,
                    )
                }

                ActiveAnnotationTool.NONE -> Unit
            }

            if (uiState.activeTool != ActiveAnnotationTool.NONE) {
                Spacer(modifier = Modifier.height(8.dp))
            }

            StudioModeTabBar(
                activeTool = uiState.activeTool,
                isSaving = uiState.isSaving,
                compact = false,
                onSelectTool = onSelectTool,
            )
        }
    }
}

@Composable
internal fun StudioSideToolDock(
    uiState: StudioUiState,
    fontProvider: FontProvider,
    onSelectTool: (ActiveAnnotationTool) -> Unit,
    onAddNewText: () -> Unit,
    onSelectTextColor: (Int) -> Unit,
    onSelectTextBgStyle: (TextBgStyle) -> Unit,
    onSelectTextFont: (TextFontOption) -> Unit,
    onChangeTextSize: (Float) -> Unit,
    onTextSizeChangeFinished: () -> Unit,
    onSelectBrushType: (BrushType) -> Unit,
    onSelectBrushColor: (Int) -> Unit,
    onChangeBrushWidth: (Float) -> Unit,
) {
    val sideInsets =
        WindowInsets.navigationBars
            .only(WindowInsetsSides.Bottom + WindowInsetsSides.End)
            .union(WindowInsets.ime.only(WindowInsetsSides.Bottom))
            .union(WindowInsets.displayCutout.only(WindowInsetsSides.End + WindowInsetsSides.Bottom))

    Surface(
        color = ObsidianSurface,
        tonalElevation = 8.dp,
        shape = RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp),
        modifier =
            Modifier
                .width(248.dp)
                .fillMaxHeight()
                .windowInsetsPadding(sideInsets),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StudioModeTabBar(
                activeTool = uiState.activeTool,
                isSaving = uiState.isSaving,
                compact = true,
                onSelectTool = onSelectTool,
            )

            when (uiState.activeTool) {
                ActiveAnnotationTool.TEXT -> {
                    TextToolControlPanel(
                        uiState = uiState,
                        fontProvider = fontProvider,
                        compactSidePanel = true,
                        onAddNewText = onAddNewText,
                        onSelectTextColor = onSelectTextColor,
                        onSelectTextBgStyle = onSelectTextBgStyle,
                        onSelectTextFont = onSelectTextFont,
                        onChangeTextSize = onChangeTextSize,
                        onTextSizeChangeFinished = onTextSizeChangeFinished,
                    )
                }

                ActiveAnnotationTool.SKETCH -> {
                    SketchToolControlPanel(
                        uiState = uiState,
                        compactSidePanel = true,
                        onSelectBrushType = onSelectBrushType,
                        onSelectBrushColor = onSelectBrushColor,
                        onChangeBrushWidth = onChangeBrushWidth,
                    )
                }

                ActiveAnnotationTool.NONE -> Unit
            }
        }
    }
}

@Composable
private fun StudioModeTabBar(
    activeTool: ActiveAnnotationTool,
    isSaving: Boolean,
    compact: Boolean,
    onSelectTool: (ActiveAnnotationTool) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(ObsidianElevated)
                .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val isTextActive = activeTool == ActiveAnnotationTool.TEXT
        val isSketchActive = activeTool == ActiveAnnotationTool.SKETCH

        Box(
            modifier =
                Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isTextActive) ShutterAmber else Color.Transparent)
                    .clickable(
                        enabled = !isSaving,
                        role = Role.Tab,
                        onClick = { onSelectTool(ActiveAnnotationTool.TEXT) },
                    ).testTag("mode_tab_text"),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp),
                modifier = Modifier.padding(horizontal = if (compact) 6.dp else 8.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.TextFields,
                    contentDescription = null,
                    tint = if (isTextActive) Color(0xFF140B00) else Color.White,
                    modifier = Modifier.size(if (compact) 16.dp else 20.dp),
                )
                Text(
                    text = stringResource(R.string.studio_mode_direct_text),
                    style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelLarge,
                    color = if (isTextActive) Color(0xFF140B00) else Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Box(
            modifier =
                Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isSketchActive) StudioCyan else Color.Transparent)
                    .clickable(
                        enabled = !isSaving,
                        role = Role.Tab,
                        onClick = { onSelectTool(ActiveAnnotationTool.SKETCH) },
                    ).testTag("mode_tab_sketch"),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp),
                modifier = Modifier.padding(horizontal = if (compact) 6.dp else 8.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Brush,
                    contentDescription = null,
                    tint = if (isSketchActive) Color(0xFF001E2C) else Color.White,
                    modifier = Modifier.size(if (compact) 16.dp else 20.dp),
                )
                Text(
                    text = stringResource(R.string.studio_mode_freehand_sketch),
                    style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelLarge,
                    color = if (isSketchActive) Color(0xFF001E2C) else Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun TextToolControlPanel(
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
private fun SketchToolControlPanel(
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

@Composable
internal fun StudioDiscardDialog(
    onKeepEditing: () -> Unit,
    onConfirmDiscard: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onKeepEditing,
        containerColor = ObsidianElevated,
        titleContentColor = Color.White,
        textContentColor = Color.White.copy(alpha = 0.8f),
        modifier = Modifier.testTag("discard_changes_dialog"),
        title = { Text(text = stringResource(R.string.studio_discard_dialog_title)) },
        text = { Text(text = stringResource(R.string.studio_discard_dialog_message)) },
        dismissButton = {
            TextButton(
                onClick = onKeepEditing,
                modifier =
                    Modifier
                        .heightIn(min = 48.dp)
                        .testTag("keep_editing_button"),
            ) {
                Text(
                    text = stringResource(R.string.studio_keep_editing_action),
                    color = Color.White,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirmDiscard,
                modifier =
                    Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_discard_button"),
            ) {
                Text(
                    text = stringResource(R.string.studio_discard_confirm_action),
                    color = CoralAlert,
                    fontWeight = FontWeight.Bold,
                )
            }
        },
    )
}
