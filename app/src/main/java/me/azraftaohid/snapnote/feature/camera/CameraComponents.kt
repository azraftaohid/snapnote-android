package me.azraftaohid.snapnote.feature.camera

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.azraftaohid.snapnote.R
import me.azraftaohid.snapnote.core.designsystem.ObsidianSurface
import me.azraftaohid.snapnote.core.designsystem.ShutterAmber
import me.azraftaohid.snapnote.core.designsystem.StudioCyan
import me.azraftaohid.snapnote.core.model.PostCaptureBehavior
import java.util.Locale
import kotlin.math.abs

@Composable
internal fun HudAspectRatioButton(
    label: String,
    contentDescription: String,
    highlightBorder: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val borderColor = if (highlightBorder) ShutterAmber else Color.White.copy(alpha = 0.25f)
    Box(
        modifier =
            Modifier
                .requiredSize(48.dp)
                .clip(CircleShape)
                .background(ObsidianSurface.copy(alpha = 0.85f), CircleShape)
                .border(width = 1.dp, color = borderColor, shape = CircleShape)
                .semantics { this.contentDescription = contentDescription }
                .clickable(role = Role.Button, onClick = onClick)
                .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = if (highlightBorder) ShutterAmber else Color.White,
            maxLines = 1,
        )
    }
}

