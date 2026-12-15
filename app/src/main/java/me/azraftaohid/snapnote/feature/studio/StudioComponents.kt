package me.azraftaohid.snapnote.feature.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.azraftaohid.snapnote.R
import me.azraftaohid.snapnote.core.designsystem.CoralAlert
import me.azraftaohid.snapnote.core.designsystem.HairlineBorder
import me.azraftaohid.snapnote.core.designsystem.ObsidianElevated
import me.azraftaohid.snapnote.core.designsystem.ObsidianSurface
import me.azraftaohid.snapnote.core.designsystem.OnShutterAmber
import me.azraftaohid.snapnote.core.designsystem.OnStudioCyan
import me.azraftaohid.snapnote.core.designsystem.ShutterAmber
import me.azraftaohid.snapnote.core.designsystem.SnapNoteDialogModifier
import me.azraftaohid.snapnote.core.designsystem.SnapNoteDialogShape
import me.azraftaohid.snapnote.core.designsystem.StudioCyan
import me.azraftaohid.snapnote.core.designsystem.StudioSegment
import me.azraftaohid.snapnote.core.designsystem.StudioSegmentedControl
import me.azraftaohid.snapnote.core.designsystem.TextPrimaryDark
import me.azraftaohid.snapnote.core.designsystem.toComposeFontFamily
import me.azraftaohid.snapnote.core.model.ActiveAnnotationTool
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.TextBgStyle
import me.azraftaohid.snapnote.core.model.TextFontOption
import me.azraftaohid.snapnote.core.model.TextOverlayItem
import me.azraftaohid.snapnote.core.rendering.AnnotationRenderSpec
import me.azraftaohid.snapnote.core.rendering.FontProvider

