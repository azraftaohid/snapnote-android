package me.azraftaohid.snapnote.core.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import me.azraftaohid.snapnote.core.common.AppResult
import me.azraftaohid.snapnote.core.common.IoDispatcher
import me.azraftaohid.snapnote.core.common.runAppCatching
import me.azraftaohid.snapnote.core.datastore.SnapNotePreferencesDataSource
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.CameraAspectRatio
import me.azraftaohid.snapnote.core.model.PostCaptureBehavior
import me.azraftaohid.snapnote.core.model.SettingsPatch
import me.azraftaohid.snapnote.core.model.SnapNoteSettings
import me.azraftaohid.snapnote.core.model.TextBgStyle
import me.azraftaohid.snapnote.core.model.TextFontOption
import me.azraftaohid.snapnote.core.model.toPatch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DefaultSettingsRepository
    @Inject
    constructor(
        private val dataSource: SnapNotePreferencesDataSource,
        @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) : SettingsRepository {
        override val settings: Flow<SnapNoteSettings> = dataSource.settings

        private suspend inline fun write(crossinline block: suspend () -> Unit): AppResult<Unit> =
            runAppCatching { withContext(ioDispatcher) { block() } }

        override suspend fun updatePostCaptureBehavior(behavior: PostCaptureBehavior): AppResult<Unit> =
            write { dataSource.updatePostCaptureBehavior(behavior) }

        override suspend fun updateAutoShowKeyboard(enabled: Boolean): AppResult<Unit> =
            write { dataSource.updateAutoShowKeyboard(enabled) }

        override suspend fun updateDefaultTextBgStyle(style: TextBgStyle): AppResult<Unit> =
            write { dataSource.updateDefaultTextBgStyle(style) }

        override suspend fun updateDefaultTextFont(font: TextFontOption): AppResult<Unit> =
            write {
                dataSource.updateDefaultTextFont(font)
            }

        override suspend fun updateDefaultTextSize(sizeSp: Float): AppResult<Unit> =
            write {
                dataSource.updateDefaultTextSize(sizeSp)
            }

        override suspend fun updateDefaultTextColor(colorArgb: Int): AppResult<Unit> =
            write { dataSource.updateDefaultTextColor(colorArgb) }

        override suspend fun updateDefaultBrushType(type: BrushType): AppResult<Unit> =
            write {
                dataSource.updateDefaultBrushType(type)
            }

        override suspend fun updateDefaultBrushColor(colorArgb: Int): AppResult<Unit> =
            write { dataSource.updateDefaultBrushColor(colorArgb) }

        override suspend fun updateDefaultBrushWidth(widthDp: Float): AppResult<Unit> =
            write { dataSource.updateDefaultBrushWidth(widthDp) }

        override suspend fun updateCameraAspectRatio(ratio: CameraAspectRatio): AppResult<Unit> =
            write { dataSource.updateCameraAspectRatio(ratio) }

        override suspend fun updateAutoStampTimestamp(enabled: Boolean): AppResult<Unit> =
            write { dataSource.updateAutoStampTimestamp(enabled) }

        override suspend fun updateShowCompositionGrid(enabled: Boolean): AppResult<Unit> =
            write { dataSource.updateShowCompositionGrid(enabled) }

        override suspend fun updateHapticFeedback(enabled: Boolean): AppResult<Unit> =
            write {
                dataSource.updateHapticFeedback(enabled)
            }

        override suspend fun updateShowWorkflowHints(enabled: Boolean): AppResult<Unit> =
            write { dataSource.updateShowWorkflowHints(enabled) }

        override suspend fun resetToDefaults(): AppResult<Unit> = write { dataSource.resetToDefaults() }

        override suspend fun applyPatch(patch: SettingsPatch): AppResult<Unit> = write { dataSource.applyPatch(patch) }

        override suspend fun snapshotAsPatch(): AppResult<SettingsPatch> =
            runAppCatching { withContext(ioDispatcher) { dataSource.settings.first().toPatch() } }
    }
