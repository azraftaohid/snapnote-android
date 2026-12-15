package me.azraftaohid.snapnote.feature.camera

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.azraftaohid.snapnote.R
import me.azraftaohid.snapnote.core.designsystem.HairlineBorder
import me.azraftaohid.snapnote.core.designsystem.ObsidianSurfaceVariant
import me.azraftaohid.snapnote.core.designsystem.OnShutterAmber
import me.azraftaohid.snapnote.core.designsystem.OnStudioCyan
import me.azraftaohid.snapnote.core.designsystem.ShutterAmber
import me.azraftaohid.snapnote.core.designsystem.StudioCyan
import me.azraftaohid.snapnote.core.designsystem.SurfaceScrim
import me.azraftaohid.snapnote.core.designsystem.TextPrimaryDark
import me.azraftaohid.snapnote.core.designsystem.TextSecondaryDark
import me.azraftaohid.snapnote.core.model.PostCaptureBehavior
import java.util.Locale
import kotlin.math.abs

@Composable
internal fun ZoomTogglePill(
    zoomOptions: List<Float>,
    currentZoom: Float,
    enabled: Boolean,
    onSelectZoom: (Float) -> Unit,
    modifier: Modifier = Modifier,
    contentRotationDegrees: Float = 0f,
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = SurfaceScrim,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = modifier.testTag("zoom_toggle_pill"),
    ) {
        Row(
            modifier =
                Modifier
                    .padding(horizontal = 4.dp)
                    .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            zoomOptions.forEach { zoomVal ->
                val isSelected = abs(currentZoom - zoomVal) < 0.1f
                val label = stringResource(R.string.camera_zoom_label_format, zoomVal)
                val zoomCd = stringResource(R.string.camera_zoom_cd_format, zoomVal)
                val tagSuffix = String.format(Locale.US, "%.1fx", zoomVal).replace(".", "_")
                Box(
                    modifier =
                        Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(50))
                            .semantics { contentDescription = zoomCd }
                            .selectable(
                                selected = isSelected,
                                enabled = enabled,
                                role = Role.RadioButton,
                                onClick = { onSelectZoom(zoomVal) },
                            ).testTag("zoom_option_$tagSuffix"),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier =
                            Modifier
                                .widthIn(min = 44.dp)
                                .height(34.dp)
                                .clip(RoundedCornerShape(50))
                                .background(if (isSelected) ObsidianSurfaceVariant else Color.Transparent)
                                .then(
                                    if (isSelected) {
                                        Modifier.border(1.dp, HairlineBorder, RoundedCornerShape(50))
                                    } else {
                                        Modifier
                                    },
                                ).padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                            color = if (isSelected) ShutterAmber else TextSecondaryDark,
                            modifier =
                                Modifier
                                    .graphicsLayer { rotationZ = contentRotationDegrees }
                                    .semantics { hudContentRotation = contentRotationDegrees },
                        )
                    }
                }
            }
        }
    }
}

/**
 * Tactile shutter: crisp white outer ring, dark breathing gap, and a solid accent core (amber for Text/Ask, cyan for
 * Sketch) carrying a single centered glyph for the active post-capture mode.
 */
@Composable
internal fun ShutterReleaseButton(
    postCaptureBehavior: PostCaptureBehavior,
    isCapturing: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    contentRotationDegrees: Float = 0f,
    onClick: () -> Unit,
) {
    val captureCd = stringResource(R.string.capture_photo)
    val capturingState = stringResource(R.string.capturing_photo_state)
    val isDimmed = isCapturing || !enabled
    val coreColor = postCaptureBehavior.accentColor()
    val inkColor = postCaptureBehavior.onAccentColor()
    Box(
        modifier =
            modifier
                .size(ShutterOuterDiameter)
                .clip(CircleShape)
                // Click handling precedes the inner padding so the whole visible 80dp ring is tappable.
                .semantics {
                    contentDescription = captureCd
                    if (isCapturing) {
                        stateDescription = capturingState
                    }
                }.clickable(enabled = enabled && !isCapturing, role = Role.Button, onClick = onClick)
                .testTag("capture_shutter_button")
                .border(
                    width = 2.5.dp,
                    color = if (isDimmed) TextPrimaryDark.copy(alpha = 0.45f) else TextPrimaryDark,
                    shape = CircleShape,
                ).padding(2.5.dp + 4.dp)
                .clip(CircleShape)
                .background(if (isDimmed) coreColor.copy(alpha = 0.5f) else coreColor),
        contentAlignment = Alignment.Center,
    ) {
        if (isCapturing) {
            CircularProgressIndicator(
                color = inkColor,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(26.dp),
            )
        } else {
            Icon(
                imageVector =
                    when (postCaptureBehavior) {
                        PostCaptureBehavior.INSTANT_TEXT -> Icons.Default.TextFields
                        PostCaptureBehavior.FREEHAND_SKETCH -> Icons.Default.Brush
                        PostCaptureBehavior.ASK_EVERY_TIME -> Icons.Default.PhotoCamera
                    },
                contentDescription = null,
                tint = inkColor,
                modifier =
                    Modifier
                        .size(24.dp)
                        .graphicsLayer { rotationZ = contentRotationDegrees }
                        .semantics { hudContentRotation = contentRotationDegrees },
            )
        }
    }
}

internal val ShutterOuterDiameter = 80.dp

/** Accent for the active post-capture mode: cyan for Sketch, amber for Text and Ask. */
internal fun PostCaptureBehavior.accentColor(): Color = if (this == PostCaptureBehavior.FREEHAND_SKETCH) StudioCyan else ShutterAmber

internal fun PostCaptureBehavior.onAccentColor(): Color = if (this == PostCaptureBehavior.FREEHAND_SKETCH) OnStudioCyan else OnShutterAmber