@Composable
internal fun DirectOnImageTextField(
    item: TextOverlayItem,
    scaleFactor: Float,
    fontProvider: FontProvider,
    focusRequester: FocusRequester,
    onValueChange: (String) -> Unit,
    onDone: () -> Unit,
) {
    val density = LocalDensity.current
    val scaleRatio = scaleFactor / density.density.coerceAtLeast(0.5f)
    val fontFamily = remember(fontProvider, item.fontOption) { fontProvider.toComposeFontFamily(item.fontOption) }
    val textColor = Color(AnnotationRenderSpec.textColorArgb(item.bgStyle, item.colorArgb))
    val containerBg = Color(AnnotationRenderSpec.textContainerColorArgb(item.bgStyle, item.colorArgb, isEditing = true))
    val radiusDp = (AnnotationRenderSpec.textCornerRadiusDp(item.bgStyle) * scaleRatio).dp
    val borderShape = RoundedCornerShape(radiusDp)
    val textSizePx = (item.fontSizeSp * scaleFactor).coerceAtLeast(1f)
    val scaledFontSp = with(density) { textSizePx.toSp() }
    val placeholderFontSp = with(density) { (textSizePx * 0.85f).coerceAtLeast(1f).toSp() }
    val padHDp = (AnnotationRenderSpec.TEXT_PAD_H_DP * scaleRatio).dp
    val padVDp = (AnnotationRenderSpec.TEXT_PAD_V_DP * scaleRatio).dp
    var textFieldValueState by
        remember(item.id) {
            mutableStateOf(
                TextFieldValue(
                    text = item.text,
                    selection = TextRange(item.text.length),
                ),
            )
        }
    val textFieldValue =
        if (textFieldValueState.text == item.text) {
            textFieldValueState
        } else {
            TextFieldValue(
                text = item.text,
                selection = TextRange(item.text.length),
            )
        }
    LaunchedEffect(item.id, item.text) {
        if (textFieldValueState.text != item.text) {
            textFieldValueState =
                TextFieldValue(
                    text = item.text,
                    selection = TextRange(item.text.length),
                )
        }
    }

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
            value = textFieldValue,
            onValueChange = { newValue ->
                val textChanged = newValue.text != textFieldValue.text
                textFieldValueState = newValue
                if (textChanged) {
                    onValueChange(newValue.text)
                }
            },
            textStyle =
                TextStyle(
                    fontFamily = fontFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = scaledFontSp,
                    color = textColor,
                    textAlign = TextAlign.Center,
                    shadow =
                        if (item.bgStyle == TextBgStyle.OUTLINE_SHADOW) {
                            Shadow(
                                color = Color(AnnotationRenderSpec.OUTLINE_SHADOW_COLOR_ARGB),
                                offset =
                                    Offset(
                                        AnnotationRenderSpec.OUTLINE_SHADOW_DX_DP * scaleFactor,
                                        AnnotationRenderSpec.OUTLINE_SHADOW_DY_DP * scaleFactor,
                                    ),
                                blurRadius = textSizePx * AnnotationRenderSpec.OUTLINE_SHADOW_RADIUS_FACTOR,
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
                                    fontSize = placeholderFontSp,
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
    onSelectBrushType: (BrushType) -> Unit,
    onSelectBrushColor: (Int) -> Unit,
) {
    // IME padding lifts the whole dock above the keyboard; nav-bar and cutout padding live inside the
    // surface so the dock fill extends behind the navigation bar with no background strip underneath.
    // The outer IME padding is consumed first, so the inner nav-bar padding never double-counts it.
    val contentInsets =
        WindowInsets.navigationBars
            .union(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))

    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(topStart = BottomDockCornerRadius, topEnd = BottomDockCornerRadius),
        modifier =
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.ime)
                .topHairline(color = HairlineBorder, cornerRadius = BottomDockCornerRadius),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(contentInsets)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            StudioActiveToolPanel(
                uiState = uiState,
                fontProvider = fontProvider,
                onAddNewText = onAddNewText,
                onSelectTextColor = onSelectTextColor,
                onSelectTextBgStyle = onSelectTextBgStyle,
                onSelectTextFont = onSelectTextFont,
                onSelectBrushType = onSelectBrushType,
                onSelectBrushColor = onSelectBrushColor,
            )

            if (uiState.activeTool != ActiveAnnotationTool.NONE) {
                Spacer(modifier = Modifier.height(4.dp))
            }

            StudioModeTabs(
                activeTool = uiState.activeTool,
                isSaving = uiState.isSaving,
                modifier =
                    Modifier
                        .widthIn(max = 260.dp)
                        .fillMaxWidth(),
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
    onSelectBrushType: (BrushType) -> Unit,
    onSelectBrushColor: (Int) -> Unit,
) {
    val sideInsets =
        WindowInsets.navigationBars
            .only(WindowInsetsSides.Bottom + WindowInsetsSides.End)
            .union(WindowInsets.ime.only(WindowInsetsSides.Bottom))
            .union(WindowInsets.displayCutout.only(WindowInsetsSides.End + WindowInsetsSides.Bottom))

    // Insets are applied inside the surface and on top of the 248dp content width, so a landscape
    // nav bar or cutout widens the dock (fill extends behind it) instead of shrinking the controls.
    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp),
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = Modifier.fillMaxHeight(),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxHeight()
                    .windowInsetsPadding(sideInsets)
                    .width(SideDockContentWidth)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StudioModeTabs(
                activeTool = uiState.activeTool,
                isSaving = uiState.isSaving,
                modifier = Modifier.fillMaxWidth(),
                onSelectTool = onSelectTool,
            )

            StudioActiveToolPanel(
                uiState = uiState,
                fontProvider = fontProvider,
                onAddNewText = onAddNewText,
                onSelectTextColor = onSelectTextColor,
                onSelectTextBgStyle = onSelectTextBgStyle,
                onSelectTextFont = onSelectTextFont,
                onSelectBrushType = onSelectBrushType,
                onSelectBrushColor = onSelectBrushColor,
            )
        }
    }
}

