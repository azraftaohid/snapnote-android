package me.azraftaohid.snapnote.core.rendering

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import me.azraftaohid.snapnote.R
import me.azraftaohid.snapnote.core.model.AnnotationDoc
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Formats localized fallback captions for saved and shared snaps without passing [Context]
 * into ViewModels.
 */
@Singleton
class SnapCaptionFormatter internal constructor(
    private val textSeparatorProvider: () -> String,
    private val sketchCaptionProvider: (Int) -> String,
    private val defaultCaptionProvider: () -> String,
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) : this(
        textSeparatorProvider = { context.getString(R.string.snap_caption_text_separator) },
        sketchCaptionProvider = { count ->
            context.resources.getQuantityString(R.plurals.snap_caption_freehand_sketch, count, count)
        },
        defaultCaptionProvider = { context.getString(R.string.snap_caption_default) },
    )

    fun format(doc: AnnotationDoc): String {
        val nonEmptyTexts = doc.textOverlays.filter { it.text.isNotBlank() }
        return when {
            nonEmptyTexts.isNotEmpty() -> nonEmptyTexts.joinToString(textSeparatorProvider()) { it.text.trim() }
            doc.strokes.isNotEmpty() -> sketchCaptionProvider(doc.strokes.size)
            else -> defaultCaptionProvider()
        }
    }
}
