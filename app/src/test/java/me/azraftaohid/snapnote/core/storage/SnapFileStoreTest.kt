package me.azraftaohid.snapnote.core.storage

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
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
}
