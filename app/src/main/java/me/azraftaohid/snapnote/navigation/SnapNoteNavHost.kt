package me.azraftaohid.snapnote.navigation

import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import me.azraftaohid.snapnote.core.media.ShareIntentFactory
import me.azraftaohid.snapnote.core.rendering.AnnotationRenderer
import me.azraftaohid.snapnote.core.rendering.FontProvider
import me.azraftaohid.snapnote.feature.camera.CameraPreviewSurfaceConnector
import me.azraftaohid.snapnote.feature.camera.CameraRoute
import me.azraftaohid.snapnote.feature.captures.CapturesRoute
import me.azraftaohid.snapnote.feature.settings.SettingsRoute
import me.azraftaohid.snapnote.feature.studio.StudioRoute

@Composable
fun SnapNoteNavHost(
    cameraSurfaceConnector: CameraPreviewSurfaceConnector,
    annotationRenderer: AnnotationRenderer,
    fontProvider: FontProvider,
    shareIntentFactory: ShareIntentFactory,
    backStack: NavBackStack<NavKey> = rememberNavBackStack(CameraKey),
) {
    val recentCapturesListState = rememberLazyListState()
    val recentCapturesGridState = rememberLazyGridState()
    var pendingGalleryScrollToTop by rememberSaveable { mutableStateOf(false) }
    val currentTop = backStack.lastOrNull()

    LaunchedEffect(currentTop, pendingGalleryScrollToTop) {
        if (currentTop is CapturesKey && pendingGalleryScrollToTop) {
            recentCapturesGridState.scrollToItem(0, 0)
            recentCapturesListState.scrollToItem(0, 0)
            pendingGalleryScrollToTop = false
        }
    }

    val openSettings: () -> Unit = {
        if (backStack.lastOrNull() != SettingsKey) {
            backStack.add(SettingsKey)
        }
    }

    val popTopEntry: () -> Unit = {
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
                            if (backStack.lastOrNull() != CapturesKey) {
                                backStack.add(CapturesKey)
                            }
                        },
                    )
                }

                entry<CapturesKey> {
                    CapturesRoute(
                        listState = recentCapturesListState,
                        gridState = recentCapturesGridState,
                        shareIntentFactory = shareIntentFactory,
                        onNavigateBack = popTopEntry,
                        onOpenStudio = { draftId, snapId ->
                            backStack.add(
                                StudioKey(
                                    draftId = draftId,
                                    snapId = snapId,
                                ),
                            )
                        },
                    )
                }

                entry<StudioKey> { key ->
                    StudioRoute(
                        key = key,
                        annotationRenderer = annotationRenderer,
                        fontProvider = fontProvider,
                        shareIntentFactory = shareIntentFactory,
                        onNavigateBack = popTopEntry,
                        onNavigateToCamera = popToCamera,
                        onOpenSettings = openSettings,
                        onSnapSaved = { isNewSnap ->
                            if (isNewSnap) {
                                pendingGalleryScrollToTop = true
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
