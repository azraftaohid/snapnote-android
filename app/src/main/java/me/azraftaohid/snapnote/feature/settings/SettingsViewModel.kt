package me.azraftaohid.snapnote.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.azraftaohid.snapnote.core.common.AppResult
import me.azraftaohid.snapnote.core.common.ApplicationScope
import me.azraftaohid.snapnote.core.common.IoDispatcher
import me.azraftaohid.snapnote.core.data.SettingsRepository
import me.azraftaohid.snapnote.core.data.SnapRepository
import me.azraftaohid.snapnote.core.data.backup.BackupError
import me.azraftaohid.snapnote.core.data.backup.BackupOperation
import me.azraftaohid.snapnote.core.data.backup.BackupOutcome
import me.azraftaohid.snapnote.core.data.backup.BackupRepository
import me.azraftaohid.snapnote.core.data.backup.BackupScope
import me.azraftaohid.snapnote.core.data.backup.ImportMode
import me.azraftaohid.snapnote.core.data.backup.ImportOptions
import me.azraftaohid.snapnote.core.data.backup.ImportResult
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.CameraAspectRatio
import me.azraftaohid.snapnote.core.model.PostCaptureBehavior
import me.azraftaohid.snapnote.core.model.TextBgStyle
import me.azraftaohid.snapnote.core.model.TextFontOption
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel
    @Inject
    constructor(
        private val settingsRepository: SettingsRepository,
        private val snapRepository: SnapRepository,
        private val backupRepository: BackupRepository,
        @param:ApplicationScope private val appScope: CoroutineScope,
        @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) : ViewModel() {
        private val localState = MutableStateFlow(LocalSettingsState())

        val uiState: StateFlow<SettingsUiState> =
            combine(
                settingsRepository.settings,
                localState,
                backupRepository.operation,
                backupRepository.outcome,
            ) { settings, local, backupOp, backupOutcome ->
                SettingsUiState(
                    settings = settings,
                    isClearingSnaps = local.isClearingSnaps,
                    snackbarEvent = local.snackbarEvent,
                    writeFailureCount = local.writeFailureCount,
                    backupOperation = backupOp,
                    importMode = local.importMode,
                    restoreSettings = local.restoreSettings,
                    showReplaceAllConfirm =
                        local.showReplaceAllConfirm &&
                            !local.isSubmittingImport &&
                            backupOp is BackupOperation.AwaitingConfirm,
                    isSubmittingImport = local.isSubmittingImport,
                    backupMessage = local.localBackupMessage ?: backupOutcome?.toBackupMessage(),
                )
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue =
                    SettingsUiState(
                        backupOperation = backupRepository.operation.value,
                        backupMessage = backupRepository.outcome.value?.toBackupMessage(),
                    ),
            )

        init {
            viewModelScope.launch {
                var lastAwaitingConfirm: BackupOperation.AwaitingConfirm? =
                    backupRepository.operation.value as? BackupOperation.AwaitingConfirm
                backupRepository.operation.collect { op ->
                    when (op) {
                        is BackupOperation.AwaitingConfirm -> {
                            if (op !== lastAwaitingConfirm) {
                                lastAwaitingConfirm = op
                                localState.update {
                                    it.copy(
                                        importMode = ImportMode.MERGE,
                                        restoreSettings = true,
                                        showReplaceAllConfirm = false,
                                        isSubmittingImport = false,
                                    )
                                }
                            }
                        }

                        else -> {
                            lastAwaitingConfirm = null
                            if (localState.value.showReplaceAllConfirm || localState.value.isSubmittingImport) {
                                localState.update {
                                    it.copy(
                                        showReplaceAllConfirm = false,
                                        isSubmittingImport = false,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        fun onSelectPostCaptureBehavior(behavior: PostCaptureBehavior) {
            updateSetting { settingsRepository.updatePostCaptureBehavior(behavior) }
        }

        fun onToggleAutoKeyboard(enabled: Boolean) {
            updateSetting { settingsRepository.updateAutoShowKeyboard(enabled) }
        }

        fun onSelectDefaultTextBg(style: TextBgStyle) {
            updateSetting { settingsRepository.updateDefaultTextBgStyle(style) }
        }

        fun onSelectDefaultTextFont(font: TextFontOption) {
            updateSetting { settingsRepository.updateDefaultTextFont(font) }
        }

        fun onChangeDefaultTextSize(sizeSp: Float) {
            updateSetting { settingsRepository.updateDefaultTextSize(sizeSp) }
        }

        fun onSelectDefaultTextColor(colorArgb: Int) {
            updateSetting { settingsRepository.updateDefaultTextColor(colorArgb) }
        }

        fun onSelectDefaultBrushType(type: BrushType) {
            updateSetting { settingsRepository.updateDefaultBrushType(type) }
        }

        fun onSelectDefaultBrushColor(colorArgb: Int) {
            updateSetting { settingsRepository.updateDefaultBrushColor(colorArgb) }
        }

        fun onChangeDefaultBrushWidth(widthDp: Float) {
            updateSetting { settingsRepository.updateDefaultBrushWidth(widthDp) }
        }

        fun onSelectCameraAspectRatio(ratio: CameraAspectRatio) {
            updateSetting { settingsRepository.updateCameraAspectRatio(ratio) }
        }

        fun onToggleTimestamp(enabled: Boolean) {
            updateSetting { settingsRepository.updateAutoStampTimestamp(enabled) }
        }

        fun onToggleGrid(enabled: Boolean) {
            updateSetting { settingsRepository.updateShowCompositionGrid(enabled) }
        }

        fun onToggleHaptics(enabled: Boolean) {
            updateSetting { settingsRepository.updateHapticFeedback(enabled) }
        }

        fun onToggleWorkflowHints(enabled: Boolean) {
            updateSetting { settingsRepository.updateShowWorkflowHints(enabled) }
        }

        fun onResetDefaults() {
            if (isBackupBusyNow()) return
            viewModelScope.launch {
                val result = settingsRepository.resetToDefaults()
                val event =
                    when (result) {
                        is AppResult.Success -> SettingsSnackbarEvent.SETTINGS_RESTORED
                        is AppResult.Error -> SettingsSnackbarEvent.UPDATE_FAILED
                    }
                localState.update { it.copy(snackbarEvent = event) }
            }
        }

        fun onClearAllSnaps() {
            if (localState.value.isClearingSnaps || isBackupBusyNow()) return
            viewModelScope.launch {
                localState.update { it.copy(isClearingSnaps = true) }
                val result =
                    try {
                        snapRepository.clearAllSnaps()
                    } finally {
                        localState.update { it.copy(isClearingSnaps = false) }
                    }
                val event =
                    when (result) {
                        is AppResult.Success -> SettingsSnackbarEvent.SNAPS_CLEARED
                        is AppResult.Error -> SettingsSnackbarEvent.UPDATE_FAILED
                    }
                localState.update { it.copy(snackbarEvent = event) }
            }
        }

        fun onSnackbarHandled() {
            localState.update { it.copy(snackbarEvent = null) }
        }

        fun suggestedFileName(scope: BackupScope): String = backupRepository.suggestedFileName(scope)

        fun onExportUriSelected(
            scope: BackupScope,
            uri: String?,
        ) {
            if (uri == null) return
            appScope.launch(ioDispatcher) {
                backupRepository.export(scope, uri)
            }
        }

        fun onImportUriSelected(uri: String?) {
            if (uri == null) return
            appScope.launch(ioDispatcher) {
                backupRepository.inspect(uri)
            }
        }

        fun onImportModeSelected(mode: ImportMode) {
            if (localState.value.isSubmittingImport) return
            localState.update { it.copy(importMode = mode, showReplaceAllConfirm = false) }
        }

        fun onRestoreSettingsToggled(enabled: Boolean) {
            if (localState.value.isSubmittingImport) return
            localState.update { it.copy(restoreSettings = enabled) }
        }

        fun onImportConfirmed() {
            val local = localState.value
            if (local.isSubmittingImport) return
            val pending = backupRepository.operation.value as? BackupOperation.AwaitingConfirm ?: return
            if (pending.preview.scope == BackupScope.FULL && local.importMode == ImportMode.REPLACE_ALL) {
                localState.update { it.copy(showReplaceAllConfirm = true) }
                return
            }
            val options =
                if (pending.preview.scope == BackupScope.CONFIG) {
                    ImportOptions(mode = ImportMode.MERGE, restoreSettings = true)
                } else {
                    ImportOptions(mode = local.importMode, restoreSettings = local.restoreSettings)
                }
            localState.update { it.copy(isSubmittingImport = true) }
            appScope.launch(ioDispatcher) {
                backupRepository.confirmImport(options)
            }
        }

        fun onReplaceAllConfirmed() {
            val local = localState.value
            if (local.isSubmittingImport) return
            val restoreSettings = local.restoreSettings
            localState.update { it.copy(showReplaceAllConfirm = false, isSubmittingImport = true) }
            appScope.launch(ioDispatcher) {
                backupRepository.confirmImport(
                    ImportOptions(mode = ImportMode.REPLACE_ALL, restoreSettings = restoreSettings),
                )
            }
        }

        fun onReplaceAllCancelled() {
            localState.update { it.copy(showReplaceAllConfirm = false) }
            backupRepository.cancelPendingImport()
        }

        fun onImportCancelled() {
            localState.update { it.copy(showReplaceAllConfirm = false) }
            backupRepository.cancelPendingImport()
        }

        fun onBackupLaunchFailed() {
            localState.update {
                it.copy(localBackupMessage = BackupMessage.Error(BackupErrorKind.LAUNCH_FAILED))
            }
        }

        fun onBackupMessageHandled() {
            localState.update { it.copy(localBackupMessage = null) }
            backupRepository.acknowledgeOutcome()
        }

        private fun isBackupBusyNow(): Boolean {
            val op = backupRepository.operation.value
            return op !is BackupOperation.Idle && op !is BackupOperation.AwaitingConfirm
        }

        private fun updateSetting(block: suspend () -> AppResult<Unit>) {
            viewModelScope.launch {
                if (block() is AppResult.Error) {
                    localState.update {
                        it.copy(
                            snackbarEvent = SettingsSnackbarEvent.UPDATE_FAILED,
                            writeFailureCount = it.writeFailureCount + 1,
                        )
                    }
                }
            }
        }

        private data class LocalSettingsState(
            val isClearingSnaps: Boolean = false,
            val snackbarEvent: SettingsSnackbarEvent? = null,
            val writeFailureCount: Int = 0,
            val importMode: ImportMode = ImportMode.MERGE,
            val restoreSettings: Boolean = true,
            val showReplaceAllConfirm: Boolean = false,
            val isSubmittingImport: Boolean = false,
            val localBackupMessage: BackupMessage? = null,
        )
    }

internal fun BackupOutcome.toBackupMessage(): BackupMessage =
    when (this) {
        is BackupOutcome.Exported -> {
            when (result.scope) {
                BackupScope.CONFIG -> BackupMessage.ExportedSettings
                BackupScope.FULL ->
                    if (result.snapCount == 0) {
                        BackupMessage.ExportedFullEmpty
                    } else {
                        BackupMessage.ExportedFull(result.snapCount)
                    }
            }
        }

        is BackupOutcome.Imported -> {
            when (val r = result) {
                is ImportResult.Success -> {
                    when {
                        r.importedSnaps > 0 -> BackupMessage.ImportedSnaps(r.importedSnaps, r.skippedSnaps)
                        r.skippedSnaps > 0 -> BackupMessage.AllSnapsAlreadyPresent(r.skippedSnaps)
                        r.settingsRestored -> BackupMessage.SettingsRestored
                        else -> BackupMessage.ImportedSnaps(0, 0)
                    }
                }

                is ImportResult.PartialSettingsFailed ->
                    BackupMessage.PartialSettingsFailed(r.importedSnaps, r.skippedSnaps)
            }
        }

        is BackupOutcome.Failed -> {
            val kind =
                when (error) {
                    BackupError.NotABackup -> BackupErrorKind.NOT_A_BACKUP
                    is BackupError.UnsupportedVersion -> BackupErrorKind.UNSUPPORTED_VERSION
                    is BackupError.InvalidData -> BackupErrorKind.INVALID_DATA
                    is BackupError.LimitExceeded -> BackupErrorKind.LIMIT_EXCEEDED
                    BackupError.Busy -> BackupErrorKind.BUSY
                    is BackupError.Io, BackupError.UnsupportedScope -> BackupErrorKind.GENERIC
                }
            BackupMessage.Error(kind)
        }
    }
