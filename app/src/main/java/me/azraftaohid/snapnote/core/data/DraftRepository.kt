package me.azraftaohid.snapnote.core.data

import me.azraftaohid.snapnote.core.common.AppResult
import me.azraftaohid.snapnote.core.model.AnnotationDoc
import me.azraftaohid.snapnote.core.model.Draft
import me.azraftaohid.snapnote.core.model.Snap
import java.io.OutputStream

interface DraftRepository {
    suspend fun createDraft(
        baseFileWriter: (OutputStream) -> Unit,
        width: Int,
        height: Int,
        createdAtMillis: Long? = null,
        snapId: String? = null,
        initialAnnotations: AnnotationDoc = AnnotationDoc(),
    ): AppResult<Draft>

    suspend fun createDraftFromSnap(
        snap: Snap,
        draftId: String? = null,
        initialAnnotations: AnnotationDoc = snap.annotations,
    ): AppResult<Draft>

    suspend fun getDraft(draftId: String): AppResult<Draft?>

    suspend fun autosaveAnnotations(
        draftId: String,
        annotations: AnnotationDoc,
    ): AppResult<Unit>

    suspend fun deleteDraft(draftId: String): AppResult<Unit>

    suspend fun sweepAbandonedDrafts(maxAgeMillis: Long = DEFAULT_DRAFT_MAX_AGE_MILLIS): AppResult<Int>

    companion object {
        const val DEFAULT_DRAFT_MAX_AGE_MILLIS: Long = 7L * 24L * 60L * 60L * 1000L
    }
}
