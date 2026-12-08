package me.azraftaohid.snapnote.core.data.backup

import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import me.azraftaohid.snapnote.core.model.SettingsPatch
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipException
import java.util.zip.ZipInputStream
import javax.inject.Inject
import javax.inject.Singleton

data class ParsedBackupArchive(
    val manifest: BackupManifestDto,
    val settingsPatch: SettingsPatch,
    val snaps: List<BackupSnapDto> = emptyList(),
)

@Singleton
class BackupArchiveReader internal constructor(
    private val maxSnaps: Int,
    private val maxEntries: Int,
    private val maxJsonBytes: Long,
    private val maxImageBytes: Long,
    private val maxTotalBytes: Long,
) {
    @Inject
    constructor() : this(
        maxSnaps = MAX_SNAPS,
        maxEntries = MAX_ENTRIES,
        maxJsonBytes = MAX_JSON_BYTES,
        maxImageBytes = MAX_IMAGE_BYTES,
        maxTotalBytes = MAX_TOTAL_BYTES,
    )

    fun read(
        inputStream: InputStream,
        onImageEntry: ((entryName: String, stream: InputStream) -> Unit)? = null,
    ): ParsedBackupArchive {
        try {
            return readInternal(inputStream, onImageEntry)
        } catch (e: BackupException) {
            throw e
        } catch (e: ZipException) {
            throw BackupException(BackupError.NotABackup, cause = e)
        } catch (e: SerializationException) {
            throw BackupException(
                BackupError.InvalidData(e.message ?: "Malformed JSON"),
                cause = e,
            )
        } catch (e: IllegalArgumentException) {
            // Android's ZipInputStream throws IllegalArgumentException for malformed entry names.
            // Caught after SerializationException (a subclass) so JSON errors stay InvalidData.
            throw BackupException(BackupError.NotABackup, cause = e)
        } catch (e: IOException) {
            throw BackupException(BackupError.Io(e), cause = e)
        }
    }

    private fun readInternal(
        inputStream: InputStream,
        onImageEntry: ((entryName: String, stream: InputStream) -> Unit)?,
    ): ParsedBackupArchive {
        val totalCounter = ByteCounter(maxTotalBytes, "archive total")
        val seenEntries = HashSet<String>()
        var entryCount = 0
        var manifest: BackupManifestDto? = null
        var settingsPatch: SettingsPatch? = null
        var snaps: List<BackupSnapDto>? = null

        ZipInputStream(inputStream).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                entryCount++
                if (entryCount > maxEntries) {
                    throw BackupException(BackupError.LimitExceeded("Archive exceeds $maxEntries entries"))
                }

                val name = entry.name
                if (entry.isDirectory || name.endsWith("/")) {
                    throw BackupException(BackupError.InvalidData("Directory entries are not allowed: $name"))
                }

                if (entryCount == 1 && name != MANIFEST_ENTRY) {
                    throw BackupException(BackupError.NotABackup)
                }

                if (!seenEntries.add(name)) {
                    throw BackupException(BackupError.InvalidData("Duplicate archive entry: $name"))
                }

                if (!isValidEntryName(name)) {
                    throw BackupException(BackupError.InvalidData("Unexpected archive entry: $name"))
                }

                when {
                    name == MANIFEST_ENTRY -> {
                        val json = readUtf8WithLimit(zis, name, maxJsonBytes, totalCounter)
                        val parsed = BackupJson.decodeFromString(BackupManifestDto.serializer(), json)
                        validateManifest(parsed)
                        manifest = parsed
                    }

                    name == SETTINGS_ENTRY -> {
                        val json = readUtf8WithLimit(zis, name, maxJsonBytes, totalCounter)
                        val dto = BackupJson.decodeFromString(SettingsPatchDto.serializer(), json)
                        settingsPatch = dto.toSettingsPatch()
                    }

                    name == SNAPS_ENTRY -> {
                        val currentManifest = manifest ?: throw BackupException(BackupError.NotABackup)
                        if (currentManifest.scope == BackupScope.CONFIG) {
                            throw BackupException(BackupError.InvalidData("CONFIG backup must not contain $SNAPS_ENTRY"))
                        }
                        val json = readUtf8WithLimit(zis, name, maxJsonBytes, totalCounter)
                        snaps = BackupJson.decodeFromString(ListSerializer(BackupSnapDto.serializer()), json)
                    }

                    name.startsWith(IMAGES_DIR_PREFIX) -> {
                        val currentManifest = manifest ?: throw BackupException(BackupError.NotABackup)
                        if (currentManifest.scope == BackupScope.CONFIG) {
                            throw BackupException(BackupError.InvalidData("CONFIG backup must not contain image entry: $name"))
                        }
                        val limitedStream =
                            LimitedEntryInputStream(
                                delegate = zis,
                                entryCounter = ByteCounter(maxImageBytes, name),
                                totalCounter = totalCounter,
                            )
                        if (onImageEntry != null) {
                            onImageEntry(name, limitedStream)
                        } else {
                            drainStream(limitedStream)
                        }
                    }
                }
                zis.closeEntry()
            }
        }

        val finalManifest = manifest ?: throw BackupException(BackupError.NotABackup)
        val finalSettings =
            settingsPatch ?: throw BackupException(BackupError.InvalidData("Missing required $SETTINGS_ENTRY"))

        val finalSnaps =
            when (finalManifest.scope) {
                BackupScope.CONFIG -> emptyList()
                BackupScope.FULL -> {
                    val parsedSnaps =
                        snaps ?: throw BackupException(BackupError.InvalidData("Missing required $SNAPS_ENTRY"))
                    if (parsedSnaps.size != finalManifest.snapCount) {
                        throw BackupException(
                            BackupError.InvalidData(
                                "Manifest snapCount (${finalManifest.snapCount}) does not match snaps.json (${parsedSnaps.size})",
                            ),
                        )
                    }
                    parsedSnaps
                }
            }

        return ParsedBackupArchive(
            manifest = finalManifest,
            settingsPatch = finalSettings,
            snaps = finalSnaps,
        )
    }

    private fun validateManifest(manifest: BackupManifestDto) {
        if (manifest.formatVersion > BACKUP_FORMAT_VERSION) {
            throw BackupException(BackupError.UnsupportedVersion(manifest.formatVersion))
        }
        if (manifest.formatVersion < 1) {
            throw BackupException(BackupError.InvalidData("Invalid formatVersion: ${manifest.formatVersion}"))
        }
        if (manifest.snapCount < 0) {
            throw BackupException(BackupError.InvalidData("Negative snapCount: ${manifest.snapCount}"))
        }
        if (manifest.snapCount > maxSnaps) {
            throw BackupException(BackupError.LimitExceeded("snapCount ${manifest.snapCount} exceeds max $maxSnaps"))
        }
        if (manifest.scope == BackupScope.CONFIG && manifest.snapCount != 0) {
            throw BackupException(BackupError.InvalidData("CONFIG backup must have snapCount == 0"))
        }
    }

    private fun isValidEntryName(name: String): Boolean {
        if (name == MANIFEST_ENTRY || name == SETTINGS_ENTRY || name == SNAPS_ENTRY) {
            return true
        }
        if (!name.startsWith(IMAGES_DIR_PREFIX) || !name.endsWith(".jpg")) {
            return false
        }
        val fileName = name.removePrefix(IMAGES_DIR_PREFIX)
        val baseName = fileName.removeSuffix(".jpg")
        if (baseName.isBlank()) return false
        if (fileName.startsWith(".")) return false
        if ('/' in fileName || '\\' in fileName || ".." in fileName) return false
        return true
    }

    private fun readUtf8WithLimit(
        zis: ZipInputStream,
        entryName: String,
        entryLimit: Long,
        totalCounter: ByteCounter,
    ): String {
        val limited =
            LimitedEntryInputStream(
                delegate = zis,
                entryCounter = ByteCounter(entryLimit, entryName),
                totalCounter = totalCounter,
            )
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val read = limited.read(buffer)
            if (read == -1) break
            out.write(buffer, 0, read)
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private fun drainStream(stream: InputStream) {
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (stream.read(buffer) != -1) {
            // Drain to enforce byte limits when caller doesn't consume image entries.
        }
    }

    private class ByteCounter(
        private val limit: Long,
        private val label: String,
    ) {
        private var count: Long = 0L

        fun add(bytes: Long) {
            if (bytes <= 0L) return
            count += bytes
            if (count > limit) {
                throw BackupException(BackupError.LimitExceeded("$label exceeded limit of $limit bytes"))
            }
        }
    }

    private class LimitedEntryInputStream(
        private val delegate: InputStream,
        private val entryCounter: ByteCounter,
        private val totalCounter: ByteCounter,
    ) : InputStream() {
        override fun read(): Int {
            val value = delegate.read()
            if (value != -1) {
                entryCounter.add(1L)
                totalCounter.add(1L)
            }
            return value
        }

        override fun read(
            b: ByteArray,
            off: Int,
            len: Int,
        ): Int {
            val count = delegate.read(b, off, len)
            if (count > 0) {
                entryCounter.add(count.toLong())
                totalCounter.add(count.toLong())
            }
            return count
        }

        override fun close() {
            // Do not close the underlying ZipInputStream; caller closes the entry.
        }
    }

    companion object {
        const val MAX_SNAPS: Int = 5_000
        const val MAX_ENTRIES: Int = 2 * MAX_SNAPS + 3
        const val MAX_JSON_BYTES: Long = 16L * 1024L * 1024L
        const val MAX_IMAGE_BYTES: Long = 25L * 1024L * 1024L
        const val MAX_TOTAL_BYTES: Long = 2L * 1024L * 1024L * 1024L

        const val MANIFEST_ENTRY: String = "manifest.json"
        const val SETTINGS_ENTRY: String = "settings.json"
        const val SNAPS_ENTRY: String = "snaps.json"
        const val IMAGES_DIR_PREFIX: String = "images/"
    }
}
