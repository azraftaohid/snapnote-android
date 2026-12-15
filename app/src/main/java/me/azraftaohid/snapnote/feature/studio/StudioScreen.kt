package me.azraftaohid.snapnote.feature.studio

import android.content.ActivityNotFoundException
import android.content.Context
import android.view.HapticFeedbackConstants
import android.view.inputmethod.InputMethodManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import me.azraftaohid.snapnote.R
import me.azraftaohid.snapnote.core.designsystem.ObsidianBackground
import me.azraftaohid.snapnote.core.media.ShareIntentFactory
import me.azraftaohid.snapnote.core.model.ActiveAnnotationTool
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.NormalizedPoint
import me.azraftaohid.snapnote.core.model.TextBgStyle
import me.azraftaohid.snapnote.core.model.TextFontOption
import me.azraftaohid.snapnote.core.rendering.AnnotationRenderer
import me.azraftaohid.snapnote.core.rendering.FontProvider
import me.azraftaohid.snapnote.navigation.StudioKey
import java.io.File

@Composable
fun StudioRoute(
    key: StudioKey,
    annotationRenderer: AnnotationRenderer,
    fontProvider: FontProvider,
    shareIntentFactory: ShareIntentFactory,
    onNavigateBack: () -> Unit,
    onNavigateToCamera: () -> Unit,
    onOpenSettings: () -> Unit,
    onSnapSaved: (isNewSnap: Boolean) -> Unit,
    viewModel: StudioViewModel =
        hiltViewModel<StudioViewModel, StudioViewModel.Factory>(
            key = "studio_${key.draftId}",
        ) { factory ->
            factory.create(key)
        },
) {
    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val currentOnNavigateBack by rememberUpdatedState(onNavigateBack)
    val currentOnNavigateToCamera by rememberUpdatedState(onNavigateToCamera)
    val currentOnSnapSaved by rememberUpdatedState(onSnapSaved)
    val shareChooserTitle = stringResource(R.string.share_chooser_title)

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        viewModel.onStop()
    }

    // Studio-local BackHandler: block while saving/sharing, dismiss dialog, close active text edit,
    // show Discard dialog when dirty, or clean up unused draft before popping cleanly.
    BackHandler(enabled = true) {
        if (uiState.activeEditingTextId != null && !uiState.isSaving && !uiState.isSharing) {
            keyboardController?.hide()
        }
        viewModel.onBackPressed()
    }

    LaunchedEffect(uiState.pendingNavigation) {
        val navEvent = uiState.pendingNavigation ?: return@LaunchedEffect
        keyboardController?.hide()
        viewModel.onNavigationHandled()
        when (navEvent) {
            StudioNavigationEvent.POP_BACK -> currentOnNavigateBack()
            StudioNavigationEvent.POP_TO_CAMERA -> currentOnNavigateToCamera()
        }
    }

    LaunchedEffect(uiState.pendingSnapSavedNotification) {
        val isNewSnap = uiState.pendingSnapSavedNotification ?: return@LaunchedEffect
        viewModel.onSnapSavedNotificationHandled()
        currentOnSnapSaved(isNewSnap)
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

    StudioScreen(
        uiState = uiState,
        annotationRenderer = annotationRenderer,
        fontProvider = fontProvider,
        onRetake = {
            keyboardController?.hide()
            viewModel.onRetakeClicked()
        },
        onSelectTool = viewModel::onSelectTool,
        onAddNewTextAt = viewModel::onAddNewTextAt,
        onFocusTextOverlay = viewModel::onFocusTextOverlay,
        onUpdateActiveText = viewModel::onUpdateActiveText,
        onFinishTextEditing = viewModel::onFinishTextEditing,
        onDeleteTextOverlay = viewModel::onDeleteTextOverlay,
        onBeginTextTransform = viewModel::onBeginTextTransform,
        onMoveTextOverlay = viewModel::onMoveTextOverlay,
        onScaleTextOverlay = viewModel::onScaleTextOverlay,
        onUpdateTextDragState = viewModel::onUpdateTextDragState,
        onCompleteTextDrag = viewModel::onCompleteTextDrag,
        onCancelTextDrag = viewModel::onCancelTextDrag,
        onSelectTextColor = viewModel::onSelectTextColor,
        onSelectTextBgStyle = viewModel::onSelectTextBgStyle,
        onSelectTextFont = viewModel::onSelectTextFont,
        onChangeTextSize = viewModel::onChangeTextSize,
        onTextSizeChangeFinished = viewModel::onTextSizeChangeFinished,
        onSelectBrushType = viewModel::onSelectBrushType,
        onSelectBrushColor = viewModel::onSelectBrushColor,
        onChangeBrushWidth = viewModel::onChangeBrushWidth,
        onAddSketchStroke = viewModel::onAddSketchStroke,
        onUndo = viewModel::onUndo,
        onRedo = viewModel::onRedo,
        onClearAll = viewModel::onClearAllAnnotations,
        onSaveSnap = viewModel::onSaveSnap,
        onShareSnap = viewModel::onShareSnap,
        onOpenSettings = {
            keyboardController?.hide()
            onOpenSettings()
        },
        onDismissSavedBanner = viewModel::onDismissSavedBanner,
        onKeepEditing = viewModel::onKeepEditing,
        onConfirmDiscard = viewModel::onConfirmDiscard,
        onSnackbarHandled = viewModel::onSnackbarHandled,
    )
}

