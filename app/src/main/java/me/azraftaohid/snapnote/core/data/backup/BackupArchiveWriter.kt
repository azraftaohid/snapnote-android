package me.azraftaohid.snapnote.core.data.backup

import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BackupArchiveWriter
    @Inject
    constructor() {
        fun writeConfigArchive(
            outputStream: OutputStream,
            manifest: BackupManifestDto,
            settings: SettingsPatchDto,
        ) {
            ZipOutputStream(outputStream).use { zos ->
                writeJsonEntry(
                    zos = zos,
                    entryName = BackupArchiveReader.MANIFEST_ENTRY,
                    json = BackupJson.encodeToString(BackupManifestDto.serializer(), manifest),
                )
                writeJsonEntry(
                    zos = zos,
                    entryName = BackupArchiveReader.SETTINGS_ENTRY,
                    json = BackupJson.encodeToString(SettingsPatchDto.serializer(), settings),
                )
                zos.flush()
            }
        }

        private fun writeJsonEntry(
            zos: ZipOutputStream,
            entryName: String,
            json: String,
        ) {
            val entry = ZipEntry(entryName)
            zos.putNextEntry(entry)
            zos.write(json.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }
    }
