package me.azraftaohid.snapnote.core.data

import kotlinx.coroutines.flow.Flow
import me.azraftaohid.snapnote.core.common.AppResult
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.CameraAspectRatio
import me.azraftaohid.snapnote.core.model.PostCaptureBehavior
import me.azraftaohid.snapnote.core.model.SettingsPatch
import me.azraftaohid.snapnote.core.model.SnapNoteSettings
import me.azraftaohid.snapnote.core.model.TextBgStyle
import me.azraftaohid.snapnote.core.model.TextFontOption

interface SettingsRepository {
    val settings: Flow<SnapNoteSettings>

    suspend fun updatePostCaptureBehavior(behavior: PostCaptureBehavior): AppResult<Unit>

    suspend fun updateAutoShowKeyboard(enabled: Boolean): AppResult<Unit>

    suspend fun updateDefaultTextBgStyle(style: TextBgStyle): AppResult<Unit>

    suspend fun updateDefaultTextFont(font: TextFontOption): AppResult<Unit>

    suspend fun updateDefaultTextSize(sizeSp: Float): AppResult<Unit>

    suspend fun updateDefaultTextColor(colorArgb: Int): AppResult<Unit>

    suspend fun updateDefaultBrushType(type: BrushType): AppResult<Unit>

    suspend fun updateDefaultBrushColor(colorArgb: Int): AppResult<Unit>

    suspend fun updateDefaultBrushWidth(widthDp: Float): AppResult<Unit>

    suspend fun updateCameraAspectRatio(ratio: CameraAspectRatio): AppResult<Unit>

    suspend fun updateAutoStampTimestamp(enabled: Boolean): AppResult<Unit>

    suspend fun updateShowCompositionGrid(enabled: Boolean): AppResult<Unit>

    suspend fun updateHapticFeedback(enabled: Boolean): AppResult<Unit>

    suspend fun updateShowWorkflowHints(enabled: Boolean): AppResult<Unit>

    suspend fun resetToDefaults(): AppResult<Unit>

    suspend fun applyPatch(patch: SettingsPatch): AppResult<Unit>

    suspend fun snapshotAsPatch(): AppResult<SettingsPatch>
}
