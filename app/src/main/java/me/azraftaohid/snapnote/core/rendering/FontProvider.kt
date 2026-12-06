package me.azraftaohid.snapnote.core.rendering

import android.content.Context
import android.graphics.Typeface
import android.os.Looper
import androidx.annotation.FontRes
import androidx.core.content.res.ResourcesCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.azraftaohid.snapnote.R
import me.azraftaohid.snapnote.core.common.ApplicationScope
import me.azraftaohid.snapnote.core.common.IoDispatcher
import me.azraftaohid.snapnote.core.model.TextFontOption
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FontProvider {
    private val context: Context
    private val ioDispatcher: CoroutineDispatcher
    private val preloadScope: CoroutineScope?

    @Inject
    constructor(
        @ApplicationContext context: Context,
        @IoDispatcher ioDispatcher: CoroutineDispatcher,
        @ApplicationScope appScope: CoroutineScope,
    ) {
        this.context = context
        this.ioDispatcher = ioDispatcher
        this.preloadScope = appScope
    }

    constructor(
        context: Context,
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    ) {
        this.context = context
        this.ioDispatcher = ioDispatcher
        this.preloadScope = null
    }

    private val cache = ConcurrentHashMap<TextFontOption, Typeface>()
    private val preloadTriggered = AtomicBoolean(false)
    private val _loadedVersion = MutableStateFlow(0)
    val loadedVersion: StateFlow<Int> = _loadedVersion.asStateFlow()

    @FontRes
    fun fontRes(option: TextFontOption): Int =
        when (option) {
            TextFontOption.DISPLAY_GROTESK -> R.font.space_grotesk
            TextFontOption.CLEAN_SANS -> R.font.plus_jakarta_sans
            TextFontOption.MARKER_HAND -> R.font.permanent_marker
            TextFontOption.MONO_CODE -> R.font.jetbrains_mono
        }

    fun cachedTypeface(option: TextFontOption): Typeface? = cache[option]

    suspend fun preloadAll() {
        withContext(ioDispatcher) {
            var loadedAny = false
            TextFontOption.entries.forEach { option ->
                if (!cache.containsKey(option)) {
                    val loaded = loadFromResources(option)
                    if (loaded != null) {
                        cache[option] = loaded
                        loadedAny = true
                    }
                }
            }
            if (loadedAny) {
                _loadedVersion.update { it + 1 }
            }
        }
    }

    fun typeface(option: TextFontOption): Typeface {
        cache[option]?.let { return it }
        if (isMainThread()) {
            triggerPreloadIfPossible()
            return fallbackTypeface(option)
        }
        val loaded = loadFromResources(option)
        if (loaded != null) {
            cache[option] = loaded
            _loadedVersion.update { it + 1 }
            return loaded
        }
        return fallbackTypeface(option)
    }

    private fun triggerPreloadIfPossible() {
        val scope = preloadScope ?: return
        if (preloadTriggered.compareAndSet(false, true)) {
            scope.launch(ioDispatcher) {
                preloadAll()
            }
        }
    }

    private fun isMainThread(): Boolean = Looper.myLooper() == Looper.getMainLooper()

    private fun loadFromResources(option: TextFontOption): Typeface? =
        runCatching {
            ResourcesCompat.getFont(context, fontRes(option))
        }.getOrNull()

    private fun fallbackTypeface(option: TextFontOption): Typeface =
        when (option) {
            TextFontOption.MONO_CODE -> Typeface.MONOSPACE
            TextFontOption.DISPLAY_GROTESK,
            TextFontOption.CLEAN_SANS,
            TextFontOption.MARKER_HAND,
            -> Typeface.DEFAULT_BOLD
        }
}
