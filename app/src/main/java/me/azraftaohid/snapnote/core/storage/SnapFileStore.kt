package me.azraftaohid.snapnote.core.storage

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

interface SnapFileStore {
    fun newSnapFileName(): String

    fun newDraftFileName(): String

    fun createTempCaptureFile(): File

    fun resolveSnapFile(relativeName: String): File

    fun resolveDraftFile(relativeName: String): File

    fun writeSnapFile(
        relativeName: String,
        writer: (OutputStream) -> Unit,
    ): File

    fun writeDraftFile(
        relativeName: String,
        writer: (OutputStream) -> Unit,
    ): File

    fun writeSharedFile(writer: (OutputStream) -> Unit): File

    fun copyDraftToSnap(
        draftRelativeName: String,
        snapRelativeName: String,
    ): File

    fun copySnapToDraft(
        snapRelativeName: String,
        draftRelativeName: String,
    ): File

    fun deleteSnapFile(relativeName: String): Boolean

    fun deleteDraftFile(relativeName: String): Boolean

    fun listSnapFiles(): List<String>

    fun listDraftFiles(): List<String>

    fun purgeExpiredSharedFiles(cutoffMillis: Long): Int

    fun purgeExpiredTempFiles(cutoffMillis: Long): Int

    fun createImportStagingDir(): File

    fun writeStagedFile(
        stagingDir: File,
        writer: (OutputStream) -> Unit,
    ): String

    fun moveStagedFileToSnaps(
        stagingDir: File,
        stagedName: String,
    ): String

    fun deleteImportStagingDir(stagingDir: File)

    fun purgeImportStaging(): Int

    fun usableSpaceBytes(): Long
}

