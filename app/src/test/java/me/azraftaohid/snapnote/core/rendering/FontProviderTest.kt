package me.azraftaohid.snapnote.core.rendering

import android.content.Context
import android.graphics.Typeface
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import me.azraftaohid.snapnote.core.model.TextFontOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FontProviderTest {
    @Test
    fun mainThreadTypeface_beforePreload_returnsFallbackWithoutBlockingDiskRead() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val provider = FontProvider(context)

        val displayFallback = provider.typeface(TextFontOption.DISPLAY_GROTESK)
        val monoFallback = provider.typeface(TextFontOption.MONO_CODE)

        assertEquals(Typeface.DEFAULT_BOLD, displayFallback)
        assertEquals(Typeface.MONOSPACE, monoFallback)
        // Cache remains empty because Main thread must never synchronously load font resources.
        TextFontOption.entries.forEach { option ->
            assertNull("Expected no Main-thread cache population for $option", provider.cachedTypeface(option))
        }
    }

    @Test
    fun preloadAll_onIoDispatcher_populatesCacheAndUpdatesLoadedVersion() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val ioDispatcher = StandardTestDispatcher(testScheduler)
            val provider = FontProvider(context = context, ioDispatcher = ioDispatcher)

            assertEquals(0, provider.loadedVersion.value)
            provider.preloadAll()

            TextFontOption.entries.forEach { option ->
                val cached = provider.cachedTypeface(option)
                assertNotNull("Expected preloaded typeface for $option", cached)
                assertEquals(cached, provider.typeface(option))
            }
            assertTrue(provider.loadedVersion.value > 0)
        }

    @Test
    fun backgroundThreadTypeface_loadsAndCachesDirectly() =
        runBlocking(Dispatchers.IO) {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val provider = FontProvider(context)

            val loaded = provider.typeface(TextFontOption.DISPLAY_GROTESK)
            assertNotNull(loaded)
            assertEquals(loaded, provider.cachedTypeface(TextFontOption.DISPLAY_GROTESK))
        }
}
