package me.azraftaohid.snapnote.core.data.backup

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileNotFoundException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DocumentStreamProviderTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun openOutput_fallsBackToWriteModeWhenWtThrows() {
        val authority = "me.azraftaohid.snapnote.test.backupdocs"
        val provider =
            Robolectric
                .buildContentProvider(FallbackModeContentProvider::class.java)
                .create(authority)
                .get()
        val targetFile = tempFolder.newFile("backup.zip")
        provider.backingFile = targetFile
        provider.rejectWtException = { IllegalArgumentException("wt unsupported") }

        val streamProvider = ContentResolverDocumentStreamProvider(ApplicationProvider.getApplicationContext())
        val uri = "content://$authority/doc/1"
        val payload = byteArrayOf(1, 2, 3, 4)

        streamProvider.openOutput(uri).use { out ->
            out.write(payload)
        }

        assertEquals(listOf("wt", "w"), provider.requestedModes)
        assertArrayEquals(payload, targetFile.readBytes())

        // Also verify fallback on UnsupportedOperationException and FileNotFoundException
        provider.requestedModes.clear()
        provider.rejectWtException = { UnsupportedOperationException("no truncate") }
        streamProvider.openOutput(uri).use { it.write(byteArrayOf(5, 6)) }
        assertEquals(listOf("wt", "w"), provider.requestedModes)

        provider.requestedModes.clear()
        provider.backingFile = tempFolder.newFile("backup-fnf.zip")
        provider.rejectWtException = { FileNotFoundException("wt rejected") }
        streamProvider.openOutput(uri).use { it.write(byteArrayOf(7, 8)) }
        assertEquals(listOf("wt", "w"), provider.requestedModes)

        // Verify openInput reads back
        val readBack = streamProvider.openInput(uri).use { it.readBytes() }
        assertArrayEquals(byteArrayOf(7, 8), readBack)
    }

    private class FallbackModeContentProvider : ContentProvider() {
        lateinit var backingFile: File
        var rejectWtException: (() -> Exception)? = null
        val requestedModes = mutableListOf<String>()

        override fun onCreate(): Boolean = true

        override fun openFile(
            uri: Uri,
            mode: String,
        ): ParcelFileDescriptor {
            requestedModes += mode
            if (mode == "wt") {
                rejectWtException?.invoke()?.let { throw it }
            }
            return ParcelFileDescriptor.open(backingFile, ParcelFileDescriptor.parseMode(mode))
        }

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?,
        ): Cursor? = null

        override fun getType(uri: Uri): String = "application/zip"

        override fun insert(
            uri: Uri,
            values: ContentValues?,
        ): Uri? = null

        override fun delete(
            uri: Uri,
            selection: String?,
            selectionArgs: Array<out String>?,
        ): Int = 0

        override fun update(
            uri: Uri,
            values: ContentValues?,
            selection: String?,
            selectionArgs: Array<out String>?,
        ): Int = 0
    }
}
