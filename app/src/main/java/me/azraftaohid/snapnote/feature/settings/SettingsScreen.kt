package me.azraftaohid.snapnote.feature.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.azraftaohid.snapnote.R
import me.azraftaohid.snapnote.core.data.backup.BackupScope
import me.azraftaohid.snapnote.core.data.backup.ImportMode
import me.azraftaohid.snapnote.core.designsystem.CoralAlert
import me.azraftaohid.snapnote.core.designsystem.ObsidianBackground
import me.azraftaohid.snapnote.core.designsystem.ObsidianElevated
import me.azraftaohid.snapnote.core.designsystem.ShutterAmber
import me.azraftaohid.snapnote.core.designsystem.StudioScreenHeader
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.CameraAspectRatio
import me.azraftaohid.snapnote.core.model.PostCaptureBehavior
import me.azraftaohid.snapnote.core.model.TextBgStyle
import me.azraftaohid.snapnote.core.model.TextFontOption

@Composable
fun SettingsRoute(
    onNavigateBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val exportConfigLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("application/zip"),
        ) { uri ->
            viewModel.onExportUriSelected(BackupScope.CONFIG, uri?.toString())
        }

    val exportFullLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("application/zip"),
        ) { uri ->
            viewModel.onExportUriSelected(BackupScope.FULL, uri?.toString())
        }

    val importLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument(),
        ) { uri ->
            viewModel.onImportUriSelected(uri?.toString())
        }

    SettingsScreen(
        uiState = uiState,
        onNavigateBack = onNavigateBack,
        onSelectPostCaptureBehavior = viewModel::onSelectPostCaptureBehavior,
        onToggleAutoKeyboard = viewModel::onToggleAutoKeyboard,
        onSelectDefaultTextBg = viewModel::onSelectDefaultTextBg,
        onSelectDefaultTextFont = viewModel::onSelectDefaultTextFont,
        onChangeDefaultTextSize = viewModel::onChangeDefaultTextSize,
        onSelectDefaultTextColor = viewModel::onSelectDefaultTextColor,
        onSelectDefaultBrushType = viewModel::onSelectDefaultBrushType,
        onSelectDefaultBrushColor = viewModel::onSelectDefaultBrushColor,
        onChangeDefaultBrushWidth = viewModel::onChangeDefaultBrushWidth,
        onSelectCameraAspectRatio = viewModel::onSelectCameraAspectRatio,
        onToggleTimestamp = viewModel::onToggleTimestamp,
        onToggleGrid = viewModel::onToggleGrid,
        onToggleHaptics = viewModel::onToggleHaptics,
        onToggleWorkflowHints = viewModel::onToggleWorkflowHints,
        onResetDefaults = viewModel::onResetDefaults,
        onClearAllSnaps = viewModel::onClearAllSnaps,
        onSnackbarHandled = viewModel::onSnackbarHandled,
        onExportSettings = {
            runCatching {
                exportConfigLauncher.launch(viewModel.suggestedFileName(BackupScope.CONFIG))
            }.onFailure {
                viewModel.onBackupLaunchFailed()
            }
        },
        onExportAll = {
            runCatching {
                exportFullLauncher.launch(viewModel.suggestedFileName(BackupScope.FULL))
            }.onFailure {
                viewModel.onBackupLaunchFailed()
            }
        },
        onImportBackup = {
            runCatching {
                importLauncher.launch(
                    arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"),
                )
            }.onFailure {
                viewModel.onBackupLaunchFailed()
            }
        },
        onImportModeSelected = viewModel::onImportModeSelected,
        onRestoreSettingsToggled = viewModel::onRestoreSettingsToggled,
        onImportConfirmed = viewModel::onImportConfirmed,
        onImportCancelled = viewModel::onImportCancelled,
        onReplaceAllConfirmed = viewModel::onReplaceAllConfirmed,
        onReplaceAllCancelled = viewModel::onReplaceAllCancelled,
        onBackupMessageHandled = viewModel::onBackupMessageHandled,
    )
}

