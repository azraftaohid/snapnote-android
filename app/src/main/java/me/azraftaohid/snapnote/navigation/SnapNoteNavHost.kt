package me.azraftaohid.snapnote.navigation

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import me.azraftaohid.snapnote.feature.settings.SettingsRoute
import me.azraftaohid.snapnote.ui.AnnotationStudioScreen
import me.azraftaohid.snapnote.ui.CameraViewfinderScreen
import me.azraftaohid.snapnote.ui.RecentCapturesScreen
import me.azraftaohid.snapnote.ui.SnapNoteViewModel
import java.util.UUID

@Composable
fun SnapNoteNavHost(
    backStack: NavBackStack<NavKey> = rememberNavBackStack(CameraKey),
    legacyViewModel: SnapNoteViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val uiState by legacyViewModel.uiState.collectAsStateWithLifecycle()
    val settings by legacyViewModel.settingsState.collectAsStateWithLifecycle()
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
        when (backStack.lastOrNull()) {
            is CapturesKey -> legacyViewModel.closeRecentCaptures()
            is StudioKey -> {
                keyboardController?.hide()
                legacyViewModel.returnFromAnnotationStudio()
            }
            else -> Unit
        }
        if (backStack.size > 1) {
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
                    CameraViewfinderScreen(
                        settings = settings,
                        studioSampleBitmap = legacyViewModel.studioSampleBitmap,
                        savedSnaps = savedSnaps,
                        lensFacing = uiState.lensFacing,
                        flashMode = uiState.flashMode,
                        zoomRatio = uiState.zoomRatio,
                        hasRequestedCameraPermission = uiState.hasRequestedCameraPermission,
                        onToggleLens = { legacyViewModel.toggleCameraLens() },
                        onCycleFlashMode = { legacyViewModel.cycleFlashMode() },
                        onCycleAspectRatio = { legacyViewModel.cycleCameraAspectRatio() },
                        onSelectZoom = { zoom -> legacyViewModel.setZoomRatio(zoom) },
                        onCameraPermissionRequested = { legacyViewModel.markCameraPermissionRequested() },
                        onFrameCaptured = { bitmap ->
                            legacyViewModel.onFrameCaptured(bitmap)
                            backStack.add(StudioKey(draftId = UUID.randomUUID().toString()))
                        },
                        onImportUri = { uri ->
                            legacyViewModel.importPhotoFromUri(uri) {
                                backStack.add(StudioKey(draftId = UUID.randomUUID().toString()))
                            }
                        },
                        onOpenSettings = openSettings,
                        onCyclePostCaptureMode = { legacyViewModel.cyclePostCaptureBehaviorQuickly() },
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
                            legacyViewModel.loadSavedSnapIntoEditor(item) {
                                backStack.add(
                                    StudioKey(
                                        draftId = UUID.randomUUID().toString(),
                                        snapId = item.id,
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

                entry<StudioKey> {
                    // Temporary Back handler for legacy Studio's active text-edit dismiss (replaced in P5).
                    BackHandler(enabled = uiState.activeEditingTextId != null) {
                        keyboardController?.hide()
                        legacyViewModel.finishActiveTextEditing()
                    }

                    AnnotationStudioScreen(
                        uiState = uiState,
                        settings = settings,
                        onRetake = {
                            keyboardController?.hide()
                            legacyViewModel.returnToCamera()
                            while (backStack.size > 1 && backStack.last() != CameraKey) {
                                backStack.removeAt(backStack.lastIndex)
                            }
                        },
                        onSelectTool = { legacyViewModel.selectTool(it) },
                        onAddNewTextAt = { x, y -> legacyViewModel.addNewTextOverlayAt(x, y) },
                        onFocusTextOverlay = { id -> legacyViewModel.focusExistingTextOverlay(id) },
                        onUpdateActiveText = { text -> legacyViewModel.updateActiveTextContent(text) },
                        onFinishTextEditing = { legacyViewModel.finishActiveTextEditing() },
                        onDeleteTextOverlay = { id -> legacyViewModel.deleteTextOverlay(id) },
                        onMoveTextOverlay = { id, dx, dy -> legacyViewModel.moveTextOverlay(id, dx, dy) },
                        onScaleTextOverlay = { id, zoom -> legacyViewModel.scaleTextOverlay(id, zoom) },
                        onUpdateTextDragState = { id, overTrash ->
                            legacyViewModel.updateTextDragState(id, overTrash)
                        },
                        onCompleteTextDrag = { id -> legacyViewModel.completeTextDrag(id) },
                        onSelectTextColor = { color -> legacyViewModel.setTextColor(color) },
                        onSelectTextBgStyle = { bg -> legacyViewModel.setTextBgStyle(bg) },
                        onSelectTextFont = { font -> legacyViewModel.setTextFontOption(font) },
                        onChangeTextSize = { size -> legacyViewModel.setTextSizeSp(size) },
                        onSelectBrushType = { brush -> legacyViewModel.setBrushType(brush) },
                        onSelectBrushColor = { color -> legacyViewModel.setBrushColor(color) },
                        onChangeBrushWidth = { width -> legacyViewModel.setBrushWidthDp(width) },
                        onAddSketchStroke = { pts -> legacyViewModel.addSketchStroke(pts) },
                        onUndo = { legacyViewModel.undo() },
                        onRedo = { legacyViewModel.redo() },
                        onClearAll = { legacyViewModel.clearAllAnnotations() },
                        onSaveSnap = { legacyViewModel.saveAnnotatedSnap() },
                        onShareSnap = {
                            legacyViewModel.saveAndShareAnnotatedSnap { shareIntent ->
                                runCatching {
                                    context.startActivity(
                                        Intent.createChooser(shareIntent, "Share Annotated Photo"),
                                    )
                                }
                            }
                        },
                        onOpenSettings = openSettings,
                        onDismissSavedMessage = { legacyViewModel.dismissSavedMessage() },
                    )
                }

                entry<SettingsKey> {
                    SettingsRoute(onNavigateBack = popTopEntry)
                }
            },
    )
}