@Composable
internal fun HudCircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    testTag: String,
    sizeDp: Int = 48,
    enabled: Boolean = true,
    highlightBorder: Boolean = false,
    onClick: () -> Unit,
) {
    val bgColor =
        when {
            !enabled -> ObsidianSurface.copy(alpha = 0.45f)
            active -> ShutterAmber
            else -> ObsidianSurface.copy(alpha = 0.85f)
        }
    val borderColor =
        when {
            !enabled -> Color.White.copy(alpha = 0.12f)
            active || highlightBorder -> ShutterAmber
            else -> Color.White.copy(alpha = 0.25f)
        }
    val iconTint =
        when {
            !enabled -> Color.White.copy(alpha = 0.32f)
            active -> Color(0xFF140B00)
            else -> Color.White
        }
    Box(
        modifier =
            Modifier
                .requiredSize(sizeDp.dp)
                .clip(CircleShape)
                .background(bgColor, CircleShape)
                .border(width = 1.dp, color = borderColor, shape = CircleShape)
                .semantics { this.contentDescription = contentDescription }
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
internal fun ZoomTogglePill(
    zoomOptions: List<Float>,
    currentZoom: Float,
    enabled: Boolean,
    onSelectZoom: (Float) -> Unit,
    modifier: Modifier = Modifier,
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
                                .height(28.dp)
                                .clip(RoundedCornerShape(50))
                                .background(if (isSelected) ShutterAmber else Color.Transparent)
                                .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isSelected) Color(0xFF140B00) else Color.White.copy(alpha = 0.85f),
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
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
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

@Composable
internal fun CameraPermissionCard(
    permanentlyDenied: Boolean,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xE61A1E29),
        border = BorderStroke(1.dp, StudioCyan.copy(alpha = 0.55f)),
        modifier =
            modifier
                .widthIn(max = if (compact) 360.dp else 320.dp)
                .padding(horizontal = if (compact) 12.dp else 24.dp)
                .testTag("camera_permission_card"),
    ) {
        Column(
            modifier = Modifier.padding(if (compact) 12.dp else 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp),
        ) {
            if (!compact) {
                Icon(
                    imageVector = Icons.Default.PhotoCamera,
                    contentDescription = null,
                    tint = StudioCyan,
                    modifier = Modifier.size(28.dp),
                )
            }
            Text(
                text = stringResource(R.string.camera_permission_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = TextAlign.Center,
            )
            Text(
                text =
                    stringResource(
                        if (permanentlyDenied) {
                            R.string.camera_permission_denied_permanently
                        } else {
                            R.string.camera_permission_rationale
                        },
                    ),
                style = MaterialTheme.typography.bodyMedium,
                fontSize = if (compact) 12.sp else 14.sp,
                lineHeight = if (compact) 16.sp else 20.sp,
                color = Color.White.copy(alpha = 0.85f),
                textAlign = TextAlign.Center,
            )
            if (!compact) {
                Spacer(modifier = Modifier.height(2.dp))
            }
            Button(
                onClick = if (permanentlyDenied) onOpenAppSettings else onRequestPermission,
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = StudioCyan,
                        contentColor = Color(0xFF001F2E),
                    ),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                modifier =
                    Modifier
                        .heightIn(min = 48.dp)
                        .widthIn(min = 48.dp)
                        .testTag(
                            if (permanentlyDenied) {
                                "open_app_settings_button"
                            } else {
                                "grant_camera_permission_button"
                            },
                        ),
            ) {
                Text(
                    text =
                        stringResource(
                            if (permanentlyDenied) {
                                R.string.open_app_settings
                            } else {
                                R.string.grant_camera_permission
                            },
                        ),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
internal fun CameraBindErrorCard(
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xE61A1E29),
        border = BorderStroke(1.dp, ShutterAmber.copy(alpha = 0.6f)),
        modifier =
            modifier
                .widthIn(max = if (compact) 360.dp else 320.dp)
                .padding(horizontal = if (compact) 12.dp else 24.dp)
                .testTag("camera_bind_error_card"),
    ) {
        Column(
            modifier = Modifier.padding(if (compact) 12.dp else 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp),
        ) {
            if (!compact) {
                Icon(
                    imageVector = Icons.Default.ErrorOutline,
                    contentDescription = null,
                    tint = ShutterAmber,
                    modifier = Modifier.size(28.dp),
                )
            }
            Text(
                text = stringResource(R.string.camera_bind_error_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.camera_bind_error_message),
                style = MaterialTheme.typography.bodyMedium,
                fontSize = if (compact) 12.sp else 14.sp,
                lineHeight = if (compact) 16.sp else 20.sp,
                color = Color.White.copy(alpha = 0.85f),
                textAlign = TextAlign.Center,
            )
            Button(
                onClick = onRetry,
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = ShutterAmber,
                        contentColor = Color(0xFF140B00),
                    ),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                modifier =
                    Modifier
                        .heightIn(min = 48.dp)
                        .widthIn(min = 48.dp)
                        .testTag("retry_camera_bind_button"),
            ) {
                Text(
                    text = stringResource(R.string.camera_retry_action),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
internal fun CompositionGridOverlay(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val lineColor = Color.White.copy(alpha = 0.18f)
        val stroke = 1.dp.toPx()

        drawLine(
            color = lineColor,
            start = Offset(w / 3f, 0f),
            end = Offset(w / 3f, h),
            strokeWidth = stroke,
        )
        drawLine(
            color = lineColor,
            start = Offset(2f * w / 3f, 0f),
            end = Offset(2f * w / 3f, h),
            strokeWidth = stroke,
        )

        drawLine(
            color = lineColor,
            start = Offset(0f, h / 3f),
            end = Offset(w, h / 3f),
            strokeWidth = stroke,
        )
        drawLine(
            color = lineColor,
            start = Offset(0f, 2f * h / 3f),
            end = Offset(w, 2f * h / 3f),
            strokeWidth = stroke,
        )

        val cx = w / 2f
        val cy = h / 2f
        val arm = 14.dp.toPx()
        val reticleColor = Color(0xFFFF8A2B).copy(alpha = 0.55f)
        drawLine(
            color = reticleColor,
            start = Offset(cx - arm, cy),
            end = Offset(cx + arm, cy),
            strokeWidth = 1.5.dp.toPx(),
        )
        drawLine(
            color = reticleColor,
            start = Offset(cx, cy - arm),
            end = Offset(cx, cy + arm),
            strokeWidth = 1.5.dp.toPx(),
        )
    }
}
