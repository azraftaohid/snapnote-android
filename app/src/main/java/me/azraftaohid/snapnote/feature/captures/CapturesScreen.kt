package me.azraftaohid.snapnote.feature.captures

import android.content.ActivityNotFoundException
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import me.azraftaohid.snapnote.R
import me.azraftaohid.snapnote.core.designsystem.ObsidianBackground
import me.azraftaohid.snapnote.core.designsystem.ObsidianElevated
import me.azraftaohid.snapnote.core.designsystem.ObsidianSurface
import me.azraftaohid.snapnote.core.designsystem.ShutterAmber
import me.azraftaohid.snapnote.core.designsystem.StudioScreenHeader
import me.azraftaohid.snapnote.core.media.ShareIntentFactory
import java.io.File

object CapturesSemantics {
    val LoadedRenderFileKey = SemanticsPropertyKey<String>("LoadedRenderFile")
}

@Composable
fun CapturesRoute(
    listState: LazyListState,
    shareIntentFactory: ShareIntentFactory,
    onNavigateBack: () -> Unit,
    onOpenStudio: (draftId: String, snapId: String) -> Unit,
    viewModel: CapturesViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnOpenStudio by rememberUpdatedState(onOpenStudio)
    val shareChooserTitle = stringResource(R.string.share_chooser_title)

    LaunchedEffect(uiState.pendingOpenStudio) {
        val event = uiState.pendingOpenStudio ?: return@LaunchedEffect
        viewModel.onOpenStudioHandled()
        currentOnOpenStudio(event.draftId, event.snapId)
    }

    LaunchedEffect(uiState.pendingShareRequest) {
        val request = uiState.pendingShareRequest ?: return@LaunchedEffect
        viewModel.onShareHandled()
        val launched =
            try {
                val chooser =
                    shareIntentFactory.createShareChooserIntent(
                        file = File(request.filePath),
                        caption = request.caption,
                        chooserTitle = shareChooserTitle,
                    )
                context.startActivity(chooser)
                true
            } catch (_: ActivityNotFoundException) {
                false
            } catch (_: IllegalArgumentException) {
                false
            }
        if (!launched) {
            viewModel.onShareFailed()
        }
    }

    CapturesScreen(
        uiState = uiState,
        listState = listState,
        onNavigateBack = {
            viewModel.onScreenClosed()
            onNavigateBack()
        },
        onOpenInEditor = viewModel::onOpenSnap,
        onShareSnap = viewModel::onShareSnap,
        onRequestDeleteSnap = viewModel::onRequestDeleteSnap,
        onUndoDelete = viewModel::onUndoDelete,
        onCommitDelete = viewModel::onCommitDelete,
        onSnackbarHandled = viewModel::onSnackbarHandled,
    )
}

