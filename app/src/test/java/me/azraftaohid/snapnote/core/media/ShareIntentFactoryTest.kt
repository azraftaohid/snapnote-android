package me.azraftaohid.snapnote.core.media

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import me.azraftaohid.snapnote.core.common.AppResult
import me.azraftaohid.snapnote.core.common.Clock
import me.azraftaohid.snapnote.core.storage.DefaultSnapFileStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ShareIntentFactoryTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var context: Context
    private lateinit var fileStore: DefaultSnapFileStore
    private var nowMillis = 1_700_000_000_000L
    private lateinit var factory: ShareIntentFactory

    @Before
    fun setUp() {
        clearFileProviderCache()
        context = ApplicationProvider.getApplicationContext()
        fileStore = DefaultSnapFileStore(context)
        File(context.filesDir, "snaps").deleteRecursively()
        File(context.cacheDir, "shared").deleteRecursively()
        factory =
            ShareIntentFactory(
                context = context,
                snapFileStore = fileStore,
                clock =
                    object : Clock {
                        override fun nowMillis(): Long = nowMillis
                    },
                ioDispatcher = testDispatcher,
            )
    }

    @Test
    fun createShareChooserIntent_attachesClipDataAndReadGrantForSavedSnapFile() {
        val snapName = fileStore.newSnapFileName()
        val snapFile = fileStore.writeSnapFile(snapName) { it.write(byteArrayOf(1, 2, 3)) }

        val chooser =
            factory.createShareChooserIntent(
                file = snapFile,
                caption = "Coffee Break",
                chooserTitle = "Share Annotated Photo",
            )

        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        assertTrue((chooser.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
        assertNotNull(chooser.clipData)

        @Suppress("DEPRECATION")
        val innerIntent = chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
        assertNotNull(innerIntent)
        assertEquals(Intent.ACTION_SEND, innerIntent!!.action)
        assertEquals("image/jpeg", innerIntent.type)
        assertEquals("Coffee Break", innerIntent.getStringExtra(Intent.EXTRA_TEXT))
        assertTrue((innerIntent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)

        @Suppress("DEPRECATION")
        val extraStream = innerIntent.getParcelableExtra<android.net.Uri>(Intent.EXTRA_STREAM)
        assertNotNull(extraStream)
        assertEquals("${context.packageName}.fileprovider", extraStream!!.authority)
        assertNotNull(innerIntent.clipData)
        assertEquals(1, innerIntent.clipData!!.itemCount)
        assertEquals(extraStream, innerIntent.clipData!!.getItemAt(0).uri)
    }

    @Test
    fun createShareChooserIntent_supportsCacheSharedFile() {
        val sharedFile = fileStore.writeSharedFile { it.write(byteArrayOf(4, 5, 6)) }

        val chooser =
            factory.createShareChooserIntent(
                file = sharedFile,
                caption = "Dirty Share",
                chooserTitle = "Share Annotated Photo",
            )

        @Suppress("DEPRECATION")
        val innerIntent = chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        assertNotNull(innerIntent.clipData)
        assertTrue((innerIntent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
    }

    @Test
    fun purgeExpiredSharedFiles_deletesOlderThan24hAndKeepsFreshFiles() =
        runTest(testDispatcher) {
            val staleFile = fileStore.writeSharedFile { it.write(byteArrayOf(1)) }
            val freshFile = fileStore.writeSharedFile { it.write(byteArrayOf(2)) }

            val over24hMillis = ShareIntentFactory.DEFAULT_SHARED_FILE_MAX_AGE_MILLIS + 60_000L
            assertTrue(staleFile.setLastModified(nowMillis - over24hMillis))
            assertTrue(freshFile.setLastModified(nowMillis - 60_000L))

            val result = factory.purgeExpiredSharedFiles()

            assertTrue(result is AppResult.Success)
            assertEquals(1, (result as AppResult.Success).value)
            assertFalse("Files > 24h old must be purged", staleFile.exists())
            assertTrue("Recent shared files < 24h must remain", freshFile.exists())
        }

    private fun clearFileProviderCache() {
        val field = FileProvider::class.java.getDeclaredField("sCache")
        field.isAccessible = true
        (field.get(null) as? MutableMap<*, *>)?.clear()
    }
}
