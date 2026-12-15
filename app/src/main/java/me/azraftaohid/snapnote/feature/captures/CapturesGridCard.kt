package me.azraftaohid.snapnote.feature.captures

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isFinite
import me.azraftaohid.snapnote.R
import me.azraftaohid.snapnote.core.designsystem.HairlineBorder
import me.azraftaohid.snapnote.core.designsystem.ObsidianSurface
import me.azraftaohid.snapnote.core.designsystem.ShutterAmber
import me.azraftaohid.snapnote.core.designsystem.StudioCyan
import me.azraftaohid.snapnote.core.designsystem.SurfaceScrim
import me.azraftaohid.snapnote.core.designsystem.TextPrimaryDark
import me.azraftaohid.snapnote.core.designsystem.TextSecondaryDark

/**
 * Safety ceiling for the grid thumbnail decode. The decode is sized to the measured photo tile
 * (see [gridThumbDecodeSize]); this cap only applies if a tile ever reports unbounded or oversized constraints.
 */
private val GridThumbMaxDecodeSize = 320.dp

/** Longest edge of the measured photo tile, bounded by [GridThumbMaxDecodeSize]. */
internal fun gridThumbDecodeSize(
    tileWidth: Dp,
    tileHeight: Dp,
): Dp {
    val longestEdge =
        maxOf(
            if (tileWidth.isFinite) tileWidth else GridThumbMaxDecodeSize,
            if (tileHeight.isFinite) tileHeight else GridThumbMaxDecodeSize,
        )
    return longestEdge.coerceIn(1.dp, GridThumbMaxDecodeSize)
}

/**
 * Visual-first photo card for [CapturesViewMode.GRID]. The footer stacks caption, timestamp,
 * annotation summary and a dedicated 48.dp action row so nothing clips at a 156.dp cell width.
 * The summary line is always reserved so cards in the same grid row share one height.
 */
@Composable
internal fun CaptureGridCard(
    item: CaptureCardUiModel,
    isOpening: Boolean,
    onOpenInEditor: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val annotationSummary = annotationSummaryText(item)
    val cardShape = RoundedCornerShape(18.dp)
    val photoShape = RoundedCornerShape(14.dp)

    Card(
        shape = cardShape,
        colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
        border = BorderStroke(1.dp, HairlineBorder),
        modifier =
            modifier
                .clip(cardShape)
                .clickable(
                    enabled = !isOpening,
                    role = Role.Button,
                    onClickLabel = stringResource(R.string.captures_edit_snap_action),
                    onClick = onOpenInEditor,
                ).testTag("saved_snap_card_${item.id}"),
    ) {
        BoxWithConstraints(
            modifier =
                Modifier
                    .padding(start = 6.dp, top = 6.dp, end = 6.dp)
                    .fillMaxWidth()
                    .aspectRatio(4f / 4.4f),
        ) {
            val gridThumbPx = with(density) { gridThumbDecodeSize(maxWidth, maxHeight).roundToPx() }
            CaptureThumbnail(
                item = item,
                decodeSizePx = gridThumbPx,
                isOpening = isOpening,
                fallbackIconSize = 32.dp,
                spinnerSize = 26.dp,
                modifier =
                    Modifier
                        .matchParentSize()
                        .clip(photoShape)
                        .border(1.dp, HairlineBorder, photoShape),
            )
            if (item.textLayerCount > 0 || item.strokeCount > 0) {
                CaptureAnnotationBadge(
                    hasText = item.textLayerCount > 0,
                    hasSketch = item.strokeCount > 0,
                    modifier =
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp),
                )
            }
        }

        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 10.dp, top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = item.caption,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = TextPrimaryDark,
            )
            Text(
                text = item.formattedTimestamp,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = TextSecondaryDark,
            )
            // Always reserve the 1-line summary slot (empty for plain photos) so row heights match.
            Text(
                text = annotationSummary,
                style = MaterialTheme.typography.labelSmall,
                minLines = 1,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = ShutterAmber.copy(alpha = 0.85f),
            )
        }

        CaptureCardActions(
            itemId = item.id,
            onShare = onShare,
            onDelete = onDelete,
            iconSize = 18.dp,
            modifier =
                Modifier
                    .align(Alignment.End)
                    .padding(end = 2.dp, bottom = 2.dp),
        )
    }
}

/** Frosted top-right micro-badge hinting which annotation kinds a snap carries. */
@Composable
private fun CaptureAnnotationBadge(
    hasText: Boolean,
    hasSketch: Boolean,
    modifier: Modifier = Modifier,
) {
    val badgeShape = RoundedCornerShape(50)
    Row(
        modifier =
            modifier
                .clip(badgeShape)
                .background(SurfaceScrim, badgeShape)
                .border(1.dp, HairlineBorder, badgeShape)
                .padding(horizontal = 7.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (hasText) {
            Icon(
                imageVector = Icons.Default.TextFields,
                contentDescription = null,
                tint = TextPrimaryDark,
                modifier = Modifier.size(14.dp),
            )
        }
        if (hasSketch) {
            Icon(
                imageVector = Icons.Default.Brush,
                contentDescription = null,
                tint = StudioCyan,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}
