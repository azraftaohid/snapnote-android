package me.azraftaohid.snapnote.ui

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.azraftaohid.snapnote.R
import me.azraftaohid.snapnote.core.model.SavedSnapItem
import me.azraftaohid.snapnote.ui.theme.ObsidianBackground
import me.azraftaohid.snapnote.ui.theme.ObsidianElevated
import me.azraftaohid.snapnote.ui.theme.ObsidianSurface
import me.azraftaohid.snapnote.ui.theme.ShutterAmber
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun RecentCapturesScreen(
    savedSnaps: List<SavedSnapItem>,
    isSnapsLoaded: Boolean,
    pendingDeleteSnap: SavedSnapItem?,
    openingSnapId: String?,
    galleryErrorMessage: String?,
    listState: LazyListState,
    onGetCachedThumbnail: (String) -> Bitmap?,
    onLoadThumbnail: suspend (String) -> Bitmap?,
    onNavigateBack: () -> Unit,
    onOpenInEditor: (SavedSnapItem) -> Unit,
    onShareSnap: (SavedSnapItem) -> Unit,
    onRequestDeleteSnap: (SavedSnapItem) -> Unit,
    onUndoDelete: () -> Unit,
    onCommitDelete: () -> Unit,
    onDismissGalleryError: () -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val deleteMessage = stringResource(R.string.snap_deleted_snackbar)
    val undoLabel = stringResource(R.string.undo_delete_action)

    val visibleSnaps = remember(savedSnaps, pendingDeleteSnap) {
        val pendingId = pendingDeleteSnap?.id
        if (pendingId == null) savedSnaps else savedSnaps.filterNot { it.id == pendingId }
    }

    LaunchedEffect(pendingDeleteSnap?.id) {
        if (pendingDeleteSnap != null) {
            val result = snackbarHostState.showSnackbar(
                message = deleteMessage,
                actionLabel = undoLabel,
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                onUndoDelete()
            } else {
                onCommitDelete()
            }
        }
    }

    LaunchedEffect(galleryErrorMessage) {
        if (galleryErrorMessage != null) {
            snackbarHostState.showSnackbar(
                message = galleryErrorMessage,
                duration = SnackbarDuration.Short
            )
            onDismissGalleryError()
        }
    }

    val navAndCutoutPadding = WindowInsets.navigationBars.union(WindowInsets.displayCutout).asPaddingValues()
    val layoutDirection = LocalLayoutDirection.current

    val headerSubtitle = when (val count = visibleSnaps.size) {
        0 -> "NO SAVED PHOTOS"
        1 -> "1 SAVED PHOTO"
        else -> "$count SAVED PHOTOS"
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = ObsidianBackground,
        topBar = {
            StudioScreenHeader(
                title = stringResource(R.string.open_gallery_drawer),
                subtitle = headerSubtitle,
                backContentDescription = stringResource(R.string.back_to_camera),
                backButtonTestTag = "recent_captures_back_button",
                onNavigateBack = onNavigateBack,
                modifier = Modifier.testTag("recent_captures_header")
            )
        },
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(bottom = navAndCutoutPadding.calculateBottomPadding() + 8.dp)
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = ObsidianSurface,
                    contentColor = Color.White,
                    actionColor = ShutterAmber,
                    shape = RoundedCornerShape(14.dp)
                )
            }
        }
    ) { innerPadding ->
        when {
            !isSnapsLoaded && visibleSnaps.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = ShutterAmber,
                        strokeWidth = 3.dp
                    )
                }
            }

            visibleSnaps.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(
                            start = navAndCutoutPadding.calculateLeftPadding(layoutDirection) + 24.dp,
                            end = navAndCutoutPadding.calculateRightPadding(layoutDirection) + 24.dp,
                            bottom = navAndCutoutPadding.calculateBottomPadding() + 24.dp
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 420.dp)
                            .fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(CircleShape)
                                .background(ObsidianElevated)
                                .border(1.dp, ShutterAmber.copy(alpha = 0.45f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.PhotoLibrary,
                                contentDescription = null,
                                tint = ShutterAmber,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = stringResource(R.string.saved_captures_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(22.dp))
                        Button(
                            onClick = onNavigateBack,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ShutterAmber,
                                contentColor = Color(0xFF140B00)
                            ),
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("recent_captures_empty_camera_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.PhotoCamera,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.back_to_camera),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            else -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = innerPadding.calculateTopPadding())
                        .testTag("recent_captures_list"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(
                        start = navAndCutoutPadding.calculateLeftPadding(layoutDirection) + 16.dp,
                        end = navAndCutoutPadding.calculateRightPadding(layoutDirection) + 16.dp,
                        top = 10.dp,
                        bottom = navAndCutoutPadding.calculateBottomPadding() + 24.dp
                    )
                ) {
                    items(visibleSnaps, key = { it.id }) { item ->
                        SavedSnapCard(
                            item = item,
                            isOpening = openingSnapId == item.id,
                            onGetCachedThumbnail = onGetCachedThumbnail,
                            onLoadThumbnail = onLoadThumbnail,
                            onOpenInEditor = { onOpenInEditor(item) },
                            onShare = { onShareSnap(item) },
                            onDelete = { onRequestDeleteSnap(item) },
                            modifier = Modifier
                                .widthIn(max = 640.dp)
                                .fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedSnapCard(
    item: SavedSnapItem,
    isOpening: Boolean,
    onGetCachedThumbnail: (String) -> Bitmap?,
    onLoadThumbnail: suspend (String) -> Bitmap?,
    onOpenInEditor: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cachedThumb = remember(item.filePath) { onGetCachedThumbnail(item.filePath) }
    val thumbBitmap by produceState<Bitmap?>(initialValue = cachedThumb, item.filePath) {
        if (value == null) {
            value = onLoadThumbnail(item.filePath)
        }
    }
    val dateFormat = remember { SimpleDateFormat("MMM d, HH:mm", Locale.US) }

    val annotationSummary = remember(item.textLayerCount, item.strokeCount) {
        buildList {
            if (item.textLayerCount > 0) add("${item.textLayerCount} text")
            if (item.strokeCount > 0) add("${item.strokeCount} sketch")
        }.joinToString(" • ")
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = ObsidianElevated),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.06f)),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = !isOpening, onClick = onOpenInEditor)
            .testTag("saved_snap_card_${item.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: Square rounded thumbnail preview
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black)
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                val bmp = thumbBitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = item.primaryCaption,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.PhotoLibrary,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.25f),
                        modifier = Modifier.size(24.dp)
                    )
                }
                if (isOpening) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.55f)),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            color = ShutterAmber,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Center: Clean caption, timestamp, and optional non-zero annotation count
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = item.primaryCaption,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = Color.White
                )
                Text(
                    text = dateFormat.format(Date(item.createdAtMillis)),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (annotationSummary.isNotEmpty()) {
                    Text(
                        text = annotationSummary,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = ShutterAmber.copy(alpha = 0.85f)
                    )
                }
            }

            // Right: Accessible 48.dp Share & Delete actions
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onShare,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("share_snap_card_${item.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = stringResource(R.string.share_photo_cd),
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("delete_snap_card_${item.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = stringResource(R.string.delete_photo_cd),
                        tint = Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
