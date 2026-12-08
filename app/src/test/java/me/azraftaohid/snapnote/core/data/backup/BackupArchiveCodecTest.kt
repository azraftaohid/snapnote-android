package me.azraftaohid.snapnote.core.data.backup

import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.CameraAspectRatio
import me.azraftaohid.snapnote.core.model.PostCaptureBehavior
import me.azraftaohid.snapnote.core.model.SettingsPatch
import me.azraftaohid.snapnote.core.model.SnapNoteSettings
import me.azraftaohid.snapnote.core.model.TextBgStyle
import me.azraftaohid.snapnote.core.model.TextFontOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BackupArchiveCodecTest {
    private val writer = BackupArchiveWriter()
    private val reader = BackupArchiveReader()

    @Test
    fun configRoundTrip_preservesEveryField() {
        val manifest =
            BackupManifestDto(
                formatVersion = BACKUP_FORMAT_VERSION,
                scope = BackupScope.CONFIG,
                appVersionName = "0.2.0-beta.1",
                createdAtMillis = 1_700_000_000_000L,
                snapCount = 0,
            )
        val expectedPatch =
            SettingsPatch(
                postCaptureBehavior = PostCaptureBehavior.ASK_EVERY_TIME,
                autoShowKeyboardInTextMode = false,
                defaultTextBgStyle = TextBgStyle.TECHNICAL_STAMP,
                defaultTextFont = TextFontOption.MONO_CODE,
                defaultTextSizeSp = 32f,
                defaultTextColorArgb = 0xFF112233.toInt(),
                defaultBrushType = BrushType.NEON_GLOW,
                defaultBrushColorArgb = 0xFF445566.toInt(),
                defaultBrushWidthDp = 12f,
                cameraAspectRatio = CameraAspectRatio.RATIO_16_9,
                autoStampTimestamp = false,
                showCompositionGrid = false,
                hapticFeedback = false,
                showWorkflowHints = true,
            )

        val bytes =
            ByteArrayOutputStream()
                .also { out ->
                    writer.writeConfigArchive(out, manifest, expectedPatch.toDto())
                }.toByteArray()

        val parsed = reader.read(ByteArrayInputStream(bytes))
        assertEquals(manifest, parsed.manifest)
        assertEquals(expectedPatch, parsed.settingsPatch)
    }

    @Test
    fun reject_nonZipBytes() {
        val error = assertBackupError { reader.read(ByteArrayInputStream("definitely not a zip".toByteArray())) }
        assertEquals(BackupError.NotABackup, error)
    }

    @Test
    fun reject_emptyZip() {
        val bytes =
            ByteArrayOutputStream()
                .also { out ->
                    ZipOutputStream(out).use { }
                }.toByteArray()

        val error = assertBackupError { reader.read(ByteArrayInputStream(bytes)) }
        assertEquals(BackupError.NotABackup, error)
    }

    @Test
    fun reject_firstEntryNotManifest() {
        val bytes =
            zipBytes(
                "settings.json" to "{}",
                "manifest.json" to validManifestJson(),
            )

        val error = assertBackupError { reader.read(ByteArrayInputStream(bytes)) }
        assertEquals(BackupError.NotABackup, error)
    }

    @Test
    fun reject_duplicateEntryName() {
        // ZipOutputStream refuses to emit duplicate names, so emit a same-length placeholder
        // and patch its ASCII filename bytes in the local header + central directory.
        val raw =
            zipBytes(
                "manifest.json" to validManifestJson(),
                "settings.json" to "{}",
                "setting_.json" to "{}",
            )
        val bytes = replaceAsciiBytes(raw, "setting_.json", "settings.json")

        val error = assertBackupError { reader.read(ByteArrayInputStream(bytes)) }
        assertTrue("Expected InvalidData, got $error", error is BackupError.InvalidData)
    }

    @Test
    fun reject_unexpectedEntryName() {
        val bytes =
            zipBytes(
                "manifest.json" to validManifestJson(),
                "notes.txt" to "hello",
            )

        val error = assertBackupError { reader.read(ByteArrayInputStream(bytes)) }
        assertTrue("Expected InvalidData, got $error", error is BackupError.InvalidData)
    }

    @Test
    fun reject_pathTraversalImageEntry() {
        val bytes =
            zipBytes(
                "manifest.json" to validManifestJson(),
                "images/../x.jpg" to "fake-bytes",
            )

        val error = assertBackupError { reader.read(ByteArrayInputStream(bytes)) }
        assertTrue("Expected InvalidData, got $error", error is BackupError.InvalidData)
    }

    @Test
    fun reject_jsonEntryOverMaxJsonBytes() {
        val smallLimitReader =
            BackupArchiveReader(
                maxSnaps = BackupArchiveReader.MAX_SNAPS,
                maxEntries = BackupArchiveReader.MAX_ENTRIES,
                maxJsonBytes = 256L,
                maxImageBytes = 1024L,
                maxTotalBytes = 4096L,
            )
        val oversizedSettings = """{"unknownPad":"${"a".repeat(512)}"}"""
        val bytes =
            zipBytes(
                "manifest.json" to validManifestJson(),
                "settings.json" to oversizedSettings,
            )

        val error = assertBackupError { smallLimitReader.read(ByteArrayInputStream(bytes)) }
        assertTrue("Expected LimitExceeded, got $error", error is BackupError.LimitExceeded)
    }

    @Test
    fun reject_formatVersionTwo() {
        val bytes =
            zipBytes(
                "manifest.json" to validManifestJson(formatVersion = 2),
                "settings.json" to "{}",
            )

        val error = assertBackupError { reader.read(ByteArrayInputStream(bytes)) }
        assertEquals(BackupError.UnsupportedVersion(found = 2), error)
    }

    @Test
    fun reject_configWithNonZeroSnapCount() {
        val bytes =
            zipBytes(
                "manifest.json" to validManifestJson(scope = "CONFIG", snapCount = 1),
                "settings.json" to "{}",
            )

        val error = assertBackupError { reader.read(ByteArrayInputStream(bytes)) }
        assertTrue("Expected InvalidData, got $error", error is BackupError.InvalidData)
    }

    @Test
    fun reject_unknownEnumValue() {
        val bytes =
            zipBytes(
                "manifest.json" to validManifestJson(),
                "settings.json" to """{"postCaptureBehavior":"TELEPATHY"}""",
            )

        val error = assertBackupError { reader.read(ByteArrayInputStream(bytes)) }
        assertTrue("Expected InvalidData, got $error", error is BackupError.InvalidData)
    }

    @Test
    fun reject_nanTextSize() {
        val bytes =
            zipBytes(
                "manifest.json" to validManifestJson(),
                "settings.json" to """{"defaultTextSizeSp":NaN}""",
            )

        val jsonError = assertBackupError { reader.read(ByteArrayInputStream(bytes)) }
        assertTrue("Expected InvalidData for NaN in JSON, got $jsonError", jsonError is BackupError.InvalidData)

        val dtoError = assertBackupError { SettingsPatchDto(defaultTextSizeSp = Float.NaN).toSettingsPatch() }
        assertTrue("Expected InvalidData for NaN in DTO, got $dtoError", dtoError is BackupError.InvalidData)

        val infError =
            assertBackupError {
                SettingsPatchDto(defaultBrushWidthDp = Float.POSITIVE_INFINITY).toSettingsPatch()
            }
        assertTrue("Expected InvalidData for Infinity in DTO, got $infError", infError is BackupError.InvalidData)
    }

    @Test
    fun reject_manifestOnlyArchiveWithoutSettings() {
        val bytes = zipBytes("manifest.json" to validManifestJson())

        val error = assertBackupError { reader.read(ByteArrayInputStream(bytes)) }
        assertTrue("Expected InvalidData for missing settings.json, got $error", error is BackupError.InvalidData)
    }

    @Test
    fun reject_illegalArgumentExceptionFromStreamAsNotABackup() {
        val throwingStream =
            object : java.io.InputStream() {
                override fun read(): Int = throw IllegalArgumentException("Malformed ZIP entry name")

                override fun read(
                    b: ByteArray,
                    off: Int,
                    len: Int,
                ): Int = throw IllegalArgumentException("Malformed ZIP entry name")
            }

        val error = assertBackupError { reader.read(throwingStream) }
        assertEquals(BackupError.NotABackup, error)
    }

    @Test
    fun fullScope_requiresSnapsJsonAndMatchesManifestSnapCount() {
        val missingSnapsBytes =
            zipBytes(
                "manifest.json" to validManifestJson(scope = "FULL", snapCount = 0),
                "settings.json" to "{}",
            )
        val missingError = assertBackupError { reader.read(ByteArrayInputStream(missingSnapsBytes)) }
        assertTrue("Expected InvalidData for missing snaps.json, got $missingError", missingError is BackupError.InvalidData)

        val validEmptyFullBytes =
            zipBytes(
                "manifest.json" to validManifestJson(scope = "FULL", snapCount = 0),
                "settings.json" to "{}",
                "snaps.json" to "[]",
            )
        val parsed = reader.read(ByteArrayInputStream(validEmptyFullBytes))
        assertEquals(BackupScope.FULL, parsed.manifest.scope)
        assertEquals(0, parsed.snaps.size)
    }

    @Test
    fun unknownJsonKeys_areIgnored_andOutOfRangeFloatsAreClamped() {
        val bytes =
            zipBytes(
                "manifest.json" to
                    """{"formatVersion":1,"scope":"CONFIG","appVersionName":"1.0","createdAtMillis":100,"snapCount":0,"futureKey":"ok"}""",
                "settings.json" to
                    """{"hapticFeedback":false,"defaultTextSizeSp":999.0,"defaultBrushWidthDp":-5.0,"extraSetting":42}""",
            )

        val parsed = reader.read(ByteArrayInputStream(bytes))
        assertEquals(BackupScope.CONFIG, parsed.manifest.scope)
        assertEquals(
            SettingsPatch(
                hapticFeedback = false,
                defaultTextSizeSp = SnapNoteSettings.MAX_TEXT_SIZE_SP,
                defaultBrushWidthDp = SnapNoteSettings.MIN_BRUSH_WIDTH_DP,
            ),
            parsed.settingsPatch,
        )
    }

    private fun validManifestJson(
        formatVersion: Int = 1,
        scope: String = "CONFIG",
        snapCount: Int = 0,
    ): String =
        """{"formatVersion":$formatVersion,"scope":"$scope","appVersionName":"0.2.0","createdAtMillis":1000,"snapCount":$snapCount}"""

    private fun zipBytes(vararg entries: Pair<String, String>): ByteArray =
        ByteArrayOutputStream()
            .also { out ->
                ZipOutputStream(out).use { zos ->
                    entries.forEach { (name, content) ->
                        zos.putNextEntry(ZipEntry(name))
                        zos.write(content.toByteArray(Charsets.UTF_8))
                        zos.closeEntry()
                    }
                }
            }.toByteArray()

    private fun replaceAsciiBytes(
        source: ByteArray,
        from: String,
        to: String,
    ): ByteArray {
        val fromBytes = from.toByteArray(Charsets.US_ASCII)
        val toBytes = to.toByteArray(Charsets.US_ASCII)
        require(fromBytes.size == toBytes.size)
        val copy = source.copyOf()
        var i = 0
        while (i <= copy.size - fromBytes.size) {
            var match = true
            for (j in fromBytes.indices) {
                if (copy[i + j] != fromBytes[j]) {
                    match = false
                    break
                }
            }
            if (match) {
                toBytes.copyInto(copy, destinationOffset = i)
                i += fromBytes.size
            } else {
                i++
            }
        }
        return copy
    }

    private fun assertBackupError(block: () -> Unit): BackupError {
        try {
            block()
            fail("Expected BackupException")
        } catch (e: BackupException) {
            return e.error
        }
        error("Unreachable")
    }
}
