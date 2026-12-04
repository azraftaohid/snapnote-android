package me.azraftaohid.snapnote.core.rendering

import android.content.Context
import android.graphics.Typeface
import androidx.annotation.FontRes
import androidx.core.content.res.ResourcesCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import me.azraftaohid.snapnote.R
import me.azraftaohid.snapnote.core.model.TextFontOption
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FontProvider
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) {
        private val cache = ConcurrentHashMap<TextFontOption, Typeface>()

        @FontRes
        fun fontRes(option: TextFontOption): Int =
            when (option) {
                TextFontOption.DISPLAY_GROTESK -> R.font.space_grotesk
                TextFontOption.CLEAN_SANS -> R.font.plus_jakarta_sans
                TextFontOption.MARKER_HAND -> R.font.permanent_marker
                TextFontOption.MONO_CODE -> R.font.jetbrains_mono
            }

        fun typeface(option: TextFontOption): Typeface =
            cache.getOrPut(option) {
                runCatching {
                    ResourcesCompat.getFont(context, fontRes(option))
                }.getOrNull() ?: Typeface.DEFAULT_BOLD
            }
    }