@Composable
fun StudioScreen(
    uiState: StudioUiState,
    annotationRenderer: AnnotationRenderer,
    fontProvider: FontProvider,
    onRetake: () -> Unit,
    onSelectTool: (ActiveAnnotationTool) -> Unit,
    onAddNewTextAt: (Float, Float) -> Unit,
    onFocusTextOverlay: (String) -> Unit,
    onUpdateActiveText: (String) -> Unit,
    onFinishTextEditing: () -> Unit,
    onDeleteTextOverlay: (String) -> Unit,
    onBeginTextTransform: (String) -> Unit,
    onMoveTextOverlay: (String, Float, Float) -> Unit,
    onScaleTextOverlay: (String, Float) -> Unit,
    onUpdateTextDragState: (String?, Boolean) -> Unit,
    onCompleteTextDrag: (String) -> Unit,
    onCancelTextDrag: (String) -> Unit,
    onSelectTextColor: (Int) -> Unit,
    onSelectTextBgStyle: (TextBgStyle) -> Unit,
    onSelectTextFont: (TextFontOption) -> Unit,
    onChangeTextSize: (Float) -> Unit,
    onTextSizeChangeFinished: () -> Unit,
    onSelectBrushType: (BrushType) -> Unit,
    onSelectBrushColor: (Int) -> Unit,
    onChangeBrushWidth: (Float) -> Unit,
    onAddSketchStroke: (List<NormalizedPoint>, Float, Float) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onClearAll: () -> Unit,
    onSaveSnap: () -> Unit,
    onShareSnap: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismissSavedBanner: () -> Unit,
    onKeepEditing: () -> Unit,
    onConfirmDiscard: () -> Unit,
    onSnackbarHandled: () -> Unit,
) {
    val context = LocalContext.current
    val localView = LocalView.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val snackbarHostState = remember { SnackbarHostState() }

    val loadFailedMsg = stringResource(R.string.studio_load_failed_snackbar)
    val saveFailedMsg = stringResource(R.string.studio_save_failed_snackbar)
    val draftSaveFailedMsg = stringResource(R.string.studio_draft_save_failed_snackbar)
    val shareFailedMsg = stringResource(R.string.studio_share_failed_snackbar)

    LaunchedEffect(uiState.snackbarEvent) {
        val event = uiState.snackbarEvent ?: return@LaunchedEffect
        val message =
            when (event) {
                StudioSnackbarEvent.LOAD_FAILED -> loadFailedMsg
                StudioSnackbarEvent.SAVE_FAILED -> saveFailedMsg
                StudioSnackbarEvent.DRAFT_SAVE_FAILED -> draftSaveFailedMsg
                StudioSnackbarEvent.SHARE_FAILED -> shareFailedMsg
            }
        snackbarHostState.currentSnackbarData?.dismiss()
        snackbarHostState.showSnackbar(
            message = message,
            duration = SnackbarDuration.Short,
        )
        onSnackbarHandled()
    }

    LaunchedEffect(uiState.activeEditingTextId, uiState.keyboardRequestToken) {
        if (uiState.activeEditingTextId != null && uiState.settings.autoShowKeyboardInTextMode) {
            delay(40)
            runCatching {
                focusRequester.requestFocus()
                keyboardController?.show()
                val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.showSoftInput(localView, InputMethodManager.SHOW_IMPLICIT)
            }
        }
    }

    LaunchedEffect(uiState.isDraggingOverTrash) {
        if (uiState.isDraggingOverTrash && uiState.settings.hapticFeedback) {
            localView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        }
    }

    LaunchedEffect(uiState.savedBannerVisible, uiState.saveConfirmation) {
        if (uiState.savedBannerVisible) {
            delay(SAVED_BANNER_AUTO_DISMISS_MS)
            onDismissSavedBanner()
        }
    }

    val liveDragPoints = remember { mutableStateListOf<NormalizedPoint>() }

    BoxWithConstraints(
        modifier =
            Modifier
                .fillMaxSize()
                .background(ObsidianBackground),
    ) {
        val isLandscapeLayout = maxWidth > maxHeight && maxHeight < 500.dp

        Column(modifier = Modifier.fillMaxSize()) {
            StudioTopBar(
                canUndo = uiState.canUndo,
                canRedo = uiState.canRedo,
                hasAnnotations = uiState.hasAnnotations,
                isLoading = uiState.isLoading,
                isSaving = uiState.isSaving,
                isSharing = uiState.isSharing,
                onRetake = {
                    keyboardController?.hide()
                    onRetake()
                },
                onUndo = onUndo,
                onRedo = onRedo,
                onShare = {
                    keyboardController?.hide()
                    onShareSnap()
                },
                onSave = {
                    keyboardController?.hide()
                    onSaveSnap()
                },
                onClearAll = onClearAll,
                onOpenSettings = onOpenSettings,
            )

            if (isLandscapeLayout) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .weight(1f),
                ) {
                    StudioCanvasStage(
                        uiState = uiState,
                        annotationRenderer = annotationRenderer,
                        fontProvider = fontProvider,
                        focusRequester = focusRequester,
                        snackbarHostState = snackbarHostState,
                        liveDragPoints = liveDragPoints,
                        onAddNewTextAt = onAddNewTextAt,
                        onFocusTextOverlay = onFocusTextOverlay,
                        onUpdateActiveText = onUpdateActiveText,
                        onFinishTextEditing = onFinishTextEditing,
                        onDeleteTextOverlay = onDeleteTextOverlay,
                        onBeginTextTransform = onBeginTextTransform,
                        onMoveTextOverlay = onMoveTextOverlay,
                        onScaleTextOverlay = onScaleTextOverlay,
                        onUpdateTextDragState = onUpdateTextDragState,
                        onCompleteTextDrag = onCompleteTextDrag,
                        onCancelTextDrag = onCancelTextDrag,
                        onAddSketchStroke = onAddSketchStroke,
                        onChangeTextSize = onChangeTextSize,
                        onTextSizeChangeFinished = onTextSizeChangeFinished,
                        onChangeBrushWidth = onChangeBrushWidth,
                        onDismissSavedBanner = onDismissSavedBanner,
                        modifier =
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .windowInsetsPadding(
                                    // Reverse landscape puts a 3-button nav bar on the start side; the side dock
                                    // only clears End, so the stage must clear Start (as CameraLandscapeLayout does).
                                    WindowInsets.navigationBars
                                        .only(WindowInsetsSides.Start)
                                        .union(WindowInsets.displayCutout.only(WindowInsetsSides.Start)),
                                ),
                    )

                    StudioSideToolDock(
                        uiState = uiState,
                        fontProvider = fontProvider,
                        onSelectTool = { tool ->
                            if (tool != ActiveAnnotationTool.TEXT) {
                                keyboardController?.hide()
                            }
                            onSelectTool(tool)
                        },
                        onAddNewText = { onAddNewTextAt(0.5f, 0.42f) },
                        onSelectTextColor = onSelectTextColor,
                        onSelectTextBgStyle = onSelectTextBgStyle,
                        onSelectTextFont = onSelectTextFont,
                        onSelectBrushType = onSelectBrushType,
                        onSelectBrushColor = onSelectBrushColor,
                    )
                }
            } else {
                StudioCanvasStage(
                    uiState = uiState,
                    annotationRenderer = annotationRenderer,
                    fontProvider = fontProvider,
                    focusRequester = focusRequester,
                    snackbarHostState = snackbarHostState,
                    liveDragPoints = liveDragPoints,
                    onAddNewTextAt = onAddNewTextAt,
                    onFocusTextOverlay = onFocusTextOverlay,
                    onUpdateActiveText = onUpdateActiveText,
                    onFinishTextEditing = onFinishTextEditing,
                    onDeleteTextOverlay = onDeleteTextOverlay,
                    onBeginTextTransform = onBeginTextTransform,
                    onMoveTextOverlay = onMoveTextOverlay,
                    onScaleTextOverlay = onScaleTextOverlay,
                    onUpdateTextDragState = onUpdateTextDragState,
                    onCompleteTextDrag = onCompleteTextDrag,
                    onCancelTextDrag = onCancelTextDrag,
                    onAddSketchStroke = onAddSketchStroke,
                    onChangeTextSize = onChangeTextSize,
                    onTextSizeChangeFinished = onTextSizeChangeFinished,
                    onChangeBrushWidth = onChangeBrushWidth,
                    onDismissSavedBanner = onDismissSavedBanner,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)),
                )

                StudioBottomToolDock(
                    uiState = uiState,
                    fontProvider = fontProvider,
                    onSelectTool = { tool ->
                        if (tool != ActiveAnnotationTool.TEXT) {
                            keyboardController?.hide()
                        }
                        onSelectTool(tool)
                    },
                    onAddNewText = { onAddNewTextAt(0.5f, 0.42f) },
                    onSelectTextColor = onSelectTextColor,
                    onSelectTextBgStyle = onSelectTextBgStyle,
                    onSelectTextFont = onSelectTextFont,
                    onSelectBrushType = onSelectBrushType,
                    onSelectBrushColor = onSelectBrushColor,
                )
            }
        }
    }

    if (uiState.showDiscardDialog) {
        StudioDiscardDialog(
            onKeepEditing = onKeepEditing,
            onConfirmDiscard = onConfirmDiscard,
        )
    }
}

private const val SAVED_BANNER_AUTO_DISMISS_MS: Long = 2_500L
