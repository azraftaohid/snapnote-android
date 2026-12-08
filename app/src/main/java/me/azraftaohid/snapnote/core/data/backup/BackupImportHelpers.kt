package me.azraftaohid.snapnote.core.data.backup

import me.azraftaohid.snapnote.core.database.ImportedSnapRows
import me.azraftaohid.snapnote.core.database.SnapEntity
import me.azraftaohid.snapnote.core.database.StrokeEntity
import me.azraftaohid.snapnote.core.database.TextOverlayEntity
import me.azraftaohid.snapnote.core.media.BoundedBitmapDecoder
import me.azraftaohid.snapnote.core.storage.SnapFileStore
import me.azraftaohid.snapnote.core.storage.StrokeCodec
import me.azraftaohid.snapnote.core.storage.StrokeSimplifier
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.UUID

internal data class FileDigestResult(
    val sha256Hex: String,
    val bytes: Long,
)

internal data class StagedImageInfo(
    val stagedFileName: String,
    val sha256Hex: String,
    val bytes: Long,
)

internal fun computeFileSha256AndSize(file: File): FileDigestResult {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    var totalBytes = 0L
    file.inputStream().use { input ->
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            digest.update(buffer, 0, read)
            totalBytes += read
        }
    }
    return FileDigestResult(
        sha256Hex = digest.digest().toLowerHex(),
        bytes = totalBytes,
    )
}

internal fun copyAndDigestStream(
    input: InputStream,
    output: OutputStream,
    onBytesCopied: (Long) -> Unit,
): FileDigestResult {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    var totalBytes = 0L
    while (true) {
        val read = input.read(buffer)
        if (read == -1) break
        digest.update(buffer, 0, read)
        output.write(buffer, 0, read)
        totalBytes += read
        onBytesCopied(read.toLong())
    }
    return FileDigestResult(
        sha256Hex = digest.digest().toLowerHex(),
        bytes = totalBytes,
    )
}

internal suspend fun validateFullBackupSnaps(
    snaps: List<BackupSnapDto>,
    stagedImages: Map<String, StagedImageInfo>,
    stagingDir: File?,
    bitmapDecoder: BoundedBitmapDecoder,
): List<ValidatedImportSnap> {
    val seenSnapIds = HashSet<String>(snaps.size)
    val usedImageEntries = HashSet<String>(snaps.size * 2)
    val validated = ArrayList<ValidatedImportSnap>(snaps.size)

    for (snap in snaps) {
        if (!seenSnapIds.add(snap.id)) {
            throw BackupException(BackupError.InvalidData("Duplicate snap id in snaps.json: ${snap.id}"))
        }
        if (snap.base.entry == snap.render.entry) {
            throw BackupException(BackupError.InvalidData("Snap ${snap.id} references the same image for base and render"))
        }

        val baseInfo = validateImageReference(snap.id, "base", snap.base, stagedImages, usedImageEntries)
        val renderInfo = validateImageReference(snap.id, "render", snap.render, stagedImages, usedImageEntries)

        validated +=
            snap.validateMetadataAndAnnotations(
                baseStagedName = baseInfo.stagedFileName,
                renderStagedName = renderInfo.stagedFileName,
            )
    }

    if (usedImageEntries.size != stagedImages.size) {
        val unreferenced = stagedImages.keys.first { it !in usedImageEntries }
        throw BackupException(BackupError.InvalidData("Unreferenced image entry in archive: $unreferenced"))
    }

    if (stagingDir != null) {
        for ((entryName, info) in stagedImages) {
            val stagedFile = File(stagingDir, info.stagedFileName)
            if (!bitmapDecoder.validateJpeg(stagedFile)) {
                throw BackupException(BackupError.InvalidData("Invalid or unsupported JPEG image: $entryName"))
            }
        }
    }

    return validated
}

private fun validateImageReference(
    snapId: String,
    role: String,
    ref: BackupImageRefDto,
    stagedImages: Map<String, StagedImageInfo>,
    usedImageEntries: MutableSet<String>,
): StagedImageInfo {
    val staged =
        stagedImages[ref.entry]
            ?: throw BackupException(BackupError.InvalidData("Missing $role image entry '${ref.entry}' for snap $snapId"))
    if (!usedImageEntries.add(ref.entry)) {
        throw BackupException(BackupError.InvalidData("Image entry '${ref.entry}' is referenced more than once"))
    }
    if (ref.bytes != staged.bytes) {
        throw BackupException(
            BackupError.InvalidData(
                "Byte count mismatch for ${ref.entry}: expected ${ref.bytes}, actual ${staged.bytes}",
            ),
        )
    }
    if (!ref.sha256.equals(staged.sha256Hex, ignoreCase = true)) {
        throw BackupException(BackupError.InvalidData("SHA-256 mismatch for ${ref.entry}"))
    }
    return staged
}

internal fun moveStagedSnapsAndBuildRows(
    snaps: List<ValidatedImportSnap>,
    stagingDir: File,
    fileStore: SnapFileStore,
    movedFiles: MutableList<String>,
): List<ImportedSnapRows> =
    snaps.map { snap ->
        val baseFile = fileStore.moveStagedFileToSnaps(stagingDir, snap.baseStagedName)
        movedFiles += baseFile
        val renderFile = fileStore.moveStagedFileToSnaps(stagingDir, snap.renderStagedName)
        movedFiles += renderFile

        val snapEntity =
            SnapEntity(
                id = snap.id,
                baseFile = baseFile,
                renderFile = renderFile,
                createdAtMillis = snap.createdAtMillis,
                updatedAtMillis = snap.updatedAtMillis,
                galleryUri = null,
                width = snap.width,
                height = snap.height,
                caption = snap.caption,
                pendingDeleteAtMillis = null,
            )

        val overlays =
            snap.textOverlays.mapIndexed { idx, overlay ->
                TextOverlayEntity(
                    id = UUID.randomUUID().toString(),
                    snapId = snap.id,
                    orderIndex = idx,
                    text = overlay.text,
                    normalizedX = overlay.normalizedX,
                    normalizedY = overlay.normalizedY,
                    colorArgb = overlay.colorArgb,
                    fontSizeSp = overlay.fontSizeSp,
                    bgStyle = overlay.bgStyle.name,
                    fontOption = overlay.fontOption.name,
                )
            }

        val strokes =
            snap.strokes.mapIndexed { idx, stroke ->
                val simplified = StrokeSimplifier.simplify(stroke.points)
                StrokeEntity(
                    id = UUID.randomUUID().toString(),
                    snapId = snap.id,
                    orderIndex = idx,
                    pointsBlob = StrokeCodec.encode(simplified),
                    colorArgb = stroke.colorArgb,
                    strokeWidthDp = stroke.strokeWidthDp,
                    brushType = stroke.brushType.name,
                )
            }

        ImportedSnapRows(
            snap = snapEntity,
            overlays = overlays,
            strokes = strokes,
        )
    }

private fun ByteArray.toLowerHex(): String {
    val chars = CharArray(size * 2)
    val digits = "0123456789abcdef"
    for (i in indices) {
        val v = this[i].toInt() and 0xFF
        chars[i * 2] = digits[v ushr 4]
        chars[i * 2 + 1] = digits[v and 0x0F]
    }
    return String(chars)
}
