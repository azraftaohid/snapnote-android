package me.azraftaohid.snapnote.core.data.backup

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.CameraAspectRatio
import me.azraftaohid.snapnote.core.model.PostCaptureBehavior
import me.azraftaohid.snapnote.core.model.SettingsPatch
import me.azraftaohid.snapnote.core.model.SnapNoteSettings
import me.azraftaohid.snapnote.core.model.TextBgStyle
import me.azraftaohid.snapnote.core.model.TextFontOption

const val BACKUP_FORMAT_VERSION: Int = 1

val BackupJson: Json =
    Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

@Serializable
enum class BackupScope {
    CONFIG,
    FULL,
}

@Serializable
data class BackupManifestDto(
    val formatVersion: Int,
    val scope: BackupScope,
    val appVersionName: String,
    val createdAtMillis: Long,
    val snapCount: Int,
)

@Serializable
data class SettingsPatchDto(
    val postCaptureBehavior: String? = null,
    val autoShowKeyboardInTextMode: Boolean? = null,
    val defaultTextBgStyle: String? = null,
    val defaultTextFont: String? = null,
    val defaultTextSizeSp: Float? = null,
    val defaultTextColorArgb: Int? = null,
    val defaultBrushType: String? = null,
    val defaultBrushColorArgb: Int? = null,
    val defaultBrushWidthDp: Float? = null,
    val cameraAspectRatio: String? = null,
    val autoStampTimestamp: Boolean? = null,
    val showCompositionGrid: Boolean? = null,
    val hapticFeedback: Boolean? = null,
    val showWorkflowHints: Boolean? = null,
)

fun SettingsPatch.toDto(): SettingsPatchDto =
    SettingsPatchDto(
        postCaptureBehavior = postCaptureBehavior?.name,
        autoShowKeyboardInTextMode = autoShowKeyboardInTextMode,
        defaultTextBgStyle = defaultTextBgStyle?.name,
        defaultTextFont = defaultTextFont?.name,
        defaultTextSizeSp = defaultTextSizeSp,
        defaultTextColorArgb = defaultTextColorArgb,
        defaultBrushType = defaultBrushType?.name,
        defaultBrushColorArgb = defaultBrushColorArgb,
        defaultBrushWidthDp = defaultBrushWidthDp,
        cameraAspectRatio = cameraAspectRatio?.name,
        autoStampTimestamp = autoStampTimestamp,
        showCompositionGrid = showCompositionGrid,
        hapticFeedback = hapticFeedback,
        showWorkflowHints = showWorkflowHints,
    )

fun SettingsPatchDto.toSettingsPatch(): SettingsPatch =
    SettingsPatch(
        postCaptureBehavior = postCaptureBehavior?.let { parseEnum<PostCaptureBehavior>(it, "postCaptureBehavior") },
        autoShowKeyboardInTextMode = autoShowKeyboardInTextMode,
        defaultTextBgStyle = defaultTextBgStyle?.let { parseEnum<TextBgStyle>(it, "defaultTextBgStyle") },
        defaultTextFont = defaultTextFont?.let { parseEnum<TextFontOption>(it, "defaultTextFont") },
        defaultTextSizeSp =
            defaultTextSizeSp?.let {
                validateFiniteFloat(it, "defaultTextSizeSp")
                    .coerceIn(SnapNoteSettings.MIN_TEXT_SIZE_SP, SnapNoteSettings.MAX_TEXT_SIZE_SP)
            },
        defaultTextColorArgb = defaultTextColorArgb,
        defaultBrushType = defaultBrushType?.let { parseEnum<BrushType>(it, "defaultBrushType") },
        defaultBrushColorArgb = defaultBrushColorArgb,
        defaultBrushWidthDp =
            defaultBrushWidthDp?.let {
                validateFiniteFloat(it, "defaultBrushWidthDp")
                    .coerceIn(SnapNoteSettings.MIN_BRUSH_WIDTH_DP, SnapNoteSettings.MAX_BRUSH_WIDTH_DP)
            },
        cameraAspectRatio = cameraAspectRatio?.let { parseEnum<CameraAspectRatio>(it, "cameraAspectRatio") },
        autoStampTimestamp = autoStampTimestamp,
        showCompositionGrid = showCompositionGrid,
        hapticFeedback = hapticFeedback,
        showWorkflowHints = showWorkflowHints,
    )

private inline fun <reified T : Enum<T>> parseEnum(
    raw: String,
    fieldName: String,
): T =
    enumValues<T>().firstOrNull { it.name == raw }
        ?: throw BackupException(BackupError.InvalidData("Unknown $fieldName value: $raw"))

private fun validateFiniteFloat(
    value: Float,
    fieldName: String,
): Float {
    if (!value.isFinite()) {
        throw BackupException(BackupError.InvalidData("Non-finite $fieldName value: $value"))
    }
    return value
}
