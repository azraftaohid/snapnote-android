package me.azraftaohid.snapnote.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.CameraAspectRatio
import me.azraftaohid.snapnote.core.model.PostCaptureBehavior
import me.azraftaohid.snapnote.core.model.SettingsPatch
import me.azraftaohid.snapnote.core.model.SnapNoteSettings
import me.azraftaohid.snapnote.core.model.TextBgStyle
import me.azraftaohid.snapnote.core.model.TextFontOption
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SnapNotePreferencesDataSource
    @Inject
    constructor(
        private val dataStore: DataStore<Preferences>,
    ) {
        private object Keys {
            val POST_CAPTURE_BEHAVIOR = stringPreferencesKey("post_capture_behavior")
            val AUTO_SHOW_KEYBOARD = booleanPreferencesKey("auto_show_keyboard")
            val DEFAULT_TEXT_BG = stringPreferencesKey("default_text_bg")
            val DEFAULT_TEXT_FONT = stringPreferencesKey("default_text_font")
            val DEFAULT_TEXT_SIZE = floatPreferencesKey("default_text_size")
            val DEFAULT_TEXT_COLOR = intPreferencesKey("default_text_color")
            val DEFAULT_BRUSH_TYPE = stringPreferencesKey("default_brush_type")
            val DEFAULT_BRUSH_COLOR = intPreferencesKey("default_brush_color")
            val DEFAULT_BRUSH_WIDTH = floatPreferencesKey("default_brush_width")
            val CAMERA_ASPECT_RATIO = stringPreferencesKey("camera_aspect_ratio")
            val AUTO_STAMP_TIMESTAMP = booleanPreferencesKey("auto_stamp_timestamp")
            val SHOW_COMPOSITION_GRID = booleanPreferencesKey("show_composition_grid")
            val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
            val SHOW_WORKFLOW_HINTS = booleanPreferencesKey("show_workflow_hints")
        }

        val settings: Flow<SnapNoteSettings> =
            dataStore.data
                .catch { exception ->
                    if (exception is IOException) {
                        emit(emptyPreferences())
                    } else {
                        throw exception
                    }
                }.map { prefs ->
                    SnapNoteSettings(
                        postCaptureBehavior =
                            prefs[Keys.POST_CAPTURE_BEHAVIOR]?.let {
                                runCatching { PostCaptureBehavior.valueOf(it) }.getOrNull()
                            } ?: PostCaptureBehavior.INSTANT_TEXT,
                        autoShowKeyboardInTextMode = prefs[Keys.AUTO_SHOW_KEYBOARD] ?: true,
                        defaultTextBgStyle =
                            prefs[Keys.DEFAULT_TEXT_BG]?.let {
                                runCatching { TextBgStyle.valueOf(it) }.getOrNull()
                            } ?: TextBgStyle.TRANSLUCENT_PILL,
                        defaultTextFont =
                            prefs[Keys.DEFAULT_TEXT_FONT]?.let {
                                runCatching { TextFontOption.valueOf(it) }.getOrNull()
                            } ?: TextFontOption.DISPLAY_GROTESK,
                        defaultTextSizeSp =
                            (prefs[Keys.DEFAULT_TEXT_SIZE] ?: 24f).coerceIn(
                                SnapNoteSettings.MIN_TEXT_SIZE_SP,
                                SnapNoteSettings.MAX_TEXT_SIZE_SP,
                            ),
                        defaultTextColorArgb = prefs[Keys.DEFAULT_TEXT_COLOR] ?: 0xFFFFFFFF.toInt(),
                        defaultBrushType =
                            prefs[Keys.DEFAULT_BRUSH_TYPE]?.let {
                                runCatching { BrushType.valueOf(it) }.getOrNull()
                            } ?: BrushType.INK_PEN,
                        defaultBrushColorArgb = prefs[Keys.DEFAULT_BRUSH_COLOR] ?: 0xFFFF8A2B.toInt(),
                        defaultBrushWidthDp =
                            (prefs[Keys.DEFAULT_BRUSH_WIDTH] ?: 6f).coerceIn(
                                SnapNoteSettings.MIN_BRUSH_WIDTH_DP,
                                SnapNoteSettings.MAX_BRUSH_WIDTH_DP,
                            ),
                        cameraAspectRatio =
                            prefs[Keys.CAMERA_ASPECT_RATIO]?.let {
                                runCatching { CameraAspectRatio.valueOf(it) }.getOrNull()
                            } ?: CameraAspectRatio.RATIO_4_3,
                        autoStampTimestamp = prefs[Keys.AUTO_STAMP_TIMESTAMP] ?: true,
                        showCompositionGrid = prefs[Keys.SHOW_COMPOSITION_GRID] ?: true,
                        hapticFeedback = prefs[Keys.HAPTIC_FEEDBACK] ?: true,
                        showWorkflowHints = prefs[Keys.SHOW_WORKFLOW_HINTS] ?: false,
                    )
                }

        suspend fun updatePostCaptureBehavior(behavior: PostCaptureBehavior) {
            dataStore.edit { it[Keys.POST_CAPTURE_BEHAVIOR] = behavior.name }
        }

        suspend fun updateAutoShowKeyboard(enabled: Boolean) {
            dataStore.edit { it[Keys.AUTO_SHOW_KEYBOARD] = enabled }
        }

        suspend fun updateDefaultTextBgStyle(style: TextBgStyle) {
            dataStore.edit { it[Keys.DEFAULT_TEXT_BG] = style.name }
        }

        suspend fun updateDefaultTextFont(font: TextFontOption) {
            dataStore.edit { it[Keys.DEFAULT_TEXT_FONT] = font.name }
        }

        suspend fun updateDefaultTextSize(sizeSp: Float) {
            dataStore.edit {
                it[Keys.DEFAULT_TEXT_SIZE] =
                    sizeSp.coerceIn(SnapNoteSettings.MIN_TEXT_SIZE_SP, SnapNoteSettings.MAX_TEXT_SIZE_SP)
            }
        }

        suspend fun updateDefaultTextColor(colorArgb: Int) {
            dataStore.edit { it[Keys.DEFAULT_TEXT_COLOR] = colorArgb }
        }

        suspend fun updateDefaultBrushType(type: BrushType) {
            dataStore.edit { it[Keys.DEFAULT_BRUSH_TYPE] = type.name }
        }

        suspend fun updateDefaultBrushColor(colorArgb: Int) {
            dataStore.edit { it[Keys.DEFAULT_BRUSH_COLOR] = colorArgb }
        }

        suspend fun updateDefaultBrushWidth(widthDp: Float) {
            dataStore.edit {
                it[Keys.DEFAULT_BRUSH_WIDTH] =
                    widthDp.coerceIn(SnapNoteSettings.MIN_BRUSH_WIDTH_DP, SnapNoteSettings.MAX_BRUSH_WIDTH_DP)
            }
        }

        suspend fun updateCameraAspectRatio(ratio: CameraAspectRatio) {
            dataStore.edit { it[Keys.CAMERA_ASPECT_RATIO] = ratio.name }
        }

        suspend fun updateAutoStampTimestamp(enabled: Boolean) {
            dataStore.edit { it[Keys.AUTO_STAMP_TIMESTAMP] = enabled }
        }

        suspend fun updateShowCompositionGrid(enabled: Boolean) {
            dataStore.edit { it[Keys.SHOW_COMPOSITION_GRID] = enabled }
        }

        suspend fun updateHapticFeedback(enabled: Boolean) {
            dataStore.edit { it[Keys.HAPTIC_FEEDBACK] = enabled }
        }

        suspend fun updateShowWorkflowHints(enabled: Boolean) {
            dataStore.edit { it[Keys.SHOW_WORKFLOW_HINTS] = enabled }
        }

        suspend fun resetToDefaults() {
            dataStore.edit { it.clear() }
        }

        suspend fun applyPatch(patch: SettingsPatch) {
            dataStore.edit { prefs ->
                patch.postCaptureBehavior?.let { prefs[Keys.POST_CAPTURE_BEHAVIOR] = it.name }
                patch.autoShowKeyboardInTextMode?.let { prefs[Keys.AUTO_SHOW_KEYBOARD] = it }
                patch.defaultTextBgStyle?.let { prefs[Keys.DEFAULT_TEXT_BG] = it.name }
                patch.defaultTextFont?.let { prefs[Keys.DEFAULT_TEXT_FONT] = it.name }
                patch.defaultTextSizeSp?.let {
                    prefs[Keys.DEFAULT_TEXT_SIZE] =
                        it.coerceIn(SnapNoteSettings.MIN_TEXT_SIZE_SP, SnapNoteSettings.MAX_TEXT_SIZE_SP)
                }
                patch.defaultTextColorArgb?.let { prefs[Keys.DEFAULT_TEXT_COLOR] = it }
                patch.defaultBrushType?.let { prefs[Keys.DEFAULT_BRUSH_TYPE] = it.name }
                patch.defaultBrushColorArgb?.let { prefs[Keys.DEFAULT_BRUSH_COLOR] = it }
                patch.defaultBrushWidthDp?.let {
                    prefs[Keys.DEFAULT_BRUSH_WIDTH] =
                        it.coerceIn(SnapNoteSettings.MIN_BRUSH_WIDTH_DP, SnapNoteSettings.MAX_BRUSH_WIDTH_DP)
                }
                patch.cameraAspectRatio?.let { prefs[Keys.CAMERA_ASPECT_RATIO] = it.name }
                patch.autoStampTimestamp?.let { prefs[Keys.AUTO_STAMP_TIMESTAMP] = it }
                patch.showCompositionGrid?.let { prefs[Keys.SHOW_COMPOSITION_GRID] = it }
                patch.hapticFeedback?.let { prefs[Keys.HAPTIC_FEEDBACK] = it }
                patch.showWorkflowHints?.let { prefs[Keys.SHOW_WORKFLOW_HINTS] = it }
            }
        }
    }
