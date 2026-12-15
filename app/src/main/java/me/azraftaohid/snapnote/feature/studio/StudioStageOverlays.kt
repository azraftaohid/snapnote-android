package me.azraftaohid.snapnote.feature.studio

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.azraftaohid.snapnote.R
import me.azraftaohid.snapnote.core.designsystem.CoralAlert
import me.azraftaohid.snapnote.core.designsystem.HairlineBorder
import me.azraftaohid.snapnote.core.designsystem.MintSuccess
import me.azraftaohid.snapnote.core.designsystem.ObsidianElevated
import me.azraftaohid.snapnote.core.designsystem.ShutterAmber
import me.azraftaohid.snapnote.core.designsystem.StudioCyan
import me.azraftaohid.snapnote.core.designsystem.SurfaceScrim
import me.azraftaohid.snapnote.core.designsystem.TextPrimaryDark
import me.azraftaohid.snapnote.core.designsystem.TextSecondaryDark
import me.azraftaohid.snapnote.core.designsystem.labelRes
import me.azraftaohid.snapnote.core.model.ActiveAnnotationTool

@Composable
internal fun BoxScope.StudioDragToTrashZone(
    visible: Boolean,
    isDraggingOverTrash: Boolean,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(140)),
        exit = fadeOut(tween(140)),
        modifier =
            Modifier
                .align(Alignment.TopCenter)
                .padding(top = 12.dp),
    ) {
        val trashScale by animateFloatAsState(
            targetValue = if (isDraggingOverTrash) 1.15f else 1f,
            animationSpec = tween(140),
            label = "trash_zone_scale",
        )
        Surface(
            shape = RoundedCornerShape(50),
            color = if (isDraggingOverTrash) CoralAlert else SurfaceScrim,
            border =
                BorderStroke(
                    width = 1.dp,
                    color = if (isDraggingOverTrash) TextPrimaryDark else CoralAlert.copy(alpha = 0.6f),
                ),
            modifier =
                Modifier
                    .graphicsLayer(scaleX = trashScale, scaleY = trashScale)
                    .testTag("drag_to_trash_zone"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = stringResource(R.string.studio_drop_to_delete_cd),
                    tint = if (isDraggingOverTrash) TextPrimaryDark else CoralAlert,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text =
                        stringResource(
                            if (isDraggingOverTrash) {
                                R.string.studio_release_to_delete
                            } else {
                                R.string.studio_drag_here_to_delete
                            },
                        ),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimaryDark,
                )
            }
        }
    }
}

@Composable
internal fun BoxScope.StudioWorkflowHintPill(uiState: StudioUiState) {
    Surface(
        shape = RoundedCornerShape(50),
        color = SurfaceScrim,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier =
            Modifier
                .align(Alignment.TopCenter)
                .padding(top = 12.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector =
                    when {
                        uiState.activeEditingTextId != null -> Icons.Default.Keyboard
                        uiState.activeTool == ActiveAnnotationTool.TEXT -> Icons.Default.TextFields
                        uiState.activeTool == ActiveAnnotationTool.SKETCH -> Icons.Default.Brush
                        else -> Icons.Default.Check
                    },
                contentDescription = null,
                tint = if (uiState.activeTool == ActiveAnnotationTool.TEXT) ShutterAmber else StudioCyan,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text =
                    when {
                        uiState.activeEditingTextId != null -> stringResource(R.string.studio_hint_typing)
                        uiState.activeTool == ActiveAnnotationTool.TEXT ->
                            stringResource(R.string.studio_hint_text_mode)
                        uiState.activeTool == ActiveAnnotationTool.SKETCH ->
                            stringResource(
                                R.string.studio_hint_sketch_mode_format,
                                stringResource(uiState.brushType.labelRes()),
                            )
                        else -> stringResource(R.string.studio_hint_choose_tool)
                    },
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondaryDark,
            )
        }
    }
}

@Composable
internal fun BoxScope.StudioSavedBanner(
    visible: Boolean,
    saveConfirmation: StudioSaveConfirmation,
    onDismiss: () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier =
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = ObsidianElevated,
            border = BorderStroke(1.dp, HairlineBorder),
            modifier =
                Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onDismiss)
                    .testTag("saved_confirmation_banner"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = MintSuccess,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text =
                        stringResource(
                            when (saveConfirmation) {
                                StudioSaveConfirmation.SAVED_TO_GALLERY ->
                                    R.string.studio_saved_to_gallery_confirmation
                                StudioSaveConfirmation.SAVED_IN_APP_ONLY ->
                                    R.string.studio_saved_in_app_only_confirmation
                            },
                        ),
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimaryDark,
                )
            }
        }
    }
}
