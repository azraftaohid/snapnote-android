package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.AnnotationStudioScreen
import com.example.ui.CameraViewfinderScreen
import com.example.ui.RecentSnapsBottomSheet
import com.example.ui.SnapNoteViewModel
import com.example.ui.WorkspaceStage
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.ObsidianBackground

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
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val settings by viewModel.settingsState.collectAsStateWithLifecycle()
    val savedSnaps by viewModel.savedSnaps.collectAsStateWithLifecycle()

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
                    useStudioBackdrop = uiState.useStudioBackdropInViewfinder,
                    savedSnaps = savedSnaps,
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
                    onToggleStudioBackdrop = {
                        viewModel.toggleStudioBackdropInViewfinder()
                    },
                    onOpenRecentDrawer = {
                        viewModel.setRecentDrawerOpen(true)
                    }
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

    if (uiState.isRecentDrawerOpen) {
        RecentSnapsBottomSheet(
            savedSnaps = savedSnaps,
            onLoadThumbnail = { filePath -> viewModel.loadThumbnail(filePath) },
            onDismiss = { viewModel.setRecentDrawerOpen(false) },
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
            onDeleteSnap = { id -> viewModel.deleteSavedSnap(id) }
        )
    }
}
