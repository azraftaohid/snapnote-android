package me.azraftaohid.snapnote.core.data

import kotlinx.coroutines.flow.Flow
import me.azraftaohid.snapnote.core.common.AppResult
import me.azraftaohid.snapnote.core.common.runAppCatching
import me.azraftaohid.snapnote.core.datastore.SnapNotePreferencesDataSource
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.CameraAspectRatio
import me.azraftaohid.snapnote.core.model.PostCaptureBehavior
import me.azraftaohid.snapnote.core.model.SnapNoteSettings
import me.azraftaohid.snapnote.core.model.TextBgStyle
import me.azraftaohid.snapnote.core.model.TextFontOption
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DefaultSettingsRepository
    @Inject
    constructor(
        private val dataSource: SnapNotePreferencesDataSource,
    ) : SettingsRepository {
        override val settings: Flow<SnapNoteSettings> = dataSource.settings

        override suspend fun updatePostCaptureBehavior(behavior: PostCaptureBehavior): AppResult<Unit> =
            runAppCatching { dataSource.updatePostCaptureBehavior(behavior) }

        override suspend fun updateAutoShowKeyboard(enabled: Boolean): AppResult<Unit> =
            runAppCatching { dataSource.updateAutoShowKeyboard(enabled) }

        override suspend fun updateDefaultTextBgStyle(style: TextBgStyle): AppResult<Unit> =
            runAppCatching { dataSource.updateDefaultTextBgStyle(style) }

        override suspend fun updateDefaultTextFont(font: TextFontOption): AppResult<Unit> =
            runAppCatching { dataSource.updateDefaultTextFont(font) }

        override suspend fun updateDefaultTextSize(sizeSp: Float): AppResult<Unit> =
            runAppCatching { dataSource.updateDefaultTextSize(sizeSp) }

        override suspend fun updateDefaultTextColor(colorArgb: Int): AppResult<Unit> =
            runAppCatching { dataSource.updateDefaultTextColor(colorArgb) }

        override suspend fun updateDefaultBrushType(type: BrushType): AppResult<Unit> =
            runAppCatching { dataSource.updateDefaultBrushType(type) }

        override suspend fun updateDefaultBrushColor(colorArgb: Int): AppResult<Unit> =
            runAppCatching { dataSource.updateDefaultBrushColor(colorArgb) }

        override suspend fun updateDefaultBrushWidth(widthDp: Float): AppResult<Unit> =
            runAppCatching { dataSource.updateDefaultBrushWidth(widthDp) }

        override suspend fun updateCameraAspectRatio(ratio: CameraAspectRatio): AppResult<Unit> =
            runAppCatching { dataSource.updateCameraAspectRatio(ratio) }

        override suspend fun updateAutoStampTimestamp(enabled: Boolean): AppResult<Unit> =
            runAppCatching { dataSource.updateAutoStampTimestamp(enabled) }

        override suspend fun updateShowCompositionGrid(enabled: Boolean): AppResult<Unit> =
            runAppCatching { dataSource.updateShowCompositionGrid(enabled) }

        override suspend fun updateHapticFeedback(enabled: Boolean): AppResult<Unit> =
            runAppCatching { dataSource.updateHapticFeedback(enabled) }

        override suspend fun updateShowWorkflowHints(enabled: Boolean): AppResult<Unit> =
            runAppCatching { dataSource.updateShowWorkflowHints(enabled) }

        override suspend fun resetToDefaults(): AppResult<Unit> = runAppCatching { dataSource.resetToDefaults() }
    }
