package me.azraftaohid.snapnote.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * Shared matte-carbon circular icon button: a 42.dp visual circle with a 1.dp hairline border,
 * centered inside a 48.dp accessible touch target so visual rhythm stays consistent across screens.
 *
 * Accent rings are opt-in via [highlightBorder]; navigation buttons (Back, Retake) stay neutral so
 * the accent is reserved for active selections and primary CTAs.
 *
 * @param translucent use the frosted [SurfaceScrim] fill for buttons floating over the viewfinder
 *   or the photo canvas instead of the opaque [ObsidianSurfaceVariant].
 */
@Composable
fun StudioCircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    highlightBorder: Boolean = false,
    translucent: Boolean = false,
) {
    val containerColor = if (translucent) SurfaceScrim else ObsidianSurfaceVariant
    val borderColor =
        when {
            highlightBorder && enabled -> ShutterAmber.copy(alpha = 0.7f)
            else -> HairlineBorder
        }
    val resolvedTint = if (enabled) TextPrimaryDark else TextPrimaryDark.copy(alpha = 0.28f)

    Box(
        modifier =
            modifier
                .size(48.dp)
                .clip(CircleShape)
                .semantics { this.contentDescription = contentDescription }
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier
                    .requiredSize(42.dp)
                    .clip(CircleShape)
                    .background(containerColor, CircleShape)
                    .border(width = 1.dp, color = borderColor, shape = CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = resolvedTint,
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

/**
 * Shared flat matte-carbon header used across Recent Captures and Studio Settings.
 *
 * Applies the top status-bar + display-cutout insets exactly once. Horizontally it also clears a
 * side (landscape 3-button) navigation bar, so the 640.dp-capped row never sits under it and centres
 * in the same frame as screen content padded with `navigationBars ∪ displayCutout`. [trailingContent]
 * hosts optional header actions (e.g. a Grid/List toggle); keep it within what fits at w320dp.
 */
@Composable
fun StudioScreenHeader(
    title: String,
    backContentDescription: String,
    backButtonTestTag: String,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailingContent: @Composable () -> Unit = {},
) {
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.statusBars
                        .union(WindowInsets.displayCutout)
                        .union(WindowInsets.navigationBars)
                        .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                ).padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier =
                Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth(),
            horizontalArrangement = Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                StudioCircleIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = backContentDescription,
                    testTag = backButtonTestTag,
                    onClick = onNavigateBack,
                )

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimaryDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondaryDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                trailingContent()
            }
        }
    }
}