@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    onNavigateBack: () -> Unit,
    onSelectPostCaptureBehavior: (PostCaptureBehavior) -> Unit,
    onToggleAutoKeyboard: (Boolean) -> Unit,
    onSelectDefaultTextBg: (TextBgStyle) -> Unit,
    onSelectDefaultTextFont: (TextFontOption) -> Unit,
    onChangeDefaultTextSize: (Float) -> Unit,
    onSelectDefaultTextColor: (Int) -> Unit,
    onSelectDefaultBrushType: (BrushType) -> Unit,
    onSelectDefaultBrushColor: (Int) -> Unit,
    onChangeDefaultBrushWidth: (Float) -> Unit,
    onSelectCameraAspectRatio: (CameraAspectRatio) -> Unit,
    onToggleTimestamp: (Boolean) -> Unit,
    onToggleGrid: (Boolean) -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onToggleWorkflowHints: (Boolean) -> Unit,
    onResetDefaults: () -> Unit,
    onClearAllSnaps: () -> Unit,
    onSnackbarHandled: () -> Unit,
    onExportSettings: () -> Unit = {},
    onExportAll: () -> Unit = {},
    onImportBackup: () -> Unit = {},
    onImportModeSelected: (ImportMode) -> Unit = {},
    onRestoreSettingsToggled: (Boolean) -> Unit = {},
    onImportConfirmed: () -> Unit = {},
    onImportCancelled: () -> Unit = {},
    onReplaceAllConfirmed: () -> Unit = {},
    onReplaceAllCancelled: () -> Unit = {},
    onBackupMessageHandled: () -> Unit = {},
) {
    val context = LocalContext.current
    val settings = uiState.settings
    var showResetDialog by rememberSaveable { mutableStateOf(false) }
    var showClearSnapsDialog by rememberSaveable { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    val restoredMessage = stringResource(R.string.settings_restored_snackbar)
    val clearedMessage = stringResource(R.string.clear_all_snaps_snackbar)
    val failedMessage = stringResource(R.string.settings_update_failed_snackbar)

    LaunchedEffect(uiState.snackbarEvent) {
        val event = uiState.snackbarEvent ?: return@LaunchedEffect
        val message =
            when (event) {
                SettingsSnackbarEvent.SETTINGS_RESTORED -> restoredMessage
                SettingsSnackbarEvent.SNAPS_CLEARED -> clearedMessage
                SettingsSnackbarEvent.UPDATE_FAILED -> failedMessage
            }
        snackbarHostState.currentSnackbarData?.dismiss()
        snackbarHostState.showSnackbar(
            message = message,
            duration = SnackbarDuration.Short,
        )
        onSnackbarHandled()
    }

    LaunchedEffect(uiState.backupMessage) {
        val backupMessage = uiState.backupMessage ?: return@LaunchedEffect
        val message = formatBackupMessage(context.resources, backupMessage)
        snackbarHostState.currentSnackbarData?.dismiss()
        snackbarHostState.showSnackbar(
            message = message,
            duration = SnackbarDuration.Short,
        )
        onBackupMessageHandled()
    }

    val navAndHorizontalCutout =
        WindowInsets.navigationBars
            .union(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .asPaddingValues()
    val layoutDirection = LocalLayoutDirection.current

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = ObsidianBackground,
        topBar = {
            StudioScreenHeader(
                title = stringResource(R.string.settings_title),
                subtitle = null,
                backContentDescription = stringResource(R.string.navigate_back),
                backButtonTestTag = "settings_back_button",
                onNavigateBack = onNavigateBack,
                modifier = Modifier.testTag("settings_header"),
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
                    containerColor = ObsidianElevated,
                    contentColor = Color.White,
                    actionColor = ShutterAmber,
                    shape = RoundedCornerShape(14.dp),
                )
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding())
                    .testTag("settings_list"),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding =
                PaddingValues(
                    start = 16.dp + navAndHorizontalCutout.calculateLeftPadding(layoutDirection),
                    end = 16.dp + navAndHorizontalCutout.calculateRightPadding(layoutDirection),
                    top = 8.dp,
                    bottom = navAndHorizontalCutout.calculateBottomPadding() + 24.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "section_after_capture") {
                AfterCaptureSection(
                    settings = settings,
                    onSelectPostCaptureBehavior = onSelectPostCaptureBehavior,
                    onToggleAutoKeyboard = onToggleAutoKeyboard,
                )
            }

            item(key = "section_text_defaults") {
                TextDefaultsSection(
                    settings = settings,
                    writeFailureCount = uiState.writeFailureCount,
                    onSelectDefaultTextBg = onSelectDefaultTextBg,
                    onSelectDefaultTextFont = onSelectDefaultTextFont,
                    onChangeDefaultTextSize = onChangeDefaultTextSize,
                    onSelectDefaultTextColor = onSelectDefaultTextColor,
                )
            }

            item(key = "section_sketch_defaults") {
                SketchDefaultsSection(
                    settings = settings,
                    writeFailureCount = uiState.writeFailureCount,
                    onSelectDefaultBrushType = onSelectDefaultBrushType,
                    onChangeDefaultBrushWidth = onChangeDefaultBrushWidth,
                    onSelectDefaultBrushColor = onSelectDefaultBrushColor,
                )
            }

            item(key = "section_camera_export") {
                CameraExportSection(
                    settings = settings,
                    onSelectCameraAspectRatio = onSelectCameraAspectRatio,
                    onToggleTimestamp = onToggleTimestamp,
                    onToggleGrid = onToggleGrid,
                    onToggleHaptics = onToggleHaptics,
                    onToggleWorkflowHints = onToggleWorkflowHints,
                )
            }

            item(key = "section_backup") {
                BackupSection(
                    operation = uiState.backupOperation,
                    isBusy = uiState.isBackupBusy,
                    onExportSettings = onExportSettings,
                    onExportAll = onExportAll,
                    onImportBackup = onImportBackup,
                )
            }

            item(key = "section_clear_snaps") {
                OutlinedButton(
                    onClick = { showClearSnapsDialog = true },
                    enabled = !uiState.isClearingSnaps && !uiState.isBackupBusy,
                    modifier =
                        Modifier
                            .widthIn(max = 640.dp)
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("clear_all_snaps_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, CoralAlert.copy(alpha = 0.4f)),
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteSweep,
                        contentDescription = null,
                        tint = CoralAlert,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.clear_all_snaps),
                        style = MaterialTheme.typography.labelLarge,
                        color = CoralAlert,
                    )
                }
            }

            item(key = "section_reset") {
                OutlinedButton(
                    onClick = { showResetDialog = true },
                    enabled = !uiState.isBackupBusy,
                    modifier =
                        Modifier
                            .widthIn(max = 640.dp)
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("reset_settings_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                ) {
                    Icon(
                        imageVector = Icons.Default.RestartAlt,
                        contentDescription = null,
                        tint = ShutterAmber,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.reset_to_defaults),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }

    if (showClearSnapsDialog) {
        SettingsConfirmDialog(
            title = stringResource(R.string.clear_all_snaps_dialog_title),
            message = stringResource(R.string.clear_all_snaps_dialog_message),
            cancelLabel = stringResource(R.string.cancel_action),
            confirmLabel = stringResource(R.string.clear_all_snaps_confirm_action),
            confirmColor = CoralAlert,
            cancelTestTag = "cancel_clear_all_snaps_button",
            confirmTestTag = "confirm_clear_all_snaps_button",
            onDismiss = { showClearSnapsDialog = false },
            onConfirm = {
                showClearSnapsDialog = false
                onClearAllSnaps()
            },
        )
    }

    if (showResetDialog) {
        SettingsConfirmDialog(
            title = stringResource(R.string.reset_settings_dialog_title),
            message = stringResource(R.string.reset_settings_dialog_message),
            cancelLabel = stringResource(R.string.cancel_action),
            confirmLabel = stringResource(R.string.reset_confirm_action),
            confirmColor = ShutterAmber,
            cancelTestTag = "cancel_reset_settings_button",
            confirmTestTag = "confirm_reset_settings_button",
            onDismiss = { showResetDialog = false },
            onConfirm = {
                showResetDialog = false
                onResetDefaults()
            },
        )
    }

    BackupImportDialogs(
        operation = uiState.backupOperation,
        importMode = uiState.importMode,
        restoreSettings = uiState.restoreSettings,
        showReplaceAllConfirm = uiState.showReplaceAllConfirm,
        isSubmittingImport = uiState.isSubmittingImport,
        onImportModeSelected = onImportModeSelected,
        onRestoreSettingsToggled = onRestoreSettingsToggled,
        onImportConfirmed = onImportConfirmed,
        onImportCancelled = onImportCancelled,
        onReplaceAllConfirmed = onReplaceAllConfirmed,
        onReplaceAllCancelled = onReplaceAllCancelled,
    )
}
