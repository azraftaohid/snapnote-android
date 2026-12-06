package me.azraftaohid.snapnote.core.media

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import me.azraftaohid.snapnote.core.common.AppResult
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MediaStoreExporterTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeClient: RecordingMediaStoreClient
    private lateinit var exporter: MediaStoreExporter

    @Before
    fun setUp() {
        fakeClient = RecordingMediaStoreClient()
        exporter = MediaStoreExporter(fakeClient, testDispatcher)
    }

    @Test
    fun exportNewRow_insertsPendingWritesBytesAndClearsPending() =
        runTest(testDispatcher) {
            val payload = byteArrayOf(1, 2, 3, 4, 5)

            val result =
                exporter.exportJpeg(displayName = "snap-1.jpg") { out ->
                    out.write(payload)
                }

            assertTrue(result is AppResult.Success)
            val exportedUri = Uri.parse((result as AppResult.Success).value)
            val row = fakeClient.rows[exportedUri]!!
            assertEquals("snap-1.jpg", row.displayName)
            assertEquals("image/jpeg", row.mimeType)
            assertEquals("${Environment.DIRECTORY_PICTURES}/SnapNote", row.relativePath)
            assertFalse(row.isPending)
            assertArrayEquals(payload, row.bytes)
            assertTrue(fakeClient.deletedUris.isEmpty())
        }

    @Test
    fun exportNewRow_midWriteFailure_deletesPendingUriAndReturnsError() =
        runTest(testDispatcher) {
            val result =
                exporter.exportJpeg(displayName = "broken.jpg") { out ->
                    out.write(byteArrayOf(9, 8))
                    throw IOException("Disk full mid-write")
                }

            assertTrue(result is AppResult.Error)
            assertEquals(1, fakeClient.insertedUris.size)
            val pendingUri = fakeClient.insertedUris.single()
            assertEquals(listOf(pendingUri), fakeClient.deletedUris)
            assertFalse(fakeClient.rows.containsKey(pendingUri))
        }

    @Test
    fun exportNewRow_nullOutputStreamOrFailedClearPending_deletesPendingUri() =
        runTest(testDispatcher) {
            fakeClient.failOpenOutputStream = true
            val nullStreamResult = exporter.exportJpeg(displayName = "null-stream.jpg") { }
            assertTrue(nullStreamResult is AppResult.Error)
            assertEquals(1, fakeClient.deletedUris.size)

            fakeClient.failOpenOutputStream = false
            fakeClient.failMarkNotPending = true
            val clearPendingResult = exporter.exportJpeg(displayName = "pending-stuck.jpg") { it.write(1) }
            assertTrue(clearPendingResult is AppResult.Error)
            assertEquals(2, fakeClient.deletedUris.size)
        }

    @Test
    fun exportExistingGalleryUri_performsAtomicSwapAndDeletesOldUriAfterPublish() =
        runTest(testDispatcher) {
            val originalBytes = byteArrayOf(10, 20)
            val existingUri = fakeClient.seedExistingRow("old.jpg", originalBytes)
            val updatedBytes = byteArrayOf(30, 40, 50)

            val result =
                exporter.exportJpeg(
                    displayName = "new.jpg",
                    existingGalleryUri = existingUri.toString(),
                ) { out ->
                    out.write(updatedBytes)
                }

            assertTrue(result is AppResult.Success)
            val newUri = Uri.parse((result as AppResult.Success).value)
            assertTrue("Atomic swap must return a new gallery URI", newUri != existingUri)
            assertEquals(listOf(newUri), fakeClient.insertedUris)
            assertFalse("Prior row must never be opened for in-place write", existingUri in fakeClient.openedUris)
            assertFalse(fakeClient.rows[newUri]!!.isPending)
            assertArrayEquals(updatedBytes, fakeClient.rows[newUri]!!.bytes)
            assertEquals(listOf(existingUri), fakeClient.deletedUris)
            assertFalse(
                "Old URI must only be deleted after the new row is published (IS_PENDING=0)",
                fakeClient.newRowWasPendingWhenDeleted[existingUri] ?: true,
            )
        }

    @Test
    fun exportExistingGalleryUri_deleteOldSecurityException_stillSucceedsWithNewUri() =
        runTest(testDispatcher) {
            val originalBytes = byteArrayOf(7, 7, 7)
            val existingUri = fakeClient.seedExistingRow("prior.jpg", originalBytes)
            fakeClient.securityExceptionOnDeleteUris += existingUri

            val replacementBytes = byteArrayOf(8, 8, 8, 8)
            val result =
                exporter.exportJpeg(
                    displayName = "re-saved.jpg",
                    existingGalleryUri = existingUri.toString(),
                ) { out ->
                    out.write(replacementBytes)
                }

            assertTrue(result is AppResult.Success)
            val newUri = Uri.parse((result as AppResult.Success).value)
            assertTrue(newUri != existingUri)
            assertFalse(fakeClient.rows[newUri]!!.isPending)
            assertArrayEquals(replacementBytes, fakeClient.rows[newUri]!!.bytes)
            // Prior photo remains untouched when MediaStore denies delete
            assertTrue(fakeClient.rows.containsKey(existingUri))
            assertArrayEquals(originalBytes, fakeClient.rows[existingUri]!!.bytes)
        }

    @Test
    fun exportExistingGalleryUri_midWriteFailure_preservesOriginalBytesAndNeverDeletesPriorPhoto() =
        runTest(testDispatcher) {
            val originalBytes = byteArrayOf(42, 43, 44, 45)
            val existingUri = fakeClient.seedExistingRow("prior.jpg", originalBytes)

            val result =
                exporter.exportJpeg(
                    displayName = "fail.jpg",
                    existingGalleryUri = existingUri.toString(),
                ) { out ->
                    out.write(byteArrayOf(99, 100))
                    throw IOException("Disk full mid-write")
                }

            assertTrue(result is AppResult.Error)
            assertFalse("Existing galleryUri must NEVER be opened for writing", existingUri in fakeClient.openedUris)
            assertFalse("Existing galleryUri must NEVER be deleted", existingUri in fakeClient.deletedUris)
            assertTrue(fakeClient.rows.containsKey(existingUri))
            assertArrayEquals(
                "Prior gallery photo bytes must remain completely intact on mid-write failure",
                originalBytes,
                fakeClient.rows[existingUri]!!.bytes,
            )
            assertEquals(1, fakeClient.insertedUris.size)
            assertEquals(fakeClient.insertedUris, fakeClient.deletedUris)
        }

    @Test
    fun export_rethrowsCancellationException() =
        runTest(testDispatcher) {
            var threwCancellation = false
            try {
                exporter.exportJpeg(displayName = "cancel.jpg") {
                    throw CancellationException("Cancelled by caller")
                }
            } catch (_: CancellationException) {
                threwCancellation = true
            }
            assertTrue(threwCancellation)
            assertEquals(fakeClient.insertedUris, fakeClient.deletedUris)
        }

    @Test
    fun contentResolverClient_writesAndClearsPendingAgainstContentProvider() =
        runBlocking {
            val provider =
                Robolectric
                    .buildContentProvider(FakeMediaContentProvider::class.java)
                    .create(MediaStore.AUTHORITY)
                    .get()
            provider.setRootDir(tempFolder.newFolder("mediastore"))

            val client = ContentResolverMediaStoreClient(ApplicationProvider.getApplicationContext())
            val realExporter = MediaStoreExporter(client, Dispatchers.IO)
            val bytes = byteArrayOf(11, 22, 33, 44)

            val result = realExporter.exportJpeg(displayName = "provider-test.jpg") { it.write(bytes) }
            assertTrue(result is AppResult.Success)
            val uri = Uri.parse((result as AppResult.Success).value)
            assertEquals(0, provider.pendingByUri[uri])
            assertArrayEquals(bytes, provider.fileByUri[uri]!!.readBytes())
        }

    private class RecordingMediaStoreClient : MediaStoreClient {
        data class Row(
            val displayName: String,
            val mimeType: String,
            val relativePath: String,
            var isPending: Boolean,
            var bytes: ByteArray,
        )

        val rows = linkedMapOf<Uri, Row>()
        val insertedUris = mutableListOf<Uri>()
        val openedUris = mutableListOf<Uri>()
        val deletedUris = mutableListOf<Uri>()
        val failOpenForUris = mutableSetOf<Uri>()
        val securityExceptionOnDeleteUris = mutableSetOf<Uri>()
        val newRowWasPendingWhenDeleted = mutableMapOf<Uri, Boolean>()
        var failOpenOutputStream: Boolean = false
        var failMarkNotPending: Boolean = false
        private var nextId = 1

        fun seedExistingRow(
            displayName: String,
            bytes: ByteArray,
        ): Uri {
            val uri = Uri.parse("content://media/external/images/media/${nextId++}")
            rows[uri] =
                Row(
                    displayName = displayName,
                    mimeType = "image/jpeg",
                    relativePath = "${Environment.DIRECTORY_PICTURES}/SnapNote",
                    isPending = false,
                    bytes = bytes.copyOf(),
                )
            return uri
        }

        override fun insertPendingImage(
            displayName: String,
            mimeType: String,
            relativePath: String,
        ): Uri? {
            val uri = Uri.parse("content://media/external/images/media/${nextId++}")
            insertedUris += uri
            rows[uri] =
                Row(
                    displayName = displayName,
                    mimeType = mimeType,
                    relativePath = relativePath,
                    isPending = true,
                    bytes = byteArrayOf(),
                )
            return uri
        }

        override fun openOutputStream(
            uri: Uri,
            mode: String,
        ): OutputStream? {
            openedUris += uri
            if (failOpenOutputStream || uri in failOpenForUris) return null
            val row = rows[uri] ?: return null
            if ('t' in mode) {
                // Faithfully simulate OS truncation on "wt" open so tests cannot mask truncation bugs.
                row.bytes = byteArrayOf()
            }
            return object : ByteArrayOutputStream() {
                override fun close() {
                    super.close()
                    row.bytes = toByteArray()
                }
            }
        }

        override fun markNotPending(uri: Uri): Boolean {
            if (failMarkNotPending) return false
            val row = rows[uri] ?: return false
            row.isPending = false
            return true
        }

        override fun delete(uri: Uri): Int {
            if (uri in securityExceptionOnDeleteUris) {
                throw SecurityException("Caller does not own $uri")
            }
            val latestInserted = insertedUris.lastOrNull()
            if (latestInserted != null) {
                newRowWasPendingWhenDeleted[uri] = rows[latestInserted]?.isPending ?: true
            }
            deletedUris += uri
            return if (rows.remove(uri) != null) 1 else 0
        }
    }

    private class FakeMediaContentProvider : ContentProvider() {
        private var rootDir: File = File(System.getProperty("java.io.tmpdir"), "fake-media-${System.nanoTime()}")
        val fileByUri = linkedMapOf<Uri, File>()
        val pendingByUri = linkedMapOf<Uri, Int>()
        private var nextId = 1

        fun setRootDir(dir: File) {
            rootDir = dir
            rootDir.mkdirs()
        }

        override fun onCreate(): Boolean {
            rootDir.mkdirs()
            return true
        }

        override fun insert(
            uri: Uri,
            values: ContentValues?,
        ): Uri {
            val id = nextId++
            val rowUri = Uri.withAppendedPath(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id.toString())
            val file = File(rootDir, "$id.jpg").apply { createNewFile() }
            fileByUri[rowUri] = file
            pendingByUri[rowUri] = values?.getAsInteger(MediaStore.MediaColumns.IS_PENDING) ?: 0
            return rowUri
        }

        override fun openFile(
            uri: Uri,
            mode: String,
        ): ParcelFileDescriptor {
            val file = fileByUri[uri] ?: throw java.io.FileNotFoundException(uri.toString())
            return ParcelFileDescriptor.open(file, ParcelFileDescriptor.parseMode(mode))
        }

        override fun update(
            uri: Uri,
            values: ContentValues?,
            selection: String?,
            selectionArgs: Array<out String>?,
        ): Int {
            if (uri !in fileByUri) return 0
            values?.getAsInteger(MediaStore.MediaColumns.IS_PENDING)?.let {
                pendingByUri[uri] = it
            }
            return 1
        }

        override fun delete(
            uri: Uri,
            selection: String?,
            selectionArgs: Array<out String>?,
        ): Int {
            val removed = fileByUri.remove(uri) ?: return 0
            removed.delete()
            pendingByUri.remove(uri)
            return 1
        }

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?,
        ): Cursor? = null

        override fun getType(uri: Uri): String = "image/jpeg"
    }
}
