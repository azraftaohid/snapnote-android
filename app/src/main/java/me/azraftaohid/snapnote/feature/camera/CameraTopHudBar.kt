package me.azraftaohid.snapnote.feature.camera

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.azraftaohid.snapnote.R
import me.azraftaohid.snapnote.core.designsystem.ObsidianSurface
import me.azraftaohid.snapnote.core.designsystem.ShutterAmber
import me.azraftaohid.snapnote.core.designsystem.hudLabelRes
import me.azraftaohid.snapnote.core.designsystem.labelRes
import me.azraftaohid.snapnote.core.designsystem.shortBadgeRes
import me.azraftaohid.snapnote.core.model.CameraAspectRatio
import me.azraftaohid.snapnote.core.model.PostCaptureBehavior

@Composable
internal fun CameraTopHudBar(
    uiState: CameraUiState,
    showFlashStatusPill: Boolean,
    showAspectStatusPill: Boolean,
    compactVertical: Boolean,
    onCyclePostCaptureMode: () -> Unit,
    onCycleAspectRatio: () -> Unit,
    onCycleFlashMode: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    hudContentRotation: Float = 0f,
) {
    val settings = uiState.settings
    val selectedRatio = settings.cameraAspectRatio

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.statusBars
                        .union(WindowInsets.displayCutout)
                        .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                ).padding(horizontal = 16.dp, vertical = if (compactVertical) 6.dp else 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier =
                Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = ObsidianSurface.copy(alpha = 0.88f),
                border = BorderStroke(1.5.dp, ShutterAmber),
                modifier =
                    Modifier
                        .widthIn(min = 138.dp)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(50))
                        .clickable(role = Role.Button, onClick = onCyclePostCaptureMode)
                        .testTag("post_capture_mode_pill"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector =
                            when (settings.postCaptureBehavior) {
                                PostCaptureBehavior.INSTANT_TEXT -> Icons.Default.TextFields
                                PostCaptureBehavior.FREEHAND_SKETCH -> Icons.Default.Brush
                                PostCaptureBehavior.ASK_EVERY_TIME -> Icons.Default.TouchApp
                            },
                        contentDescription = null,
                        tint = ShutterAmber,
                        modifier = Modifier.size(17.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(settings.postCaptureBehavior.shortBadgeRes()),
                        style = MaterialTheme.typography.labelMedium,
                        fontSize = 11.sp,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val aspectCd =
                    stringResource(
                        R.string.aspect_ratio_cd_format,
                        stringResource(selectedRatio.labelRes()),
                    )
                HudAspectRatioButton(
                    label = stringResource(selectedRatio.hudLabelRes()),
                    contentDescription = aspectCd,
                    highlightBorder = selectedRatio != CameraAspectRatio.RATIO_4_3,
                    testTag = "toggle_aspect_ratio_button",
                    contentRotationDegrees = hudContentRotation,
                    onClick = onCycleAspectRatio,
                )

                val effectiveFlashMode = uiState.effectiveFlashMode
                val flashContentDescription =
                    if (!uiState.isFlashAvailable) {
                        stringResource(R.string.flash_unavailable_cd)
                    } else {
                        when (uiState.flashMode) {
                            CameraFlashMode.ON -> stringResource(R.string.flash_mode_on_cd)
                            CameraFlashMode.AUTO -> stringResource(R.string.flash_mode_auto_cd)
                            CameraFlashMode.OFF -> stringResource(R.string.flash_mode_off_cd)
                        }
                    }

                HudCircleIconButton(
                    icon =
                        when (effectiveFlashMode) {
                            CameraFlashMode.ON -> Icons.Default.FlashOn
                            CameraFlashMode.AUTO -> Icons.Default.FlashAuto
                            CameraFlashMode.OFF -> Icons.Default.FlashOff
                        },
                    contentDescription = flashContentDescription,
                    active = uiState.isFlashAvailable && effectiveFlashMode != CameraFlashMode.OFF,
                    enabled = uiState.isFlashAvailable,
                    testTag = "toggle_flash_button",
                    contentRotationDegrees = hudContentRotation,
                    onClick = onCycleFlashMode,
                )

                HudCircleIconButton(
                    icon = Icons.Default.Settings,
                    contentDescription = stringResource(R.string.open_settings),
                    active = false,
                    testTag = "open_settings_button",
                    contentRotationDegrees = hudContentRotation,
                    onClick = onOpenSettings,
                )
            }
        }

        AnimatedVisibility(
            visible = showFlashStatusPill && uiState.isFlashAvailable && !showAspectStatusPill,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(240)),
        ) {
            val effectiveFlashMode = uiState.effectiveFlashMode
            Surface(
                shape = RoundedCornerShape(50),
                color = ObsidianSurface.copy(alpha = 0.9f),
                border =
                    BorderStroke(
                        1.dp,
                        if (effectiveFlashMode != CameraFlashMode.OFF) {
                            ShutterAmber.copy(alpha = 0.7f)
                        } else {
                            Color.White.copy(alpha = 0.2f)
                        },
                    ),
                modifier =
                    Modifier
                        .padding(top = 6.dp)
                        .testTag("flash_status_pill"),
            ) {
                Text(
                    text =
                        when (effectiveFlashMode) {
                            CameraFlashMode.ON -> stringResource(R.string.flash_status_on)
                            CameraFlashMode.AUTO -> stringResource(R.string.flash_status_auto)
                            CameraFlashMode.OFF -> stringResource(R.string.flash_status_off)
                        },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color =
                        if (effectiveFlashMode != CameraFlashMode.OFF) {
                            ShutterAmber
                        } else {
                            Color.White.copy(alpha = 0.85f)
                        },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }

        AnimatedVisibility(
            visible = showAspectStatusPill,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(240)),
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = ObsidianSurface.copy(alpha = 0.9f),
                border = BorderStroke(1.dp, ShutterAmber.copy(alpha = 0.7f)),
                modifier =
                    Modifier
                        .padding(top = 6.dp)
                        .testTag("aspect_ratio_status_pill"),
            ) {
                Text(
                    text =
                        stringResource(
                            R.string.aspect_ratio_status_format,
                            stringResource(selectedRatio.hudLabelRes()),
                        ),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = ShutterAmber,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
}
