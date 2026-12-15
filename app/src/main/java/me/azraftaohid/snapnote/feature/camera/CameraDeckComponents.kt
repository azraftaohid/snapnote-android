package me.azraftaohid.snapnote.feature.camera

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import me.azraftaohid.snapnote.R
import me.azraftaohid.snapnote.core.designsystem.HairlineBorder
import me.azraftaohid.snapnote.core.designsystem.ObsidianSurfaceVariant
import me.azraftaohid.snapnote.core.designsystem.OnShutterAmber
import me.azraftaohid.snapnote.core.designsystem.ShutterAmber
import me.azraftaohid.snapnote.core.designsystem.SurfaceScrim
import me.azraftaohid.snapnote.core.designsystem.TextMutedDark
import me.azraftaohid.snapnote.core.designsystem.TextPrimaryDark
import me.azraftaohid.snapnote.core.designsystem.cameraModeLabelRes
import me.azraftaohid.snapnote.core.model.PostCaptureBehavior
import java.io.File

internal const val DECK_SIDE_CONTROL_DP = 52
internal val DeckSideControlSize = DECK_SIDE_CONTROL_DP.dp

private fun PostCaptureBehavior.tagSuffix(): String =
    when (this) {
        PostCaptureBehavior.INSTANT_TEXT -> "instant_text"
        PostCaptureBehavior.FREEHAND_SKETCH -> "freehand_sketch"
        PostCaptureBehavior.ASK_EVERY_TIME -> "ask_every_time"
    }

/**
 * Thumb-zone 3-way post-capture mode selector (`Text` / `Sketch` / `Ask`) placed directly above the shutter.
 * Each option is a >= 48dp radio target; the active option is bold with a 4dp accent dot beneath it.
 */
@Composable
internal fun PostCaptureModeRail(
    selected: PostCaptureBehavior,
    onSelect: (PostCaptureBehavior) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .selectableGroup()
                .testTag("post_capture_mode_rail"),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PostCaptureBehavior.entries.forEach { behavior ->
            val isSelected = behavior == selected
            Box(
                modifier =
                    Modifier
                        .sizeIn(minWidth = 64.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(50))
                        .selectable(
                            selected = isSelected,
                            role = Role.RadioButton,
                            onClick = { onSelect(behavior) },
                        ).padding(horizontal = 10.dp)
                        .testTag("post_capture_mode_${behavior.tagSuffix()}"),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stringResource(behavior.cameraModeLabelRes()),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) TextPrimaryDark else TextMutedDark,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Spacer(modifier = Modifier.height(5.dp))
                    Box(
                        modifier =
                            Modifier
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(if (isSelected) behavior.accentColor() else Color.Transparent),
                    )
                }
            }
        }
    }
}

/**
 * Compact single-button mode switcher for the landscape control deck: cycles Text → Sketch → Ask.
 */
@Composable
internal fun CompactPostCaptureModeButton(
    selected: PostCaptureBehavior,
    onCycle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(selected.cameraModeLabelRes())
    val cd = stringResource(R.string.camera_mode_cycle_cd, label)
    Surface(
        shape = RoundedCornerShape(50),
        color = SurfaceScrim,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier =
            modifier
                .heightIn(min = 48.dp)
                .widthIn(min = DeckSideControlSize)
                .clip(RoundedCornerShape(50))
                .semantics { contentDescription = cd }
                .clickable(role = Role.Button, onClick = onCycle)
                .testTag("post_capture_mode_pill"),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = TextPrimaryDark,
                maxLines = 1,
                softWrap = false,
                // The pill's contentDescription already announces the mode; avoid a duplicate readout.
                modifier = Modifier.clearAndSetSemantics {},
            )
            Spacer(modifier = Modifier.height(4.dp))
            Box(
                modifier =
                    Modifier
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(selected.accentColor()),
            )
        }
    }
}

/**
 * Recent-snaps entry point: a rounded-square preview of the newest saved render (bounded Coil decode), or a
 * subtle placeholder icon, with an amber count badge.
 */
@Composable
internal fun SnapsThumbnailButton(
    latestRenderFile: File?,
    savedSnapCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = DeckSideControlSize,
    contentRotationDegrees: Float = 0f,
) {
    val shape = RoundedCornerShape(14.dp)
    val density = LocalDensity.current
    val thumbSizePx = remember(density, size) { with(density) { size.roundToPx() } }
    val platformContext = LocalPlatformContext.current
    var imageFailed by remember(latestRenderFile) { mutableStateOf(false) }
    val cd = stringResource(R.string.open_gallery_drawer)
    val countState =
        if (savedSnapCount > 0) {
            pluralStringResource(R.plurals.recent_snaps_count_state, savedSnapCount, savedSnapCount)
        } else {
            null
        }
    BadgedBox(
        modifier = modifier,
        badge = {
            if (savedSnapCount > 0) {
                Badge(
                    containerColor = ShutterAmber,
                    contentColor = OnShutterAmber,
                    // The count is announced via the button's stateDescription, so TalkBack reads one control.
                    modifier = Modifier.clearAndSetSemantics { testTag = "recent_snaps_count_badge" },
                ) {
                    Text(text = "$savedSnapCount", fontWeight = FontWeight.Bold)
                }
            }
        },
    ) {
        Box(
            modifier =
                Modifier
                    .requiredSize(size.coerceAtLeast(HudTouchTarget))
                    .clip(shape)
                    .background(ObsidianSurfaceVariant)
                    .border(1.dp, HairlineBorder, shape)
                    .semantics {
                        contentDescription = cd
                        if (countState != null) stateDescription = countState
                    }.clickable(role = Role.Button, onClick = onClick)
                    .testTag("open_recent_snaps_button"),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer { rotationZ = contentRotationDegrees }
                        .semantics { hudContentRotation = contentRotationDegrees },
                contentAlignment = Alignment.Center,
            ) {
                if (latestRenderFile != null && !imageFailed) {
                    AsyncImage(
                        model =
                            ImageRequest
                                .Builder(platformContext)
                                .data(latestRenderFile)
                                .size(thumbSizePx)
                                .build(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        onError = { imageFailed = true },
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Collections,
                        contentDescription = null,
                        tint = TextPrimaryDark.copy(alpha = 0.8f),
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}
