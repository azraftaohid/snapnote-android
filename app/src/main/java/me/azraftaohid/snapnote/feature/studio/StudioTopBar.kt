package me.azraftaohid.snapnote.feature.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import me.azraftaohid.snapnote.R
import me.azraftaohid.snapnote.core.designsystem.CoralAlert
import me.azraftaohid.snapnote.core.designsystem.ObsidianElevated
import me.azraftaohid.snapnote.core.designsystem.ObsidianSurface
import me.azraftaohid.snapnote.core.designsystem.ShutterAmber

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
                .windowInsetsPadding(
                    WindowInsets.statusBars
                        .union(WindowInsets.displayCutout)
                        .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                ).padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StudioTopIconButton(
            icon = Icons.Default.CameraAlt,
            contentDescription = stringResource(R.string.retake_photo),
            enabled = !isSaving && !isSharing,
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
