package me.azraftaohid.snapnote.core.data.backup

import kotlinx.serialization.builtins.ListSerializer
import java.io.File
import java.io.OutputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton

data class BackupImageSource(
    val entryName: String,
    val file: File,
)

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

        fun writeFullArchive(
            outputStream: OutputStream,
            manifest: BackupManifestDto,
            settings: SettingsPatchDto,
            snaps: List<BackupSnapDto>,
            images: List<BackupImageSource>,
        ) {
            ZipOutputStream(outputStream).use { zos ->
                zos.setLevel(Deflater.DEFAULT_COMPRESSION)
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
                writeJsonEntry(
                    zos = zos,
                    entryName = BackupArchiveReader.SNAPS_ENTRY,
                    json = BackupJson.encodeToString(ListSerializer(BackupSnapDto.serializer()), snaps),
                )

                // JPEGs are already compressed; DEFLATED + NO_COMPRESSION avoids double-compression
                // without requiring precomputed CRC32/size headers (unlike ZipEntry.STORED).
                zos.setLevel(Deflater.NO_COMPRESSION)
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                for (image in images) {
                    val entry = ZipEntry(image.entryName)
                    zos.putNextEntry(entry)
                    image.file.inputStream().use { input ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            zos.write(buffer, 0, read)
                        }
                    }
                    zos.closeEntry()
                }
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
