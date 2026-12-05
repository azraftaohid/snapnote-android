package me.azraftaohid.snapnote.core.data

import kotlinx.coroutines.flow.Flow
import me.azraftaohid.snapnote.core.common.AppResult
import me.azraftaohid.snapnote.core.model.AnnotationDoc
import me.azraftaohid.snapnote.core.model.Snap
import java.io.OutputStream

interface SnapRepository {
    val snaps: Flow<List<Snap>>

    suspend fun getSnap(snapId: String): AppResult<Snap?>

    suspend fun saveSnap(
        snapId: String? = null,
        baseFileWriter: ((OutputStream) -> Unit)? = null,
        existingBaseFile: String? = null,
        renderFileWriter: (OutputStream) -> Unit,
        width: Int,
        height: Int,
        caption: String,
        annotations: AnnotationDoc,
        galleryUri: String? = null,
        createdAtMillis: Long? = null,
    ): AppResult<Snap>

    suspend fun updateGalleryUri(
        snapId: String,
        galleryUri: String,
    ): AppResult<Unit>

    suspend fun markPendingDelete(snapId: String): AppResult<Unit>

    suspend fun undoPendingDelete(snapId: String): AppResult<Unit>

    suspend fun finalizePendingDelete(snapId: String): AppResult<Unit>

    suspend fun deleteSnapImmediately(snapId: String): AppResult<Unit>

    suspend fun clearAllSnaps(): AppResult<Unit>

    suspend fun runStartupMaintenance(): AppResult<Unit>
}
