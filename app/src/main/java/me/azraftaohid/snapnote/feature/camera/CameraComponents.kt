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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.azraftaohid.snapnote.R
import me.azraftaohid.snapnote.core.designsystem.HairlineBorder
import me.azraftaohid.snapnote.core.designsystem.ObsidianSurface
import me.azraftaohid.snapnote.core.designsystem.OnShutterAmber
import me.azraftaohid.snapnote.core.designsystem.OnStudioCyan
import me.azraftaohid.snapnote.core.designsystem.ShutterAmber
import me.azraftaohid.snapnote.core.designsystem.ShutterAmberContainer
import me.azraftaohid.snapnote.core.designsystem.StudioCyan
import me.azraftaohid.snapnote.core.designsystem.SurfaceScrim
import me.azraftaohid.snapnote.core.designsystem.TextPrimaryDark

internal val HudContentRotationKey = SemanticsPropertyKey<Float>("HudContentRotation")
internal var SemanticsPropertyReceiver.hudContentRotation by HudContentRotationKey

internal const val MIN_TOUCH_TARGET_DP = 48
internal val HudTouchTarget = MIN_TOUCH_TARGET_DP.dp
internal val HudVisualCircle = 40.dp

@Composable
internal fun HudAspectRatioButton(
    label: String,
    contentDescription: String,
    highlightLabel: Boolean,
    testTag: String,
    contentRotationDegrees: Float = 0f,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .requiredSize(HudTouchTarget)
                .clip(CircleShape)
                .semantics { this.contentDescription = contentDescription }
                .clickable(role = Role.Button, onClick = onClick)
                .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier
                    .size(HudVisualCircle)
                    .background(SurfaceScrim, CircleShape)
                    .border(width = 1.dp, color = HairlineBorder, shape = CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = if (highlightLabel) ShutterAmber else TextPrimaryDark,
                maxLines = 1,
                softWrap = false,
                modifier =
                    Modifier
                        .graphicsLayer { rotationZ = contentRotationDegrees }
                        .semantics { hudContentRotation = contentRotationDegrees },
            )
        }
    }
}

/**
 * Frosted circular HUD control: a [sizeDp] touch target (never below 48dp) wrapping a smaller [visualSizeDp]
 * circle with a hairline border. Active state tints the glyph amber on a subtle amber container.
 */
@Composable
internal fun HudCircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    testTag: String,
    sizeDp: Int = 48,
    visualSizeDp: Int = 40,
    containerColor: Color = SurfaceScrim,
    enabled: Boolean = true,
    contentRotationDegrees: Float = 0f,
    onClick: () -> Unit,
) {
    val bgColor =
        when {
            !enabled -> containerColor.copy(alpha = containerColor.alpha * 0.55f)
            active -> ShutterAmberContainer
            else -> containerColor
        }
    val borderColor = if (active && enabled) ShutterAmber.copy(alpha = 0.45f) else HairlineBorder
    val iconTint =
        when {
            !enabled -> TextPrimaryDark.copy(alpha = 0.32f)
            active -> ShutterAmber
            else -> TextPrimaryDark
        }
    Box(
        modifier =
            Modifier
                .requiredSize(sizeDp.coerceAtLeast(MIN_TOUCH_TARGET_DP).dp)
                .clip(CircleShape)
                .semantics { this.contentDescription = contentDescription }
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier
                    .size(visualSizeDp.dp)
                    .background(bgColor, CircleShape)
                    .border(width = 1.dp, color = borderColor, shape = CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier =
                    Modifier
                        .size(if (visualSizeDp >= 50) 24.dp else 19.dp)
                        .graphicsLayer { rotationZ = contentRotationDegrees }
                        .semantics { hudContentRotation = contentRotationDegrees },
            )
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
        color = ObsidianSurface,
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
                        contentColor = OnStudioCyan,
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
        color = ObsidianSurface,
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
                        contentColor = OnShutterAmber,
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
        val lineColor = Color.White.copy(alpha = 0.14f)
        val stroke = 1.dp.toPx()
        for (fraction in floatArrayOf(1f / 3f, 2f / 3f)) {
            drawLine(
                color = lineColor,
                start = Offset(w * fraction, 0f),
                end = Offset(w * fraction, h),
                strokeWidth = stroke,
            )
            drawLine(
                color = lineColor,
                start = Offset(0f, h * fraction),
                end = Offset(w, h * fraction),
                strokeWidth = stroke,
            )
        }
    }
}
