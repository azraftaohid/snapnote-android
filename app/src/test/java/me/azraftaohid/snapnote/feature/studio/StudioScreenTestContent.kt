package me.azraftaohid.snapnote.feature.studio

import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import me.azraftaohid.snapnote.core.rendering.AnnotationRenderer
import me.azraftaohid.snapnote.core.rendering.FontProvider

/** Callbacks a test cares about; everything else on [StudioScreen] is a no-op. */
internal class StudioScreenTestCallbacks {
    val clicks = mutableListOf<String>()
}

/** Stateless [StudioScreen] with no-op callbacks, recording top-bar clicks into [callbacks]. */
@Composable
internal fun StudioScreenForTest(
    uiState: StudioUiState,
    annotationRenderer: AnnotationRenderer,
    fontProvider: FontProvider,
    callbacks: StudioScreenTestCallbacks = StudioScreenTestCallbacks(),
) {
    StudioScreen(
        uiState = uiState,
        annotationRenderer = annotationRenderer,
        fontProvider = fontProvider,
        onRetake = { callbacks.clicks += "retake" },
        onSelectTool = {},
        onAddNewTextAt = { _, _ -> callbacks.clicks += "stage_add_text" },
        onFocusTextOverlay = {},
        onUpdateActiveText = {},
        onFinishTextEditing = { callbacks.clicks += "stage_finish_editing" },
        onDeleteTextOverlay = {},
        onBeginTextTransform = {},
        onMoveTextOverlay = { _, _, _ -> },
        onScaleTextOverlay = { _, _ -> },
        onUpdateTextDragState = { _, _ -> },
        onCompleteTextDrag = {},
        onCancelTextDrag = {},
        onSelectTextColor = {},
        onSelectTextBgStyle = {},
        onSelectTextFont = {},
        onChangeTextSize = {},
        onTextSizeChangeFinished = {},
        onSelectBrushType = {},
        onSelectBrushColor = {},
        onChangeBrushWidth = {},
        onAddSketchStroke = { _, _, _ -> },
        onUndo = { callbacks.clicks += "undo" },
        onRedo = { callbacks.clicks += "redo" },
        onClearAll = {},
        onSaveSnap = { callbacks.clicks += "save" },
        onShareSnap = { callbacks.clicks += "share" },
        onOpenSettings = {},
        onDismissSavedBanner = {},
        onKeepEditing = {},
        onConfirmDiscard = {},
        onSnackbarHandled = {},
    )
}

/** Dispatches synthetic window insets to the activity's ComposeView (as CapturesHeaderInsetsTest does). */
internal fun ComponentActivity.dispatchTestInsets(
    navigationBars: Insets = Insets.NONE,
    ime: Insets = Insets.NONE,
) {
    val insets =
        WindowInsetsCompat
            .Builder()
            .setInsets(WindowInsetsCompat.Type.navigationBars(), navigationBars)
            .setInsets(WindowInsetsCompat.Type.ime(), ime)
            .setVisible(WindowInsetsCompat.Type.ime(), ime != Insets.NONE)
            .build()
    val composeView: View = findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
    ViewCompat.dispatchApplyWindowInsets(composeView, insets)
}