@Singleton
class DefaultSnapFileStore(
    private val baseDir: File,
    private val cacheBaseDir: File = File(baseDir, "cache"),
) : SnapFileStore {
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) : this(baseDir = context.filesDir, cacheBaseDir = context.cacheDir)

    private val snapsDir: File
        get() = File(baseDir, SNAPS_DIR_NAME)

    private val draftsDir: File
        get() = File(baseDir, DRAFTS_DIR_NAME)

    private val sharedDir: File
        get() = File(cacheBaseDir, SHARED_DIR_NAME)

    private val importStagingDir: File
        get() = File(baseDir, IMPORT_STAGING_DIR_NAME)

    override fun newSnapFileName(): String = "${UUID.randomUUID()}.jpg"

    override fun newDraftFileName(): String = "${UUID.randomUUID()}.jpg"

    override fun createTempCaptureFile(): File {
        val dir = draftsDir
        if (!dir.exists() && !dir.mkdirs() && !dir.isDirectory) {
            throw java.io.IOException("Unable to create drafts directory for capture")
        }
        return File(dir, "${TEMP_PREFIX}capture_${UUID.randomUUID()}.jpg")
    }

    override fun resolveSnapFile(relativeName: String): File = resolveValidatedFile(snapsDir, relativeName)

    override fun resolveDraftFile(relativeName: String): File = resolveValidatedFile(draftsDir, relativeName)

    override fun writeSnapFile(
        relativeName: String,
        writer: (OutputStream) -> Unit,
    ): File = writeAtomic(snapsDir, relativeName, writer)

    override fun writeDraftFile(
        relativeName: String,
        writer: (OutputStream) -> Unit,
    ): File = writeAtomic(draftsDir, relativeName, writer)

    override fun writeSharedFile(writer: (OutputStream) -> Unit): File = writeAtomic(sharedDir, "${UUID.randomUUID()}.jpg", writer)

    override fun copyDraftToSnap(
        draftRelativeName: String,
        snapRelativeName: String,
    ): File {
        val source = resolveDraftFile(draftRelativeName)
        require(source.isFile) { "Draft file does not exist: $draftRelativeName" }
        return writeSnapFile(snapRelativeName) { out ->
            source.inputStream().use { input -> input.copyTo(out) }
        }
    }

    override fun copySnapToDraft(
        snapRelativeName: String,
        draftRelativeName: String,
    ): File {
        val source = resolveSnapFile(snapRelativeName)
        require(source.isFile) { "Snap file does not exist: $snapRelativeName" }
        return writeDraftFile(draftRelativeName) { out ->
            source.inputStream().use { input -> input.copyTo(out) }
        }
    }

    override fun deleteSnapFile(relativeName: String): Boolean {
        val file = resolveSnapFile(relativeName)
        return !file.exists() || file.delete()
    }

    override fun deleteDraftFile(relativeName: String): Boolean {
        val file = resolveDraftFile(relativeName)
        return !file.exists() || file.delete()
    }

    override fun listSnapFiles(): List<String> = listRegularFiles(snapsDir)

    override fun listDraftFiles(): List<String> = listRegularFiles(draftsDir)

    override fun purgeExpiredSharedFiles(cutoffMillis: Long): Int {
        val dir = sharedDir
        if (!dir.isDirectory) return 0
        var deletedCount = 0
        dir.listFiles()?.forEach { file ->
            if (file.isFile && file.lastModified() < cutoffMillis) {
                if (file.delete()) {
                    deletedCount++
                }
            }
        }
        return deletedCount
    }

    override fun purgeExpiredTempFiles(cutoffMillis: Long): Int {
        var deletedCount = 0
        listOf(snapsDir, draftsDir, sharedDir).forEach { dir ->
            if (!dir.isDirectory) return@forEach
            dir.listFiles()?.forEach { file ->
                if (file.isFile && file.name.startsWith(TEMP_PREFIX) && file.lastModified() < cutoffMillis) {
                    if (file.delete()) {
                        deletedCount++
                    }
                }
            }
        }
        return deletedCount
    }

    override fun createImportStagingDir(): File {
        val dir = File(importStagingDir, UUID.randomUUID().toString())
        if (!dir.exists() && !dir.mkdirs() && !dir.isDirectory) {
            throw java.io.IOException("Unable to create import staging directory")
        }
        return dir
    }

    override fun writeStagedFile(
        stagingDir: File,
        writer: (OutputStream) -> Unit,
    ): String {
        val validatedDir = validateStagingDir(stagingDir)
        val stagedName = "${UUID.randomUUID()}.jpg"
        writeAtomic(validatedDir, stagedName, writer)
        return stagedName
    }

    override fun moveStagedFileToSnaps(
        stagingDir: File,
        stagedName: String,
    ): String {
        val validatedDir = validateStagingDir(stagingDir)
        val source = resolveValidatedFile(validatedDir, stagedName)
        require(source.isFile) { "Staged file does not exist: $stagedName" }
        val targetDir = snapsDir
        if (!targetDir.exists() && !targetDir.mkdirs() && !targetDir.isDirectory) {
            throw java.io.IOException("Unable to create snaps directory")
        }
        val newSnapName = newSnapFileName()
        val target = resolveSnapFile(newSnapName)
        moveAtomically(source, target)
        return newSnapName
    }

    override fun deleteImportStagingDir(stagingDir: File) {
        val validatedDir = validateStagingDir(stagingDir)
        validatedDir.deleteRecursively()
    }

    override fun purgeImportStaging(): Int {
        val root = importStagingDir
        if (!root.isDirectory) return 0
        var deletedCount = 0
        root.listFiles()?.forEach { entry ->
            if (entry.deleteRecursively()) {
                deletedCount++
            }
        }
        return deletedCount
    }

    override fun usableSpaceBytes(): Long {
        if (!baseDir.exists()) {
            baseDir.mkdirs()
        }
        return baseDir.usableSpace
    }

    private fun validateStagingDir(stagingDir: File): File {
        val canonicalRoot = importStagingDir.canonicalFile
        val canonicalCandidate = stagingDir.canonicalFile
        require(canonicalCandidate.parentFile == canonicalRoot) {
            "Staging directory must be a direct child of $IMPORT_STAGING_DIR_NAME: ${stagingDir.path}"
        }
        validateRelativeName(canonicalCandidate.name)
        return stagingDir
    }

    private fun listRegularFiles(dir: File): List<String> {
        if (!dir.isDirectory) return emptyList()
        return dir
            .listFiles()
            ?.asSequence()
            ?.filter { it.isFile && !it.name.startsWith(TEMP_PREFIX) }
            ?.map { it.name }
            ?.sorted()
            ?.toList()
            .orEmpty()
    }

    private fun writeAtomic(
        dir: File,
        relativeName: String,
        writer: (OutputStream) -> Unit,
    ): File {
        val target = resolveValidatedFile(dir, relativeName)
        if (!dir.exists() && !dir.mkdirs() && !dir.isDirectory) {
            throw java.io.IOException("Unable to create storage directory: ${dir.name}")
        }
        val tempFile = File(dir, "$TEMP_PREFIX${UUID.randomUUID()}")
        try {
            FileOutputStream(tempFile).use { fos ->
                writer(fos)
                fos.flush()
                fos.fd.sync()
            }
            moveAtomically(tempFile, target)
            return target
        } catch (t: Throwable) {
            tempFile.delete()
            throw t
        }
    }

    private fun moveAtomically(
        source: File,
        target: File,
    ) {
        try {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
            )
        }
    }

    private fun resolveValidatedFile(
        dir: File,
        relativeName: String,
    ): File {
        validateRelativeName(relativeName)
        val candidate = File(dir, relativeName)
        val canonicalDir = dir.canonicalFile
        val canonicalCandidate = candidate.canonicalFile
        require(canonicalCandidate.parentFile == canonicalDir) {
            "Path escapes target directory: $relativeName"
        }
        return candidate
    }

    private fun validateRelativeName(relativeName: String) {
        require(relativeName.isNotBlank()) { "Relative filename must not be blank" }
        require(relativeName == relativeName.trim()) { "Relative filename must not have leading/trailing whitespace" }
        require(!relativeName.startsWith("/") && !relativeName.startsWith("\\")) {
            "Absolute paths are not allowed: $relativeName"
        }
        require(!relativeName.contains("/") && !relativeName.contains("\\")) {
            "Path separators are not allowed: $relativeName"
        }
        require(!relativeName.contains("..")) {
            "Parent directory segments are not allowed: $relativeName"
        }
        require(!relativeName.startsWith(".")) {
            "Hidden or relative dot filenames are not allowed: $relativeName"
        }
    }

    private companion object {
        const val SNAPS_DIR_NAME = "snaps"
        const val DRAFTS_DIR_NAME = "drafts"
        const val SHARED_DIR_NAME = "shared"
        const val IMPORT_STAGING_DIR_NAME = "import_staging"
        const val TEMP_PREFIX = ".tmp_"
    }
}