@Composable
private fun StudioActiveToolPanel(
    uiState: StudioUiState,
    fontProvider: FontProvider,
    onAddNewText: () -> Unit,
    onSelectTextColor: (Int) -> Unit,
    onSelectTextBgStyle: (TextBgStyle) -> Unit,
    onSelectTextFont: (TextFontOption) -> Unit,
    onSelectBrushType: (BrushType) -> Unit,
    onSelectBrushColor: (Int) -> Unit,
) {
    when (uiState.activeTool) {
        ActiveAnnotationTool.TEXT ->
            TextToolControlPanel(
                uiState = uiState,
                fontProvider = fontProvider,
                onAddNewText = onAddNewText,
                onSelectTextColor = onSelectTextColor,
                onSelectTextBgStyle = onSelectTextBgStyle,
                onSelectTextFont = onSelectTextFont,
            )

        ActiveAnnotationTool.SKETCH ->
            SketchToolControlPanel(
                uiState = uiState,
                onSelectBrushType = onSelectBrushType,
                onSelectBrushColor = onSelectBrushColor,
            )

        ActiveAnnotationTool.NONE -> Unit
    }
}

/**
 * Compact `Text | Sketch` tabs on the shared [StudioSegmentedControl]: Text activates in
 * ShutterAmber, Sketch in StudioCyan.
 */
@Composable
private fun StudioModeTabs(
    activeTool: ActiveAnnotationTool,
    isSaving: Boolean,
    onSelectTool: (ActiveAnnotationTool) -> Unit,
    modifier: Modifier = Modifier,
) {
    val textLabel = stringResource(R.string.studio_mode_text_short)
    val sketchLabel = stringResource(R.string.studio_mode_sketch_short)
    val segments =
        remember(textLabel, sketchLabel) {
            listOf(
                StudioSegment(ActiveAnnotationTool.TEXT, textLabel, Icons.Default.TextFields, testTag = "mode_tab_text"),
                StudioSegment(ActiveAnnotationTool.SKETCH, sketchLabel, Icons.Default.Brush, testTag = "mode_tab_sketch"),
            )
        }
    val sketchActive = activeTool == ActiveAnnotationTool.SKETCH
    StudioSegmentedControl(
        segments = segments,
        selected = activeTool,
        onSelect = onSelectTool,
        modifier = modifier,
        enabled = !isSaving,
        role = Role.Tab,
        activeContainerColor = if (sketchActive) StudioCyan else ShutterAmber,
        activeContentColor = if (sketchActive) OnStudioCyan else OnShutterAmber,
        // 14.dp leaves "Sketch" only ~55dp in the 248dp side dock and ellipsizes it at 1.3x font scale.
        segmentHorizontalPadding = ModeTabSegmentHorizontalPadding,
    )
}

private val ModeTabSegmentHorizontalPadding = 8.dp

/** Strokes only the top edge (following the rounded top corners) of a top-rounded surface. */
private fun Modifier.topHairline(
    color: Color,
    cornerRadius: Dp,
    strokeWidth: Dp = 1.dp,
): Modifier =
    drawWithContent {
        drawContent()
        val stroke = strokeWidth.toPx()
        val half = stroke / 2f
        val radius = cornerRadius.toPx().coerceAtMost(size.width / 2f)
        val path =
            Path().apply {
                moveTo(half, radius)
                arcTo(Rect(half, half, radius * 2f - half, radius * 2f - half), 180f, 90f, false)
                lineTo(size.width - radius, half)
                arcTo(Rect(size.width - radius * 2f + half, half, size.width - half, radius * 2f - half), 270f, 90f, false)
            }
        drawPath(path, color, style = Stroke(width = stroke))
    }

private val BottomDockCornerRadius = 24.dp
private val SideDockContentWidth = 248.dp

@Composable
internal fun StudioDiscardDialog(
    onKeepEditing: () -> Unit,
    onConfirmDiscard: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onKeepEditing,
        containerColor = ObsidianElevated,
        shape = SnapNoteDialogShape,
        titleContentColor = TextPrimaryDark,
        textContentColor = TextPrimaryDark.copy(alpha = 0.8f),
        modifier = SnapNoteDialogModifier.testTag("discard_changes_dialog"),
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
                    color = TextPrimaryDark,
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
