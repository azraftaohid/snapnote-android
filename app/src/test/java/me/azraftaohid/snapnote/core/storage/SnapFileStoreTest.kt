package me.azraftaohid.snapnote.core.storage

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class SnapFileStoreTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun atomicWrite_persistsBytesAndLeavesNoTempFiles() {
        val store = DefaultSnapFileStore(tempFolder.root)
        val fileName = store.newSnapFileName()
        val payload = "snap-jpeg-bytes".encodeToByteArray()

        val written = store.writeSnapFile(fileName) { it.write(payload) }

        assertTrue(written.isFile)
        assertArrayEquals(payload, written.readBytes())
        assertEquals(listOf(fileName), store.listSnapFiles())

        val allEntries = File(tempFolder.root, "snaps").listFiles()?.map { it.name }.orEmpty()
        assertEquals(listOf(fileName), allEntries)
    }

    @Test
    fun failedWrite_leavesPriorFileIntactAndCleansTempFile() {
        val store = DefaultSnapFileStore(tempFolder.root)
        val fileName = store.newSnapFileName()
        val original = "original-content".encodeToByteArray()
        store.writeSnapFile(fileName) { it.write(original) }

        try {
            store.writeSnapFile(fileName) { out ->
                out.write("partial".encodeToByteArray())
                throw IOException("simulated disk failure")
            }
            fail("Expected IOException")
        } catch (_: IOException) {
            // Expected
        }

        assertArrayEquals(original, store.resolveSnapFile(fileName).readBytes())
        val allEntries = File(tempFolder.root, "snaps").listFiles()?.map { it.name }.orEmpty()
        assertEquals(listOf(fileName), allEntries)
    }

    @Test
    fun rejectsAbsolutePathsAndParentTraversal() {
        val store = DefaultSnapFileStore(tempFolder.root)
        val invalidNames =
            listOf(
                "",
                "   ",
                "/etc/passwd",
                "\\windows\\system32",
                "../escape.jpg",
                "..",
                ".hidden.jpg",
                "sub/file.jpg",
                "sub\\file.jpg",
                " padded.jpg",
            )

        invalidNames.forEach { bad ->
            try {
                store.resolveSnapFile(bad)
                fail("Expected IllegalArgumentException for snap path '$bad'")
            } catch (_: IllegalArgumentException) {
                // Expected
            }
            try {
                store.resolveDraftFile(bad)
                fail("Expected IllegalArgumentException for draft path '$bad'")
            } catch (_: IllegalArgumentException) {
                // Expected
            }
        }
    }

    @Test
    fun newFileNames_areUniqueUuidJpgNames() {
        val store = DefaultSnapFileStore(tempFolder.root)
        val first = store.newSnapFileName()
        val second = store.newSnapFileName()
        val draft = store.newDraftFileName()

        assertNotEquals(first, second)
        assertTrue(first.endsWith(".jpg"))
        assertTrue(draft.endsWith(".jpg"))
        assertTrue(first.length > 36)
    }

    @Test
    fun copyDraftToSnap_andCopySnapToDraft_roundTripBytes() {
        val store = DefaultSnapFileStore(tempFolder.root)
        val draftName = store.newDraftFileName()
        val snapName = store.newSnapFileName()
        val copiedDraftName = store.newDraftFileName()
        val bytes = byteArrayOf(1, 2, 3, 4, 5, 6)

        store.writeDraftFile(draftName) { it.write(bytes) }
        store.copyDraftToSnap(draftName, snapName)
        store.copySnapToDraft(snapName, copiedDraftName)

        assertArrayEquals(bytes, store.resolveSnapFile(snapName).readBytes())
        assertArrayEquals(bytes, store.resolveDraftFile(copiedDraftName).readBytes())
    }

    @Test
    fun purgeExpiredTempFiles_andPurgeExpiredSharedFiles_sweepAgedTmpFilesOnly() {
        val store = DefaultSnapFileStore(tempFolder.root)
        val cutoffMillis = 1_700_000_000_000L

        val snapsDir = File(tempFolder.root, "snaps").apply { mkdirs() }
        val draftsDir = File(tempFolder.root, "drafts").apply { mkdirs() }
        val sharedDir = File(tempFolder.root, "cache/shared").apply { mkdirs() }

        val agedSnapTmp = File(snapsDir, ".tmp_old_snap").apply { writeText("a") }
        val freshSnapTmp = File(snapsDir, ".tmp_fresh_snap").apply { writeText("b") }
        val agedDraftCaptureTmp = store.createTempCaptureFile().apply { writeText("c") }
        val agedSharedTmp = File(sharedDir, ".tmp_old_share").apply { writeText("d") }
        val freshSharedTmp = File(sharedDir, ".tmp_fresh_share").apply { writeText("e") }
        val agedRegularSnap = store.writeSnapFile(store.newSnapFileName()) { it.write(byteArrayOf(1)) }

        assertTrue(agedSnapTmp.setLastModified(cutoffMillis - 60_000L))
        assertTrue(freshSnapTmp.setLastModified(cutoffMillis + 60_000L))
        assertTrue(agedDraftCaptureTmp.setLastModified(cutoffMillis - 60_000L))
        assertTrue(agedSharedTmp.setLastModified(cutoffMillis - 60_000L))
        assertTrue(freshSharedTmp.setLastModified(cutoffMillis + 60_000L))
        assertTrue(agedRegularSnap.setLastModified(cutoffMillis - 60_000L))

        val purgedShared = store.purgeExpiredSharedFiles(cutoffMillis)
        assertEquals(1, purgedShared)
        assertFalse(agedSharedTmp.exists())
        assertTrue(freshSharedTmp.exists())

        val purgedTemps = store.purgeExpiredTempFiles(cutoffMillis)
        assertEquals(2, purgedTemps)
        assertFalse(agedSnapTmp.exists())
        assertFalse(agedDraftCaptureTmp.exists())
        assertTrue(freshSnapTmp.exists())
        assertTrue(agedRegularSnap.exists())
        assertTrue(draftsDir.isDirectory)
    }

    @Test
    fun importStaging_rejectsTraversalAndOutsideDirectories_andPurgeDeletesAll() {
        val store = DefaultSnapFileStore(tempFolder.root)
        val stagingDir = store.createImportStagingDir()
        assertTrue(stagingDir.isDirectory)

        val stagedName = store.writeStagedFile(stagingDir) { it.write(byteArrayOf(10, 20, 30)) }
        val movedSnapName = store.moveStagedFileToSnaps(stagingDir, stagedName)
        assertArrayEquals(byteArrayOf(10, 20, 30), store.resolveSnapFile(movedSnapName).readBytes())

        // Reject traversal & absolute names on moveStagedFileToSnaps
        val badNames = listOf("../escape.jpg", "/etc/passwd", "sub/file.jpg", ".hidden.jpg", "")
        for (bad in badNames) {
            try {
                store.moveStagedFileToSnaps(stagingDir, bad)
                fail("Expected IllegalArgumentException for stagedName '$bad'")
            } catch (_: IllegalArgumentException) {
                // Expected
            }
        }

        // Reject directories outside import_staging/
        val outsideDirs =
            listOf(
                tempFolder.root,
                File(tempFolder.root, "snaps"),
                File(tempFolder.root, "import_staging"),
                File(tempFolder.root, "import_staging/../snaps"),
            )
        for (outside in outsideDirs) {
            try {
                store.writeStagedFile(outside) { it.write(1) }
                fail("Expected IllegalArgumentException for outside dir '${outside.path}'")
            } catch (_: IllegalArgumentException) {
                // Expected
            }
            try {
                store.deleteImportStagingDir(outside)
                fail("Expected IllegalArgumentException for delete outside dir '${outside.path}'")
            } catch (_: IllegalArgumentException) {
                // Expected
            }
        }

        val secondStagingDir = store.createImportStagingDir()
        store.writeStagedFile(secondStagingDir) { it.write(byteArrayOf(1, 2)) }
        val purged = store.purgeImportStaging()
        assertEquals(2, purged)
        assertFalse(stagingDir.exists())
        assertFalse(secondStagingDir.exists())
    }
}