@Composable
fun CapturesScreen(
    uiState: CapturesUiState,
    listState: LazyListState,
    onNavigateBack: () -> Unit,
    onOpenInEditor: (String) -> Unit,
    onShareSnap: (String) -> Unit,
    onRequestDeleteSnap: (String) -> Unit,
    onUndoDelete: () -> Unit,
    onCommitDelete: () -> Unit,
    onSnackbarHandled: () -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val deleteMessage = stringResource(R.string.snap_deleted_snackbar)
    val undoLabel = stringResource(R.string.undo_delete_action)
    val openFailedMessage = stringResource(R.string.error_open_snap_failed)
    val shareFailedMessage = stringResource(R.string.captures_share_failed_snackbar)
    val deleteFailedMessage = stringResource(R.string.captures_delete_failed_snackbar)

    val visibleSnaps = uiState.visibleSnaps

    LaunchedEffect(uiState.pendingDelete?.triggerToken) {
        if (uiState.pendingDelete != null) {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result =
                snackbarHostState.showSnackbar(
                    message = deleteMessage,
                    actionLabel = undoLabel,
                    duration = SnackbarDuration.Short,
                )
            if (result == SnackbarResult.ActionPerformed) {
                onUndoDelete()
            } else {
                onCommitDelete()
            }
        }
    }

    LaunchedEffect(uiState.snackbarEvent) {
        val event = uiState.snackbarEvent ?: return@LaunchedEffect
        val message =
            when (event) {
                CapturesSnackbarEvent.OPEN_SNAP_FAILED -> openFailedMessage
                CapturesSnackbarEvent.SHARE_FAILED -> shareFailedMessage
                CapturesSnackbarEvent.DELETE_FAILED -> deleteFailedMessage
            }
        snackbarHostState.currentSnackbarData?.dismiss()
        snackbarHostState.showSnackbar(
            message = message,
            duration = SnackbarDuration.Short,
        )
        onSnackbarHandled()
    }

    val navAndHorizontalCutout =
        WindowInsets.navigationBars
            .union(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .asPaddingValues()
    val layoutDirection = LocalLayoutDirection.current

    val headerSubtitle =
        if (visibleSnaps.isEmpty()) {
            stringResource(R.string.captures_count_empty)
        } else {
            pluralStringResource(R.plurals.captures_count_subtitle, visibleSnaps.size, visibleSnaps.size)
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
                modifier = Modifier.testTag("recent_captures_header"),
            )
        },
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier =
                    Modifier.padding(
                        start = navAndHorizontalCutout.calculateLeftPadding(layoutDirection),
                        end = navAndHorizontalCutout.calculateRightPadding(layoutDirection),
                        bottom = navAndHorizontalCutout.calculateBottomPadding() + 8.dp,
                    ),
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = ObsidianSurface,
                    contentColor = Color.White,
                    actionColor = ShutterAmber,
                    shape = RoundedCornerShape(14.dp),
                )
            }
        },
    ) { innerPadding ->
        when {
            !uiState.isSnapsLoaded && visibleSnaps.isEmpty() -> {
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        color = ShutterAmber,
                        strokeWidth = 3.dp,
                    )
                }
            }

            visibleSnaps.isEmpty() -> {
                CapturesEmptyState(
                    innerTopPadding = innerPadding.calculateTopPadding(),
                    navAndHorizontalCutout = navAndHorizontalCutout,
                    onNavigateBack = onNavigateBack,
                )
            }

            else -> {
                LazyColumn(
                    state = listState,
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .padding(top = innerPadding.calculateTopPadding())
                            .testTag("recent_captures_list"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding =
                        PaddingValues(
                            start = navAndHorizontalCutout.calculateLeftPadding(layoutDirection) + 16.dp,
                            end = navAndHorizontalCutout.calculateRightPadding(layoutDirection) + 16.dp,
                            top = 10.dp,
                            bottom = navAndHorizontalCutout.calculateBottomPadding() + 24.dp,
                        ),
                ) {
                    items(visibleSnaps, key = { it.id }) { item ->
                        CaptureSnapCard(
                            item = item,
                            isOpening = uiState.openingSnapId == item.id,
                            onOpenInEditor = { onOpenInEditor(item.id) },
                            onShare = { onShareSnap(item.id) },
                            onDelete = { onRequestDeleteSnap(item.id) },
                            modifier =
                                Modifier
                                    .widthIn(max = 640.dp)
                                    .fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CapturesEmptyState(
    innerTopPadding: androidx.compose.ui.unit.Dp,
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
                        .background(ObsidianElevated)
                        .border(1.dp, ShutterAmber.copy(alpha = 0.45f), CircleShape),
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
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(22.dp))
            Button(
                onClick = onNavigateBack,
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = ShutterAmber,
                        contentColor = Color(0xFF140B00),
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

@Composable
private fun CaptureSnapCard(
    item: CaptureCardUiModel,
    isOpening: Boolean,
    onOpenInEditor: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val platformContext = LocalPlatformContext.current
    val density = LocalDensity.current
    val thumbSizePx = remember(density) { with(density) { 64.dp.roundToPx() } }
    var imageFailed by remember(item.renderFile) { mutableStateOf(false) }
    var loadedRenderFileName by remember(item.renderFile) { mutableStateOf<String?>(null) }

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
    val annotationSummary =
        when {
            textSummary != null && sketchSummary != null ->
                stringResource(R.string.captures_annotation_summary_separator, textSummary, sketchSummary)
            textSummary != null -> textSummary
            sketchSummary != null -> sketchSummary
            else -> ""
        }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = ObsidianElevated),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.06f)),
        modifier =
            modifier
                .clip(RoundedCornerShape(16.dp))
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
                    .padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black)
                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                if (!imageFailed) {
                    AsyncImage(
                        model =
                            ImageRequest
                                .Builder(platformContext)
                                .data(item.renderFile)
                                .size(thumbSizePx)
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
                        tint = Color.White.copy(alpha = 0.25f),
                        modifier = Modifier.size(24.dp),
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
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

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
                    color = Color.White,
                )
                Text(
                    text = item.formattedTimestamp,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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

            Row(
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onShare,
                    modifier =
                        Modifier
                            .size(48.dp)
                            .testTag("share_snap_card_${item.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = stringResource(R.string.share_photo_cd),
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }

                IconButton(
                    onClick = onDelete,
                    modifier =
                        Modifier
                            .size(48.dp)
                            .testTag("delete_snap_card_${item.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = stringResource(R.string.delete_photo_cd),
                        tint = Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}
