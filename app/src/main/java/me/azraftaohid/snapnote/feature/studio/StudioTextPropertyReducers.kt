package me.azraftaohid.snapnote.feature.studio

import me.azraftaohid.snapnote.core.model.AnnotationDoc
import me.azraftaohid.snapnote.core.model.TextBgStyle
import me.azraftaohid.snapnote.core.model.TextFontOption
import me.azraftaohid.snapnote.core.rendering.AnnotationRenderSpec

internal fun reduceScaleTextOverlay(
    doc: AnnotationDoc,
    id: String,
    zoomFactor: Float,
): Pair<AnnotationDoc, Float?> {
    var updatedSizeSp: Float? = null
    val nextDoc =
        doc.copy(
            textOverlays =
                doc.textOverlays.map { item ->
                    if (item.id == id) {
                        val newSize =
                            (item.fontSizeSp * zoomFactor).coerceIn(
                                AnnotationRenderSpec.TEXT_MIN_FONT_SIZE_SP,
                                AnnotationRenderSpec.TEXT_MAX_FONT_SIZE_SP,
                            )
                        updatedSizeSp = newSize
                        item.copy(fontSizeSp = newSize)
                    } else {
                        item
                    }
                },
        )
    return nextDoc to updatedSizeSp
}

internal fun reduceTextColorDoc(
    doc: AnnotationDoc,
    editingId: String,
    colorArgb: Int,
): AnnotationDoc =
    doc.copy(
        textOverlays =
            doc.textOverlays.map { item ->
                if (item.id == editingId) item.copy(colorArgb = colorArgb) else item
            },
    )

internal fun reduceTextBgStyleDoc(
    doc: AnnotationDoc,
    editingId: String,
    style: TextBgStyle,
): AnnotationDoc =
    doc.copy(
        textOverlays =
            doc.textOverlays.map { item ->
                if (item.id == editingId) item.copy(bgStyle = style) else item
            },
    )

internal fun reduceTextFontDoc(
    doc: AnnotationDoc,
    editingId: String,
    font: TextFontOption,
): AnnotationDoc =
    doc.copy(
        textOverlays =
            doc.textOverlays.map { item ->
                if (item.id == editingId) item.copy(fontOption = font) else item
            },
    )

internal fun reduceTextSizeDoc(
    doc: AnnotationDoc,
    editingId: String,
    sizeSp: Float,
): AnnotationDoc =
    doc.copy(
        textOverlays =
            doc.textOverlays.map { item ->
                if (item.id == editingId) item.copy(fontSizeSp = sizeSp) else item
            },
    )
