package me.azraftaohid.snapnote.navigation

import android.content.Intent
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import me.azraftaohid.snapnote.core.rendering.AnnotationRenderer
import me.azraftaohid.snapnote.core.rendering.FontProvider
import me.azraftaohid.snapnote.feature.camera.CameraPreviewSurfaceConnector
import me.azraftaohid.snapnote.feature.camera.CameraRoute
import me.azraftaohid.snapnote.feature.settings.SettingsRoute
import me.azraftaohid.snapnote.feature.studio.StudioRoute
import me.azraftaohid.snapnote.ui.RecentCapturesScreen
import me.azraftaohid.snapnote.ui.SnapNoteViewModel

@Composable
fun SnapNoteNavHost(
    cameraSurfaceConnector: CameraPreviewSurfaceConnector,
    annotationRenderer: AnnotationRenderer,
    fontProvider: FontProvider,
    backStack: NavBackStack<NavKey> = rememberNavBackStack(CameraKey),
    legacyViewModel: SnapNoteViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val uiState by legacyViewModel.uiState.collectAsStateWithLifecycle()
    val savedSnaps by legacyViewModel.savedSnaps.collectAsStateWithLifecycle()
    val isSnapsLoaded by legacyViewModel.isSnapsLoaded.collectAsStateWithLifecycle()

    val recentCapturesListState = rememberLazyListState()
    val currentTop = backStack.lastOrNull()

    LaunchedEffect(currentTop, uiState.pendingGalleryScrollToTop) {
        if (currentTop is CapturesKey && uiState.pendingGalleryScrollToTop) {
            recentCapturesListState.scrollToItem(0, 0)
            legacyViewModel.consumeGalleryScrollToTop()
        }
    }

    val openSettings: () -> Unit = {
        if (backStack.lastOrNull() != SettingsKey) {
            backStack.add(SettingsKey)
        }
    }

    val popTopEntry: () -> Unit = {
        if (backStack.lastOrNull() is CapturesKey) {
            legacyViewModel.closeRecentCaptures()
        }
        if (backStack.size > 1) {
            backStack.removeAt(backStack.lastIndex)
        }
    }

    val popToCamera: () -> Unit = {
        while (backStack.size > 1 && backStack.last() != CameraKey) {
            backStack.removeAt(backStack.lastIndex)
        }
    }

    NavDisplay(
        backStack = backStack,
        onBack = popTopEntry,
        entryDecorators =
            listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator(),
            ),
        entryProvider =
            entryProvider {
                entry<CameraKey> {
                    CameraRoute(
                        surfaceConnector = cameraSurfaceConnector,
                        onOpenStudio = { draftId ->
                            backStack.add(StudioKey(draftId = draftId))
                        },
                        onOpenSettings = openSettings,
                        onOpenRecentCaptures = {
                            legacyViewModel.openRecentCaptures()
                            if (backStack.lastOrNull() != CapturesKey) {
                                backStack.add(CapturesKey)
                            }
                        },
                    )
                }

                entry<CapturesKey> {
                    RecentCapturesScreen(
                        savedSnaps = savedSnaps,
                        isSnapsLoaded = isSnapsLoaded,
                        pendingDeleteSnap = uiState.pendingDeleteSnap,
                        openingSnapId = uiState.openingSnapId,
                        galleryErrorMessage = uiState.galleryErrorMessage,
                        listState = recentCapturesListState,
                        onGetCachedThumbnail = { filePath -> legacyViewModel.getCachedThumbnail(filePath) },
                        onLoadThumbnail = { filePath -> legacyViewModel.loadThumbnail(filePath) },
                        onNavigateBack = popTopEntry,
                        onOpenInEditor = { item ->
                            legacyViewModel.prepareDraftForSavedSnap(item) { draftId, snapId ->
                                backStack.add(
                                    StudioKey(
                                        draftId = draftId,
                                        snapId = snapId,
                                    ),
                                )
                            }
                        },
                        onShareSnap = { item ->
                            legacyViewModel.shareExistingSnap(item) { shareIntent ->
                                runCatching {
                                    context.startActivity(
                                        Intent.createChooser(shareIntent, "Share Annotated Photo"),
                                    )
                                }
                            }
                        },
                        onRequestDeleteSnap = { item -> legacyViewModel.requestDeleteSnap(item) },
                        onUndoDelete = { legacyViewModel.undoPendingDelete() },
                        onCommitDelete = { legacyViewModel.commitPendingDelete() },
                        onDismissGalleryError = { legacyViewModel.dismissGalleryError() },
                    )
                }

                entry<StudioKey> { key ->
                    StudioRoute(
                        key = key,
                        annotationRenderer = annotationRenderer,
                        fontProvider = fontProvider,
                        onNavigateBack = popTopEntry,
                        onNavigateToCamera = popToCamera,
                        onOpenSettings = openSettings,
                        onSnapSaved = { isNewSnap ->
                            if (isNewSnap) {
                                legacyViewModel.markNewSnapSaved()
                            }
                        },
                    )
                }

                entry<SettingsKey> {
                    SettingsRoute(onNavigateBack = popTopEntry)
                }
            },
    )
}
