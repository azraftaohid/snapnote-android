package me.azraftaohid.snapnote.feature.camera

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.graphics.Brush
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
import androidx.compose.ui.unit.sp
import me.azraftaohid.snapnote.R
import me.azraftaohid.snapnote.core.designsystem.ObsidianSurface
import me.azraftaohid.snapnote.core.designsystem.ShutterAmber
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
        color = ObsidianSurface.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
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
                                .height(36.dp)
                                .clip(RoundedCornerShape(50))
                                .background(if (isSelected) ShutterAmber else Color.Transparent)
                                .padding(horizontal = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            color = if (isSelected) Color(0xFF140B00) else Color.White.copy(alpha = 0.85f),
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

@Composable
internal fun ShutterReleaseButton(
    postCaptureBehavior: PostCaptureBehavior,
    isCapturing: Boolean,
    enabled: Boolean,
    contentRotationDegrees: Float = 0f,
    onClick: () -> Unit,
) {
    val captureCd = stringResource(R.string.capture_photo)
    val capturingState = stringResource(R.string.capturing_photo_state)
    val shutterLabel =
        when (postCaptureBehavior) {
            PostCaptureBehavior.INSTANT_TEXT -> stringResource(R.string.shutter_label_instant_text)
            PostCaptureBehavior.FREEHAND_SKETCH -> stringResource(R.string.shutter_label_freehand_sketch)
            PostCaptureBehavior.ASK_EVERY_TIME -> stringResource(R.string.shutter_label_ask_every_time)
        }
    val isDimmed = isCapturing || !enabled
    Box(
        modifier =
            Modifier
                .size(84.dp)
                .clip(CircleShape)
                .border(
                    width = 4.dp,
                    color = if (isDimmed) ShutterAmber.copy(alpha = 0.45f) else ShutterAmber,
                    shape = CircleShape,
                ).padding(6.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors =
                            if (isDimmed) {
                                listOf(
                                    Color(0xFFFFB36B).copy(alpha = 0.55f),
                                    ShutterAmber.copy(alpha = 0.55f),
                                )
                            } else {
                                listOf(Color(0xFFFFB36B), ShutterAmber)
                            },
                    ),
                ).semantics {
                    contentDescription = captureCd
                    if (isCapturing) {
                        stateDescription = capturingState
                    }
                }.clickable(enabled = enabled && !isCapturing, role = Role.Button, onClick = onClick)
                .testTag("capture_shutter_button"),
        contentAlignment = Alignment.Center,
    ) {
        if (isCapturing) {
            CircularProgressIndicator(
                color = Color(0xFF140B00),
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(26.dp),
            )
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier =
                    Modifier
                        .graphicsLayer { rotationZ = contentRotationDegrees }
                        .semantics { hudContentRotation = contentRotationDegrees },
            ) {
                Icon(
                    imageVector =
                        when (postCaptureBehavior) {
                            PostCaptureBehavior.INSTANT_TEXT -> Icons.Default.TextFields
                            PostCaptureBehavior.FREEHAND_SKETCH -> Icons.Default.Brush
                            PostCaptureBehavior.ASK_EVERY_TIME -> Icons.Default.PhotoCamera
                        },
                    contentDescription = null,
                    tint = Color(0xFF140B00),
                    modifier = Modifier.size(28.dp),
                )
                Text(
                    text = shutterLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF140B00),
                )
            }
        }
    }
}
