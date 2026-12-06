package me.azraftaohid.snapnote.feature.studio

import android.graphics.Bitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import me.azraftaohid.snapnote.core.common.AppResult
import me.azraftaohid.snapnote.core.data.DraftRepository
import me.azraftaohid.snapnote.core.data.SnapRepository
import me.azraftaohid.snapnote.core.media.BoundedBitmapDecoder
import me.azraftaohid.snapnote.core.media.MediaStoreExporter
import me.azraftaohid.snapnote.core.model.AnnotationDoc
import me.azraftaohid.snapnote.core.model.CameraAspectRatio
import me.azraftaohid.snapnote.core.model.Draft
import me.azraftaohid.snapnote.core.model.Snap
import me.azraftaohid.snapnote.core.rendering.AnnotationRenderer
import me.azraftaohid.snapnote.core.rendering.SnapCaptionFormatter
import me.azraftaohid.snapnote.core.rendering.TimestampFormatter
import me.azraftaohid.snapnote.core.storage.SnapFileStore
import java.io.File

internal sealed interface LoadedSessionPayload {
    data class LoadedDraft(
        val draft: Draft,
        val existingSnap: Snap?,
        val bitmap: Bitmap,
        val formattedStamp: String,
    ) : LoadedSessionPayload

    data class LoadedSnap(
        val snap: Snap,
        val bitmap: Bitmap,
        val formattedStamp: String,
    ) : LoadedSessionPayload

    data object LoadFailure : LoadedSessionPayload
}

