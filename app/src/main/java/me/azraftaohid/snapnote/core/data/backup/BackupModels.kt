package me.azraftaohid.snapnote.core.data.backup

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.CameraAspectRatio
import me.azraftaohid.snapnote.core.model.NormalizedPoint
import me.azraftaohid.snapnote.core.model.PostCaptureBehavior
import me.azraftaohid.snapnote.core.model.SettingsPatch
import me.azraftaohid.snapnote.core.model.Snap
import me.azraftaohid.snapnote.core.model.SnapNoteSettings
import me.azraftaohid.snapnote.core.model.TextBgStyle
import me.azraftaohid.snapnote.core.model.TextFontOption
import me.azraftaohid.snapnote.core.storage.StrokeCodec
import java.util.Base64
import java.util.UUID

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

@Serializable
data class BackupImageRefDto(
    val entry: String,
    val sha256: String,
    val bytes: Long,
)

@Serializable
data class BackupTextOverlayDto(
    val id: String,
    val text: String,
    val normalizedX: Float,
    val normalizedY: Float,
    val colorArgb: Int,
    val fontSizeSp: Float,
    val bgStyle: String,
    val fontOption: String,
)

@Serializable
data class BackupStrokeDto(
    val points: String,
    val colorArgb: Int,
    val strokeWidthDp: Float,
    val brushType: String,
)

@Serializable
data class BackupSnapDto(
    val id: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val width: Int,
    val height: Int,
    val caption: String,
    val base: BackupImageRefDto,
    val render: BackupImageRefDto,
    val textOverlays: List<BackupTextOverlayDto> = emptyList(),
    val strokes: List<BackupStrokeDto> = emptyList(),
)

internal data class ValidatedImportOverlay(
    val text: String,
    val normalizedX: Float,
    val normalizedY: Float,
    val colorArgb: Int,
    val fontSizeSp: Float,
    val bgStyle: TextBgStyle,
    val fontOption: TextFontOption,
)

internal data class ValidatedImportStroke(
    val points: List<NormalizedPoint>,
    val colorArgb: Int,
    val strokeWidthDp: Float,
    val brushType: BrushType,
)

internal data class ValidatedImportSnap(
    val id: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val width: Int,
    val height: Int,
    val caption: String,
    val baseStagedName: String,
    val renderStagedName: String,
    val textOverlays: List<ValidatedImportOverlay>,
    val strokes: List<ValidatedImportStroke>,
)

fun Snap.toBackupDto(
    baseRef: BackupImageRefDto,
    renderRef: BackupImageRefDto,
): BackupSnapDto =
    BackupSnapDto(
        id = id,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
        width = width,
        height = height,
        caption = caption,
        base = baseRef,
        render = renderRef,
        textOverlays =
            annotations.textOverlays.map { overlay ->
                BackupTextOverlayDto(
                    id = overlay.id,
                    text = overlay.text,
                    normalizedX = overlay.normalizedX,
                    normalizedY = overlay.normalizedY,
                    colorArgb = overlay.colorArgb,
                    fontSizeSp = overlay.fontSizeSp,
                    bgStyle = overlay.bgStyle.name,
                    fontOption = overlay.fontOption.name,
                )
            },
        strokes =
            annotations.strokes.map { stroke ->
                BackupStrokeDto(
                    points = Base64.getEncoder().encodeToString(StrokeCodec.encode(stroke.points)),
                    colorArgb = stroke.colorArgb,
                    strokeWidthDp = stroke.strokeWidthDp,
                    brushType = stroke.brushType.name,
                )
            },
    )

internal fun BackupSnapDto.validateMetadataAndAnnotations(
    baseStagedName: String,
    renderStagedName: String,
): ValidatedImportSnap {
    try {
        UUID.fromString(id)
    } catch (_: IllegalArgumentException) {
        throw BackupException(BackupError.InvalidData("Snap id is not a valid UUID: $id"))
    }
    if (width <= 0 || height <= 0) {
        throw BackupException(BackupError.InvalidData("Snap $id has non-positive dimensions: ${width}x$height"))
    }

    val validatedOverlays =
        textOverlays.map { overlay ->
            validateFiniteFloat(overlay.normalizedX, "overlay.normalizedX")
            validateFiniteFloat(overlay.normalizedY, "overlay.normalizedY")
            val fontSize = validateFiniteFloat(overlay.fontSizeSp, "overlay.fontSizeSp")
            if (fontSize <= 0f) {
                throw BackupException(BackupError.InvalidData("Non-positive overlay fontSizeSp: $fontSize"))
            }
            ValidatedImportOverlay(
                text = overlay.text,
                normalizedX = overlay.normalizedX,
                normalizedY = overlay.normalizedY,
                colorArgb = overlay.colorArgb,
                fontSizeSp = fontSize,
                bgStyle = parseEnum<TextBgStyle>(overlay.bgStyle, "overlay.bgStyle"),
                fontOption = parseEnum<TextFontOption>(overlay.fontOption, "overlay.fontOption"),
            )
        }

    val validatedStrokes =
        strokes.map { stroke ->
            val strokeWidth = validateFiniteFloat(stroke.strokeWidthDp, "stroke.strokeWidthDp")
            if (strokeWidth <= 0f) {
                throw BackupException(BackupError.InvalidData("Non-positive stroke width: $strokeWidth"))
            }
            val rawBytes =
                try {
                    Base64.getDecoder().decode(stroke.points)
                } catch (_: IllegalArgumentException) {
                    throw BackupException(BackupError.InvalidData("Invalid base64 stroke points in snap $id"))
                }
            if (rawBytes.size % 8 != 0) {
                throw BackupException(
                    BackupError.InvalidData("Stroke points byte length (${rawBytes.size}) is not a multiple of 8"),
                )
            }
            val decodedPoints = StrokeCodec.decode(rawBytes)
            decodedPoints.forEach { pt ->
                if (!pt.x.isFinite() || !pt.y.isFinite()) {
                    throw BackupException(BackupError.InvalidData("Non-finite stroke point in snap $id"))
                }
            }
            ValidatedImportStroke(
                points = decodedPoints,
                colorArgb = stroke.colorArgb,
                strokeWidthDp = strokeWidth,
                brushType = parseEnum<BrushType>(stroke.brushType, "stroke.brushType"),
            )
        }

    return ValidatedImportSnap(
        id = id,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
        width = width,
        height = height,
        caption = caption,
        baseStagedName = baseStagedName,
        renderStagedName = renderStagedName,
        textOverlays = validatedOverlays,
        strokes = validatedStrokes,
    )
}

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
