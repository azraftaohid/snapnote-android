package me.azraftaohid.snapnote.feature.captures

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import me.azraftaohid.snapnote.R
import me.azraftaohid.snapnote.core.designsystem.HairlineBorder
import me.azraftaohid.snapnote.core.designsystem.ObsidianSurface
import me.azraftaohid.snapnote.core.designsystem.ObsidianSurfaceVariant
import me.azraftaohid.snapnote.core.designsystem.OnShutterAmber
import me.azraftaohid.snapnote.core.designsystem.ShutterAmber
import me.azraftaohid.snapnote.core.designsystem.TextMutedDark
import me.azraftaohid.snapnote.core.designsystem.TextPrimaryDark
import me.azraftaohid.snapnote.core.designsystem.TextSecondaryDark

@Composable
internal fun CapturesEmptyState(
    innerTopPadding: Dp,
    navAndHorizontalCutout: PaddingValues,
    onNavigateBack: () -> Unit,
) {
    val layoutDirection = LocalLayoutDirection.current
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(top = innerTopPadding)
                .verticalScroll(rememberScrollState())
                .padding(
                    start = navAndHorizontalCutout.calculateLeftPadding(layoutDirection) + 24.dp,
                    end = navAndHorizontalCutout.calculateRightPadding(layoutDirection) + 24.dp,
                    top = 12.dp,
                    bottom = navAndHorizontalCutout.calculateBottomPadding() + 24.dp,
                ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier =
                Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(76.dp)
                        .clip(CircleShape)
                        .background(ObsidianSurfaceVariant)
                        .border(1.dp, HairlineBorder, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.PhotoLibrary,
                    contentDescription = null,
                    tint = ShutterAmber,
                    modifier = Modifier.size(34.dp),
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.saved_captures_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondaryDark,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(22.dp))
            Button(
                onClick = onNavigateBack,
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = ShutterAmber,
                        contentColor = OnShutterAmber,
                    ),
                shape = RoundedCornerShape(50),
                contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
                modifier =
                    Modifier
                        .heightIn(min = 48.dp)
                        .testTag("recent_captures_empty_camera_button"),
            ) {
                Icon(
                    imageVector = Icons.Default.PhotoCamera,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.back_to_camera),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

/** Localized `1 text • 1 sketch` summary, or `""` when the snap has no annotations. */
@Composable
internal fun annotationSummaryText(item: CaptureCardUiModel): String {
    val textSummary =
        if (item.textLayerCount > 0) {
            pluralStringResource(R.plurals.captures_text_layer_count, item.textLayerCount, item.textLayerCount)
        } else {
            null
        }
    val sketchSummary =
        if (item.strokeCount > 0) {
            pluralStringResource(R.plurals.captures_sketch_count, item.strokeCount, item.strokeCount)
        } else {
            null
        }
    return when {
        textSummary != null && sketchSummary != null ->
            stringResource(R.string.captures_annotation_summary_separator, textSummary, sketchSummary)
        textSummary != null -> textSummary
        sketchSummary != null -> sketchSummary
        else -> ""
    }
}

/**
 * Bounded Coil thumbnail for a saved snap's render file, with the error fallback icon, the
 * `isOpening` dim/spinner overlay, and the [CapturesSemantics.LoadedRenderFileKey] test contract.
 */
@Composable
internal fun CaptureThumbnail(
    item: CaptureCardUiModel,
    decodeSizePx: Int,
    isOpening: Boolean,
    modifier: Modifier = Modifier,
    fallbackIconSize: Dp = 24.dp,
    spinnerSize: Dp = 20.dp,
) {
    val platformContext = LocalPlatformContext.current
    var imageFailed by remember(item.renderFile) { mutableStateOf(false) }
    var loadedRenderFileName by remember(item.renderFile) { mutableStateOf<String?>(null) }

    Box(
        modifier = modifier.background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        if (!imageFailed) {
            AsyncImage(
                model =
                    ImageRequest
                        .Builder(platformContext)
                        .data(item.renderFile)
                        .size(decodeSizePx)
                        .build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onLoading = { loadedRenderFileName = null },
                onError = {
                    imageFailed = true
                    loadedRenderFileName = null
                },
                onSuccess = {
                    imageFailed = false
                    loadedRenderFileName = item.renderFileName
                },
                modifier =
                    Modifier
                        .fillMaxSize()
                        .semantics {
                            loadedRenderFileName?.let { set(CapturesSemantics.LoadedRenderFileKey, it) }
                        }.testTag("snap_card_image_${item.id}"),
            )
        } else {
            Icon(
                imageVector = Icons.Default.PhotoLibrary,
                contentDescription = null,
                tint = TextMutedDark,
                modifier = Modifier.size(fallbackIconSize),
            )
        }
        if (isOpening) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    color = ShutterAmber,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(spinnerSize),
                )
            }
        }
    }
}

/** 48.dp Share + Delete icon actions shared by the grid and list cards. */
@Composable
internal fun CaptureCardActions(
    itemId: String,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    iconSize: Dp = 20.dp,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onShare,
            modifier =
                Modifier
                    .size(48.dp)
                    .testTag("share_snap_card_$itemId"),
        ) {
            Icon(
                imageVector = Icons.Default.Share,
                contentDescription = stringResource(R.string.share_photo_cd),
                tint = TextPrimaryDark,
                modifier = Modifier.size(iconSize),
            )
        }
        IconButton(
            onClick = onDelete,
            modifier =
                Modifier
                    .size(48.dp)
                    .testTag("delete_snap_card_$itemId"),
        ) {
            Icon(
                imageVector = Icons.Default.DeleteOutline,
                contentDescription = stringResource(R.string.delete_photo_cd),
                tint = TextSecondaryDark,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

/** Compact matte-carbon row card used by [CapturesViewMode.LIST]. */
@Composable
internal fun CaptureSnapCard(
    item: CaptureCardUiModel,
    isOpening: Boolean,
    onOpenInEditor: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val thumbSizePx = remember(density) { with(density) { 72.dp.roundToPx() } }
    val annotationSummary = annotationSummaryText(item)
    val cardShape = RoundedCornerShape(18.dp)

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
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CaptureThumbnail(
                item = item,
                decodeSizePx = thumbSizePx,
                isOpening = isOpening,
                modifier =
                    Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .border(1.dp, HairlineBorder, RoundedCornerShape(14.dp)),
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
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
                if (annotationSummary.isNotEmpty()) {
                    Text(
                        text = annotationSummary,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = ShutterAmber.copy(alpha = 0.85f),
                    )
                }
            }

            CaptureCardActions(
                itemId = item.id,
                onShare = onShare,
                onDelete = onDelete,
            )
        }
    }
}