internal class StudioMediaCoordinator(
    private val draftRepository: DraftRepository,
    private val snapRepository: SnapRepository,
    private val snapFileStore: SnapFileStore,
    private val boundedBitmapDecoder: BoundedBitmapDecoder,
    private val mediaStoreExporter: MediaStoreExporter,
    private val annotationRenderer: AnnotationRenderer,
    private val timestampFormatter: TimestampFormatter,
    private val snapCaptionFormatter: SnapCaptionFormatter,
    private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun loadInitialPayload(
        draftId: String,
        savedSnapId: String?,
    ): LoadedSessionPayload {
        val draftResult = draftRepository.getDraft(draftId)
        val draft = (draftResult as? AppResult.Success)?.value

        if (draft != null) {
            val (baseFile, formattedStamp) =
                withContext(ioDispatcher) {
                    snapFileStore.resolveDraftFile(draft.baseFile) to
                        timestampFormatter.format(draft.createdAtMillis)
                }
            val decoded = decodeEditingBitmap(baseFile) ?: return LoadedSessionPayload.LoadFailure
            val existingSnap =
                (draft.snapId ?: savedSnapId)?.let { id ->
                    (snapRepository.getSnap(id) as? AppResult.Success)?.value
                }
            return LoadedSessionPayload.LoadedDraft(
                draft = draft,
                existingSnap = existingSnap,
                bitmap = decoded,
                formattedStamp = formattedStamp,
            )
        }

        if (savedSnapId != null) {
            val existingSnap = (snapRepository.getSnap(savedSnapId) as? AppResult.Success)?.value
            if (existingSnap != null) {
                val (baseFile, formattedStamp) =
                    withContext(ioDispatcher) {
                        snapFileStore.resolveSnapFile(existingSnap.baseFile) to
                            timestampFormatter.format(existingSnap.createdAtMillis)
                    }
                val decoded = decodeEditingBitmap(baseFile)
                if (decoded != null) {
                    return LoadedSessionPayload.LoadedSnap(
                        snap = existingSnap,
                        bitmap = decoded,
                        formattedStamp = formattedStamp,
                    )
                }
            }
        }

        return LoadedSessionPayload.LoadFailure
    }

    suspend fun renderAndPersistSnap(
        baseBitmap: Bitmap,
        doc: AnnotationDoc,
        stampText: String?,
        existingSnapId: String?,
        draftBaseFile: String?,
        createdAtMillis: Long,
    ): AppResult<Snap> {
        val rendered =
            try {
                annotationRenderer.renderToBitmap(
                    baseBitmap = baseBitmap,
                    doc = doc,
                    stamp = stampText,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                return AppResult.Error(t)
            }

        return try {
            val draftSourceFile =
                draftBaseFile
                    ?.let { runCatching { snapFileStore.resolveDraftFile(it) }.getOrNull() }
                    ?.takeIf { it.isFile }

            snapRepository.saveSnap(
                snapId = existingSnapId,
                baseFileWriter = { out ->
                    if (draftSourceFile != null && draftSourceFile.isFile) {
                        draftSourceFile.inputStream().use { input -> input.copyTo(out) }
                    } else {
                        check(baseBitmap.compress(Bitmap.CompressFormat.JPEG, BASE_JPEG_QUALITY, out)) {
                            "Failed to encode base JPEG"
                        }
                    }
                },
                renderFileWriter = { out ->
                    check(rendered.compress(Bitmap.CompressFormat.JPEG, RENDER_JPEG_QUALITY, out)) {
                        "Failed to encode rendered JPEG"
                    }
                },
                width = rendered.width,
                height = rendered.height,
                caption = snapCaptionFormatter.format(doc),
                annotations = doc,
                createdAtMillis = createdAtMillis,
            )
        } finally {
            if (!rendered.isRecycled) {
                rendered.recycle()
            }
        }
    }

    suspend fun exportToGallery(savedSnap: Snap): StudioSaveConfirmation {
        val exportResult =
            mediaStoreExporter.exportJpeg(
                displayName = savedSnap.renderFile,
                existingGalleryUri = savedSnap.galleryUri,
                writer = { out ->
                    val renderFile = snapFileStore.resolveSnapFile(savedSnap.renderFile)
                    renderFile.inputStream().use { input -> input.copyTo(out) }
                },
            )

        return when (exportResult) {
            is AppResult.Success -> {
                val exportedUri = exportResult.value
                if (exportedUri != savedSnap.galleryUri) {
                    snapRepository.updateGalleryUri(savedSnap.id, exportedUri)
                }
                StudioSaveConfirmation.SAVED_TO_GALLERY
            }

            is AppResult.Error -> {
                StudioSaveConfirmation.SAVED_IN_APP_ONLY
            }
        }
    }

    suspend fun prepareShareFile(
        baseBitmap: Bitmap,
        docToShare: AnnotationDoc,
        stampText: String?,
        savedRenderFile: String?,
        canReuseSavedRender: Boolean,
    ): Pair<File, String> {
        val resolvedCaption = snapCaptionFormatter.format(docToShare)
        if (canReuseSavedRender && savedRenderFile != null) {
            val candidate = snapFileStore.resolveSnapFile(savedRenderFile)
            if (candidate.isFile) {
                return candidate to resolvedCaption
            }
        }
        val rendered =
            annotationRenderer.renderToBitmap(
                baseBitmap = baseBitmap,
                doc = docToShare,
                stamp = stampText,
            )
        val writtenFile =
            try {
                snapFileStore.writeSharedFile { out ->
                    check(rendered.compress(Bitmap.CompressFormat.JPEG, RENDER_JPEG_QUALITY, out)) {
                        "Failed to write shared JPEG"
                    }
                }
            } finally {
                if (!rendered.isRecycled) {
                    rendered.recycle()
                }
            }
        return writtenFile to resolvedCaption
    }

    private suspend fun decodeEditingBitmap(file: File): Bitmap? =
        when (
            val result =
                boundedBitmapDecoder.decodeFile(
                    file = file,
                    aspectRatio = CameraAspectRatio.FULL,
                )
        ) {
            is AppResult.Success -> result.value.bitmap
            is AppResult.Error -> null
        }

    companion object {
        private const val BASE_JPEG_QUALITY = 92
        private const val RENDER_JPEG_QUALITY = 94
    }
}
