package me.azraftaohid.snapnote.feature.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import me.azraftaohid.snapnote.R
import me.azraftaohid.snapnote.core.designsystem.CoralAlert
import me.azraftaohid.snapnote.core.designsystem.HairlineBorder
import me.azraftaohid.snapnote.core.designsystem.HairlineDivider
import me.azraftaohid.snapnote.core.designsystem.ObsidianElevated
import me.azraftaohid.snapnote.core.designsystem.ObsidianSurfaceVariant
import me.azraftaohid.snapnote.core.designsystem.OnShutterAmber
import me.azraftaohid.snapnote.core.designsystem.ShutterAmber
import me.azraftaohid.snapnote.core.designsystem.StudioCircleIconButton
import me.azraftaohid.snapnote.core.designsystem.TextPrimaryDark

/**
 * 48dp-accessible top action bar designed to fit without clipping or overflow down to w320dp.
 * Visible actions: Retake (left), Undo | Redo capsule (center), Share + Save + Overflow (right).
 * Save renders as a labelled amber pill from [SAVE_PILL_MIN_WIDTH] up and collapses to a 40dp
 * amber circle below it. Secondary actions (Clear All, Settings) live inside the overflow menu.
 * Horizontally it clears a side (landscape 3-button) navigation bar, so Retake and Overflow never sit
 * beneath it; in portrait that inset is 0, so [SAVE_PILL_MIN_WIDTH] still sees the full screen width.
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
    BoxWithConstraints(
        modifier =
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.statusBars
                        .union(WindowInsets.displayCutout)
                        .union(WindowInsets.navigationBars)
                        .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                ).padding(vertical = 4.dp),
    ) {
        // Measured before the Row's horizontal padding so a 360dp screen (maxWidth == 360dp) shows the label.
        val showSaveLabel = maxWidth >= SAVE_PILL_MIN_WIDTH
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StudioCircleIconButton(
                icon = Icons.Default.CameraAlt,
                contentDescription = stringResource(R.string.retake_photo),
                testTag = "retake_photo_button",
                enabled = !isSaving && !isSharing,
                translucent = true,
                onClick = onRetake,
            )

            UndoRedoCapsule(
                canUndo = canUndo && !isSaving,
                canRedo = canRedo && !isSaving,
                onUndo = onUndo,
                onRedo = onRedo,
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                StudioCircleIconButton(
                    icon = Icons.Default.Share,
                    contentDescription = stringResource(R.string.share_annotated_photo),
                    testTag = "share_snap_button",
                    enabled = !isLoading && !isSaving && !isSharing,
                    onClick = onShare,
                )

                SaveButton(
                    showLabel = showSaveLabel,
                    enabled = !isLoading && !isSaving,
                    isSaving = isSaving,
                    onClick = onSave,
                )

                StudioOverflowMenu(
                    hasAnnotations = hasAnnotations,
                    isSaving = isSaving,
                    onClearAll = onClearAll,
                    onOpenSettings = onOpenSettings,
                )
            }
        }
    }
}

@Composable
private fun UndoRedoCapsule(
    canUndo: Boolean,
    canRedo: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
) {
    val capsule = RoundedCornerShape(50)
    Box(contentAlignment = Alignment.Center) {
        Box(
            modifier =
                Modifier
                    .matchParentSize()
                    .padding(vertical = 4.dp)
                    .clip(capsule)
                    .background(ObsidianSurfaceVariant, capsule)
                    .border(1.dp, HairlineBorder, capsule),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            CapsuleIconButton(
                icon = Icons.AutoMirrored.Filled.Undo,
                contentDescription = stringResource(R.string.undo_action),
                enabled = canUndo,
                testTag = "undo_button",
                onClick = onUndo,
            )
            Box(
                modifier =
                    Modifier
                        .width(1.dp)
                        .height(20.dp)
                        .background(HairlineDivider),
            )
            CapsuleIconButton(
                icon = Icons.AutoMirrored.Filled.Redo,
                contentDescription = stringResource(R.string.redo_action),
                enabled = canRedo,
                testTag = "redo_button",
                onClick = onRedo,
            )
        }
    }
}

@Composable
private fun CapsuleIconButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .size(48.dp)
                .clip(CircleShape)
                .semantics { this.contentDescription = contentDescription }
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) TextPrimaryDark else TextPrimaryDark.copy(alpha = 0.28f),
            modifier = Modifier.size(19.dp),
        )
    }
}

@Composable
private fun SaveButton(
    showLabel: Boolean,
    enabled: Boolean,
    isSaving: Boolean,
    onClick: () -> Unit,
) {
    val saveCd = stringResource(R.string.save_annotated_photo)
    val savingStateText = stringResource(R.string.studio_saving_state)
    val pill = RoundedCornerShape(50)
    val fill = saveCtaFill(enabled)
    Box(
        modifier =
            Modifier
                .heightIn(min = 48.dp)
                .widthIn(min = 48.dp)
                .clip(pill)
                .semantics {
                    contentDescription = saveCd
                    if (isSaving) {
                        stateDescription = savingStateText
                    }
                }.clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .testTag("save_snap_button"),
        contentAlignment = Alignment.Center,
    ) {
        if (showLabel) {
            Row(
                modifier =
                    Modifier
                        // Tag survives the label's clearAndSetSemantics so tests can tell pill from circle.
                        .testTag("save_snap_label")
                        .padding(horizontal = 4.dp)
                        .height(38.dp)
                        .clip(pill)
                        .background(fill, pill)
                        .padding(start = 12.dp, end = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = OnShutterAmber,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(R.string.studio_save_short),
                    style = MaterialTheme.typography.labelLarge,
                    color = OnShutterAmber,
                    maxLines = 1,
                    // The clickable parent already announces "Save & Export"; avoid a second readout.
                    modifier = Modifier.clearAndSetSemantics {},
                )
            }
        } else {
            Box(
                modifier =
                    Modifier
                        .requiredSize(40.dp)
                        .clip(CircleShape)
                        .background(fill, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = OnShutterAmber,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun StudioOverflowMenu(
    hasAnnotations: Boolean,
    isSaving: Boolean,
    onClearAll: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    var overflowExpanded by remember { mutableStateOf(false) }
    val disabledInk = TextPrimaryDark.copy(alpha = 0.38f)
    Box {
        StudioCircleIconButton(
            icon = Icons.Default.MoreVert,
            contentDescription = stringResource(R.string.studio_more_options_cd),
            testTag = "studio_overflow_button",
            enabled = !isSaving,
            onClick = { overflowExpanded = true },
        )

        DropdownMenu(
            expanded = overflowExpanded && !isSaving,
            onDismissRequest = { overflowExpanded = false },
            containerColor = ObsidianElevated,
            border = BorderStroke(1.dp, HairlineBorder),
            modifier = Modifier.testTag("studio_overflow_menu"),
        ) {
            DropdownMenuItem(
                text = {
                    Text(
                        text = stringResource(R.string.clear_annotations),
                        color = if (hasAnnotations) TextPrimaryDark else disabledInk,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.DeleteSweep,
                        contentDescription = null,
                        tint = if (hasAnnotations) CoralAlert else disabledInk,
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
                        color = TextPrimaryDark,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = null,
                        tint = TextPrimaryDark,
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

/** Save CTA fill: dimmed whenever the CTA is inert (draft loading or saving), not only while saving. */
internal fun saveCtaFill(enabled: Boolean): Color = if (enabled) ShutterAmber else ShutterAmber.copy(alpha = 0.6f)

/**
 * Minimum bar width (status-bar/cutout/side nav-bar insets excluded, before the Row's 4dp side padding) at which Save
 * shows its "Save" label; below it Save is a compact amber circle. The full row needs ~336dp at 1.0x and
 * ~346dp at 1.3x font scale, which fits inside the 352dp left after padding on a 360dp phone.
 */
private val SAVE_PILL_MIN_WIDTH = 360.dp
