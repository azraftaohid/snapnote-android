package me.azraftaohid.snapnote.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

data class ImportedSnapRows(
    val snap: SnapEntity,
    val overlays: List<TextOverlayEntity>,
    val strokes: List<StrokeEntity>,
)

@Dao
interface SnapDao {
    @Transaction
    @Query("SELECT * FROM snaps WHERE pendingDeleteAtMillis IS NULL ORDER BY createdAtMillis DESC")
    fun observeActiveSnaps(): Flow<List<SnapWithAnnotations>>

    @Transaction
    @Query("SELECT * FROM snaps WHERE pendingDeleteAtMillis IS NULL ORDER BY createdAtMillis DESC")
    suspend fun getActiveSnapsWithAnnotations(): List<SnapWithAnnotations>

    @Query("SELECT id FROM snaps")
    suspend fun getAllSnapIds(): List<String>

    @Query("SELECT id FROM snaps WHERE pendingDeleteAtMillis IS NULL")
    suspend fun getActiveSnapIds(): List<String>

    @Transaction
    @Query("SELECT * FROM snaps WHERE id = :snapId")
    suspend fun getSnapWithAnnotations(snapId: String): SnapWithAnnotations?

    @Query("SELECT * FROM snaps WHERE id = :snapId")
    suspend fun getSnapEntity(snapId: String): SnapEntity?

    @Query("SELECT * FROM snaps WHERE pendingDeleteAtMillis IS NOT NULL")
    suspend fun getPendingDeleteSnaps(): List<SnapEntity>

    @Query("SELECT baseFile FROM snaps UNION SELECT renderFile FROM snaps")
    suspend fun getAllReferencedFiles(): List<String>

    @Upsert
    suspend fun upsertSnap(snap: SnapEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTextOverlays(overlays: List<TextOverlayEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStrokes(strokes: List<StrokeEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSnapsAbort(snaps: List<SnapEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTextOverlaysAbort(overlays: List<TextOverlayEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertStrokesAbort(strokes: List<StrokeEntity>)

    @Transaction
    suspend fun insertImportedSnaps(rows: List<ImportedSnapRows>) {
        if (rows.isEmpty()) return
        insertSnapsAbort(rows.map { it.snap })
        val overlays = rows.flatMap { it.overlays }
        if (overlays.isNotEmpty()) {
            insertTextOverlaysAbort(overlays)
        }
        val strokes = rows.flatMap { it.strokes }
        if (strokes.isNotEmpty()) {
            insertStrokesAbort(strokes)
        }
    }

    @Transaction
    suspend fun replaceAllSnaps(rows: List<ImportedSnapRows>): List<String> {
        val oldFiles = getAllReferencedFiles()
        deleteAllSnaps()
        if (rows.isNotEmpty()) {
            insertImportedSnaps(rows)
        }
        return oldFiles
    }

    @Query("DELETE FROM text_overlays WHERE snapId = :snapId")
    suspend fun deleteTextOverlaysForSnap(snapId: String)

    @Query("DELETE FROM strokes WHERE snapId = :snapId")
    suspend fun deleteStrokesForSnap(snapId: String)

    @Transaction
    suspend fun upsertSnapWithAnnotations(
        snap: SnapEntity,
        overlays: List<TextOverlayEntity>,
        strokes: List<StrokeEntity>,
    ) {
        upsertSnap(snap)
        deleteTextOverlaysForSnap(snap.id)
        deleteStrokesForSnap(snap.id)
        if (overlays.isNotEmpty()) {
            insertTextOverlays(overlays)
        }
        if (strokes.isNotEmpty()) {
            insertStrokes(strokes)
        }
    }

    @Query("UPDATE snaps SET galleryUri = :galleryUri WHERE id = :snapId")
    suspend fun updateGalleryUri(
        snapId: String,
        galleryUri: String,
    )

    @Query("UPDATE snaps SET pendingDeleteAtMillis = :deletedAtMillis WHERE id = :snapId")
    suspend fun markPendingDelete(
        snapId: String,
        deletedAtMillis: Long,
    )

    @Query("UPDATE snaps SET pendingDeleteAtMillis = NULL WHERE id = :snapId")
    suspend fun clearPendingDelete(snapId: String)

    @Query("DELETE FROM snaps WHERE id = :snapId")
    suspend fun deleteSnapById(snapId: String)

    @Query("DELETE FROM snaps")
    suspend fun deleteAllSnaps()

    @Query("SELECT COUNT(*) FROM text_overlays WHERE snapId = :snapId")
    suspend fun countTextOverlays(snapId: String): Int

    @Query("SELECT COUNT(*) FROM strokes WHERE snapId = :snapId")
    suspend fun countStrokes(snapId: String): Int
}
