package me.azraftaohid.snapnote.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.azraftaohid.snapnote.core.common.AppResult
import me.azraftaohid.snapnote.core.data.SettingsRepository
import me.azraftaohid.snapnote.core.data.SnapRepository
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
    ) : ViewModel() {
        private val localState = MutableStateFlow(LocalSettingsState())

        val uiState: StateFlow<SettingsUiState> =
            combine(settingsRepository.settings, localState) { settings, local ->
                SettingsUiState(
                    settings = settings,
                    isClearingSnaps = local.isClearingSnaps,
                    snackbarEvent = local.snackbarEvent,
                    writeFailureCount = local.writeFailureCount,
                )
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = SettingsUiState(),
            )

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
            if (localState.value.isClearingSnaps) return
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
        )
    }
