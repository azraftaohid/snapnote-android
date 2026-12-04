package me.azraftaohid.snapnote

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dagger.hilt.android.AndroidEntryPoint
import me.azraftaohid.snapnote.ui.AnnotationStudioScreen
import me.azraftaohid.snapnote.ui.CameraViewfinderScreen
import me.azraftaohid.snapnote.ui.RecentCapturesScreen
import me.azraftaohid.snapnote.ui.SnapNoteViewModel
import me.azraftaohid.snapnote.ui.WorkspaceStage
import me.azraftaohid.snapnote.ui.theme.MyApplicationTheme
import me.azraftaohid.snapnote.ui.theme.ObsidianBackground

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = ObsidianBackground
                ) {
                    SnapNoteAppRoot()
                }
            }
        }
    }
}

@Composable
fun SnapNoteAppRoot(
    viewModel: SnapNoteViewModel = viewModel()
) {
    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val settings by viewModel.settingsState.collectAsStateWithLifecycle()
    val savedSnaps by viewModel.savedSnaps.collectAsStateWithLifecycle()
    val isSnapsLoaded by viewModel.isSnapsLoaded.collectAsStateWithLifecycle()

    // Hoisted above Crossfade so returning from re-editing a saved snap preserves gallery scroll position
    val recentCapturesListState = rememberLazyListState()

    // Reset gallery scroll to top only after a newly captured or imported snap has been saved
    LaunchedEffect(uiState.stage, uiState.pendingGalleryScrollToTop) {
        if (uiState.stage == WorkspaceStage.RECENT_CAPTURES && uiState.pendingGalleryScrollToTop) {
            recentCapturesListState.scrollToItem(0, 0)
            viewModel.consumeGalleryScrollToTop()
        }
    }

    // Centralized stage-guarded BackHandler prevents Crossfade transition overlap bugs
    BackHandler(enabled = uiState.stage != WorkspaceStage.CAMERA_VIEWFINDER) {
        when (uiState.stage) {
            WorkspaceStage.RECENT_CAPTURES -> {
                viewModel.closeRecentCaptures()
            }
            WorkspaceStage.ANNOTATION_STUDIO -> {
                if (uiState.activeEditingTextId != null) {
                    keyboardController?.hide()
                    viewModel.finishActiveTextEditing()
                } else {
                    keyboardController?.hide()
                    viewModel.returnFromAnnotationStudio()
                }
            }
            WorkspaceStage.CAMERA_VIEWFINDER -> Unit
        }
    }

    val launchSettingsActivity = {
        val intent = Intent(context, SettingsActivity::class.java)
        context.startActivity(intent)
    }

    Crossfade(
        targetState = uiState.stage,
        animationSpec = tween(durationMillis = 180),
        label = "workspace_stage_transition"
    ) { stage ->
        when (stage) {
            WorkspaceStage.CAMERA_VIEWFINDER -> {
                CameraViewfinderScreen(
                    settings = settings,
                    studioSampleBitmap = viewModel.studioSampleBitmap,
                    savedSnaps = savedSnaps,
                    lensFacing = uiState.lensFacing,
                    flashMode = uiState.flashMode,
                    zoomRatio = uiState.zoomRatio,
                    hasRequestedCameraPermission = uiState.hasRequestedCameraPermission,
                    onToggleLens = { viewModel.toggleCameraLens() },
                    onCycleFlashMode = { viewModel.cycleFlashMode() },
                    onCycleAspectRatio = { viewModel.cycleCameraAspectRatio() },
                    onSelectZoom = { zoom -> viewModel.setZoomRatio(zoom) },
                    onCameraPermissionRequested = { viewModel.markCameraPermissionRequested() },
                    onFrameCaptured = { bitmap ->
                        viewModel.onFrameCaptured(bitmap)
                    },
                    onImportUri = { uri ->
                        viewModel.importPhotoFromUri(uri)
                    },
                    onOpenSettings = launchSettingsActivity,
                    onCyclePostCaptureMode = {
                        viewModel.cyclePostCaptureBehaviorQuickly()
                    },
                    onOpenRecentCaptures = {
                        viewModel.openRecentCaptures()
                    }
                )
            }

            WorkspaceStage.RECENT_CAPTURES -> {
                RecentCapturesScreen(
                    savedSnaps = savedSnaps,
                    isSnapsLoaded = isSnapsLoaded,
                    pendingDeleteSnap = uiState.pendingDeleteSnap,
                    openingSnapId = uiState.openingSnapId,
                    galleryErrorMessage = uiState.galleryErrorMessage,
                    listState = recentCapturesListState,
                    onGetCachedThumbnail = { filePath -> viewModel.getCachedThumbnail(filePath) },
                    onLoadThumbnail = { filePath -> viewModel.loadThumbnail(filePath) },
                    onNavigateBack = { viewModel.closeRecentCaptures() },
                    onOpenInEditor = { item -> viewModel.loadSavedSnapIntoEditor(item) },
                    onShareSnap = { item ->
                        viewModel.shareExistingSnap(item) { shareIntent ->
                            runCatching {
                                context.startActivity(
                                    Intent.createChooser(shareIntent, "Share Annotated Photo")
                                )
                            }
                        }
                    },
                    onRequestDeleteSnap = { item -> viewModel.requestDeleteSnap(item) },
                    onUndoDelete = { viewModel.undoPendingDelete() },
                    onCommitDelete = { viewModel.commitPendingDelete() },
                    onDismissGalleryError = { viewModel.dismissGalleryError() }
                )
            }

            WorkspaceStage.ANNOTATION_STUDIO -> {
                AnnotationStudioScreen(
                    uiState = uiState,
                    settings = settings,
                    onRetake = { viewModel.returnToCamera() },
                    onSelectTool = { viewModel.selectTool(it) },
                    onAddNewTextAt = { x, y -> viewModel.addNewTextOverlayAt(x, y) },
                    onFocusTextOverlay = { id -> viewModel.focusExistingTextOverlay(id) },
                    onUpdateActiveText = { text -> viewModel.updateActiveTextContent(text) },
                    onFinishTextEditing = { viewModel.finishActiveTextEditing() },
                    onDeleteTextOverlay = { id -> viewModel.deleteTextOverlay(id) },
                    onMoveTextOverlay = { id, dx, dy -> viewModel.moveTextOverlay(id, dx, dy) },
                    onScaleTextOverlay = { id, zoom -> viewModel.scaleTextOverlay(id, zoom) },
                    onUpdateTextDragState = { id, overTrash -> viewModel.updateTextDragState(id, overTrash) },
                    onCompleteTextDrag = { id -> viewModel.completeTextDrag(id) },
                    onSelectTextColor = { color -> viewModel.setTextColor(color) },
                    onSelectTextBgStyle = { bg -> viewModel.setTextBgStyle(bg) },
                    onSelectTextFont = { font -> viewModel.setTextFontOption(font) },
                    onChangeTextSize = { size -> viewModel.setTextSizeSp(size) },
                    onSelectBrushType = { brush -> viewModel.setBrushType(brush) },
                    onSelectBrushColor = { color -> viewModel.setBrushColor(color) },
                    onChangeBrushWidth = { width -> viewModel.setBrushWidthDp(width) },
                    onAddSketchStroke = { pts -> viewModel.addSketchStroke(pts) },
                    onUndo = { viewModel.undo() },
                    onRedo = { viewModel.redo() },
                    onClearAll = { viewModel.clearAllAnnotations() },
                    onSaveSnap = { viewModel.saveAnnotatedSnap() },
                    onShareSnap = {
                        viewModel.saveAndShareAnnotatedSnap { shareIntent ->
                            runCatching {
                                context.startActivity(
                                    Intent.createChooser(shareIntent, "Share Annotated Photo")
                                )
                            }
                        }
                    },
                    onOpenSettings = launchSettingsActivity,
                    onDismissSavedMessage = { viewModel.dismissSavedMessage() }
                )
            }
        }
    }
}
