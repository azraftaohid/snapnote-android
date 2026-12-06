package me.azraftaohid.snapnote.feature.captures

import android.content.ActivityNotFoundException
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.azraftaohid.snapnote.R
import me.azraftaohid.snapnote.core.designsystem.ObsidianBackground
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
        if (launched) {
            viewModel.onShareHandled()
        } else {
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
    val undoSnackbarHostState = remember { SnackbarHostState() }
    val errorSnackbarHostState = remember { SnackbarHostState() }
    val currentOnUndoDelete by rememberUpdatedState(onUndoDelete)
    val currentOnCommitDelete by rememberUpdatedState(onCommitDelete)
    val currentOnSnackbarHandled by rememberUpdatedState(onSnackbarHandled)
    val deleteMessage = stringResource(R.string.snap_deleted_snackbar)
    val undoLabel = stringResource(R.string.undo_delete_action)
    val openFailedMessage = stringResource(R.string.error_open_snap_failed)
    val shareFailedMessage = stringResource(R.string.captures_share_failed_snackbar)
    val deleteFailedMessage = stringResource(R.string.captures_delete_failed_snackbar)

    val visibleSnaps = uiState.visibleSnaps

    LaunchedEffect(uiState.pendingDelete?.triggerToken) {
        if (uiState.pendingDelete != null) {
            undoSnackbarHostState.currentSnackbarData?.dismiss()
            val result =
                undoSnackbarHostState.showSnackbar(
                    message = deleteMessage,
                    actionLabel = undoLabel,
                    duration = SnackbarDuration.Short,
                )
            if (result == SnackbarResult.ActionPerformed) {
                currentOnUndoDelete()
            } else {
                currentOnCommitDelete()
            }
        } else {
            undoSnackbarHostState.currentSnackbarData?.dismiss()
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
        errorSnackbarHostState.currentSnackbarData?.dismiss()
        errorSnackbarHostState.showSnackbar(
            message = message,
            duration = SnackbarDuration.Short,
        )
        currentOnSnackbarHandled()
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
            Column(
                modifier =
                    Modifier.padding(
                        start = navAndHorizontalCutout.calculateLeftPadding(layoutDirection),
                        end = navAndHorizontalCutout.calculateRightPadding(layoutDirection),
                        bottom = navAndHorizontalCutout.calculateBottomPadding() + 8.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SnackbarHost(hostState = errorSnackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = ObsidianSurface,
                        contentColor = Color.White,
                        actionColor = ShutterAmber,
                        shape = RoundedCornerShape(14.dp),
                    )
                }
                SnackbarHost(hostState = undoSnackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = ObsidianSurface,
                        contentColor = Color.White,
                        actionColor = ShutterAmber,
                        shape = RoundedCornerShape(14.dp),
                    )
                }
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
