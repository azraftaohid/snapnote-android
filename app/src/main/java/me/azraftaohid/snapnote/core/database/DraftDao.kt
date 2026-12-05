package me.azraftaohid.snapnote.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert

@Dao
interface DraftDao {
    @Transaction
    @Query("SELECT * FROM drafts WHERE id = :draftId")
    suspend fun getDraftWithAnnotations(draftId: String): DraftWithAnnotations?

    @Query("SELECT * FROM drafts WHERE id = :draftId")
    suspend fun getDraftEntity(draftId: String): DraftEntity?

    @Query("SELECT * FROM drafts WHERE updatedAtMillis < :cutoffMillis")
    suspend fun getDraftsOlderThan(cutoffMillis: Long): List<DraftEntity>

    @Query("SELECT baseFile FROM drafts")
    suspend fun getAllReferencedDraftFiles(): List<String>

    @Upsert
    suspend fun upsertDraft(draft: DraftEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDraftTextOverlays(overlays: List<DraftTextOverlayEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDraftStrokes(strokes: List<DraftStrokeEntity>)

    @Query("DELETE FROM draft_text_overlays WHERE draftId = :draftId")
    suspend fun deleteDraftTextOverlays(draftId: String)

    @Query("DELETE FROM draft_strokes WHERE draftId = :draftId")
    suspend fun deleteDraftStrokes(draftId: String)

    @Query("UPDATE drafts SET updatedAtMillis = :updatedAtMillis WHERE id = :draftId")
    suspend fun updateDraftTimestamp(
        draftId: String,
        updatedAtMillis: Long,
    ): Int

    @Transaction
    suspend fun upsertDraftWithAnnotations(
        draft: DraftEntity,
        overlays: List<DraftTextOverlayEntity>,
        strokes: List<DraftStrokeEntity>,
    ) {
        upsertDraft(draft)
        deleteDraftTextOverlays(draft.id)
        deleteDraftStrokes(draft.id)
        if (overlays.isNotEmpty()) {
            insertDraftTextOverlays(overlays)
        }
        if (strokes.isNotEmpty()) {
            insertDraftStrokes(strokes)
        }
    }

    @Transaction
    suspend fun updateDraftAnnotations(
        draftId: String,
        updatedAtMillis: Long,
        overlays: List<DraftTextOverlayEntity>,
        strokes: List<DraftStrokeEntity>,
    ): Boolean {
        val updatedRows = updateDraftTimestamp(draftId, updatedAtMillis)
        if (updatedRows == 0) return false
        deleteDraftTextOverlays(draftId)
        deleteDraftStrokes(draftId)
        if (overlays.isNotEmpty()) {
            insertDraftTextOverlays(overlays)
        }
        if (strokes.isNotEmpty()) {
            insertDraftStrokes(strokes)
        }
        return true
    }

    @Query("DELETE FROM drafts WHERE id = :draftId")
    suspend fun deleteDraftById(draftId: String)

    @Query("SELECT COUNT(*) FROM draft_text_overlays WHERE draftId = :draftId")
    suspend fun countDraftTextOverlays(draftId: String): Int

    @Query("SELECT COUNT(*) FROM draft_strokes WHERE draftId = :draftId")
    suspend fun countDraftStrokes(draftId: String): Int
}
