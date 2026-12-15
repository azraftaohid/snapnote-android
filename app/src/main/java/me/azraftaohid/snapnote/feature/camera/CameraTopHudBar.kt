package me.azraftaohid.snapnote.feature.camera

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.azraftaohid.snapnote.R
import me.azraftaohid.snapnote.core.designsystem.HairlineBorder
import me.azraftaohid.snapnote.core.designsystem.ShutterAmber
import me.azraftaohid.snapnote.core.designsystem.SurfaceScrim
import me.azraftaohid.snapnote.core.designsystem.TextPrimaryDark
import me.azraftaohid.snapnote.core.designsystem.hudLabelRes
import me.azraftaohid.snapnote.core.designsystem.labelRes
import me.azraftaohid.snapnote.core.model.CameraAspectRatio

@Composable
internal fun CameraTopHudBar(
    uiState: CameraUiState,
    showFlashStatusPill: Boolean,
    showAspectStatusPill: Boolean,
    compactVertical: Boolean,
    onImportPhoto: () -> Unit,
    onCycleAspectRatio: () -> Unit,
    onCycleFlashMode: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    hudContentRotation: Float = 0f,
) {
    val selectedRatio = uiState.settings.cameraAspectRatio

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        CameraTopHudContent(
            uiState = uiState,
            selectedRatio = selectedRatio,
            showFlashStatusPill = showFlashStatusPill,
            showAspectStatusPill = showAspectStatusPill,
            compactVertical = compactVertical,
            compactImport = maxWidth < CompactImportBreakpoint,
            hudContentRotation = hudContentRotation,
            onImportPhoto = onImportPhoto,
            onCycleAspectRatio = onCycleAspectRatio,
            onCycleFlashMode = onCycleFlashMode,
            onOpenSettings = onOpenSettings,
        )
    }
}

/**
 * True when [degrees] is nearer a quarter turn (±90°) than upright or upside-down. The HUD rotation is animated and
 * accumulates past ±180° (e.g. settles at 270° instead of -90°), so it is normalized rather than compared exactly.
 */
internal fun isNearQuarterTurn(degrees: Float): Boolean {
    val normalized = ((degrees % 360f) + 360f) % 360f
    return normalized in 45f..135f || normalized in 225f..315f
}

/** Below this viewport width the Import pill collapses to a 48dp frosted icon circle so the HUD never crowds. */
internal val CompactImportBreakpoint = 360.dp

@Composable
private fun CameraTopHudContent(
    uiState: CameraUiState,
    selectedRatio: CameraAspectRatio,
    showFlashStatusPill: Boolean,
    showAspectStatusPill: Boolean,
    compactVertical: Boolean,
    compactImport: Boolean,
    hudContentRotation: Float,
    onImportPhoto: () -> Unit,
    onCycleAspectRatio: () -> Unit,
    onCycleFlashMode: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.statusBars
                        .union(WindowInsets.displayCutout)
                        // Clears a landscape side 3-button nav bar so Import/Settings never sit beneath it.
                        .union(WindowInsets.navigationBars)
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
            // Under a quarter turn the pill's icon would rotate while its horizontal label stays upright, so fall
            // back to the icon-only circle, whose content rotates coherently as a unit.
            if (compactImport || isNearQuarterTurn(hudContentRotation)) {
                HudCircleIconButton(
                    icon = Icons.Default.PhotoLibrary,
                    contentDescription = stringResource(R.string.import_from_gallery),
                    active = false,
                    enabled = !uiState.isBusy,
                    testTag = "import_photo_button",
                    contentRotationDegrees = hudContentRotation,
                    onClick = onImportPhoto,
                )
            } else {
                ImportPillButton(
                    enabled = !uiState.isBusy,
                    contentRotationDegrees = hudContentRotation,
                    onClick = onImportPhoto,
                )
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
                    highlightLabel = selectedRatio != CameraAspectRatio.RATIO_4_3,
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
                color = SurfaceScrim,
                border = BorderStroke(1.dp, HairlineBorder),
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
                            TextPrimaryDark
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
                color = SurfaceScrim,
                border = BorderStroke(1.dp, HairlineBorder),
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
                    color = if (selectedRatio != CameraAspectRatio.RATIO_4_3) ShutterAmber else TextPrimaryDark,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun ImportPillButton(
    enabled: Boolean,
    contentRotationDegrees: Float,
    onClick: () -> Unit,
) {
    val importCd = stringResource(R.string.import_from_gallery)
    val contentAlpha = if (enabled) 1f else 0.38f
    Surface(
        shape = RoundedCornerShape(50),
        color = SurfaceScrim,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier =
            Modifier
                .heightIn(min = HudTouchTarget)
                .widthIn(min = HudTouchTarget)
                .clip(RoundedCornerShape(50))
                .semantics { contentDescription = importCd }
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .testTag("import_photo_button"),
    ) {
        Row(
            modifier =
                Modifier
                    .heightIn(min = HudTouchTarget)
                    .padding(start = 14.dp, end = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Default.PhotoLibrary,
                contentDescription = null,
                tint = TextPrimaryDark.copy(alpha = contentAlpha),
                modifier =
                    Modifier
                        .size(18.dp)
                        .graphicsLayer { rotationZ = contentRotationDegrees }
                        .semantics { hudContentRotation = contentRotationDegrees },
            )
            Text(
                text = stringResource(R.string.camera_action_import),
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimaryDark.copy(alpha = contentAlpha),
                maxLines = 1,
                softWrap = false,
                // The pill's contentDescription already announces the action; avoid a duplicate readout.
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
    }
}
