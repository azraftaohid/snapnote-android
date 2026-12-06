package me.azraftaohid.snapnote.core.media

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import me.azraftaohid.snapnote.core.common.AppResult
import me.azraftaohid.snapnote.core.common.IoDispatcher
import me.azraftaohid.snapnote.core.common.runAppCatching
import java.io.IOException
import java.io.OutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Abstraction over Android [ContentResolver] MediaStore calls so export failure paths
 * (new-row pending cleanup vs. existing-row overwrite safety) are deterministically testable.
 */
interface MediaStoreClient {
    fun insertPendingImage(
        displayName: String,
        mimeType: String,
        relativePath: String,
    ): Uri?

    fun openOutputStream(
        uri: Uri,
        mode: String,
    ): OutputStream?

    fun markNotPending(uri: Uri): Boolean

    fun delete(uri: Uri): Int
}

@Singleton
class ContentResolverMediaStoreClient
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) : MediaStoreClient {
        private val resolver: ContentResolver
            get() = context.contentResolver

        override fun insertPendingImage(
            displayName: String,
            mimeType: String,
            relativePath: String,
        ): Uri? {
            val values =
                ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
            return resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        }

        override fun openOutputStream(
            uri: Uri,
            mode: String,
        ): OutputStream? = resolver.openOutputStream(uri, mode)

        override fun markNotPending(uri: Uri): Boolean {
            val values =
                ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
            return resolver.update(uri, values, null, null) > 0
        }

        override fun delete(uri: Uri): Int = resolver.delete(uri, null, null)
    }

/**
 * Exports rendered JPEG snaps to `Pictures/SnapNote` via [MediaStoreClient].
 *
 * Updating an existing [existingGalleryUri] uses an atomic swap: a new `IS_PENDING=1` row is
 * written and published (`IS_PENDING=0`) first, and the superseded row is deleted on a
 * best-effort basis only after publication succeeds. Mid-write failures never truncate or delete
 * the user's prior gallery photo; only newly inserted pending rows are deleted on failure.
 */
@Singleton
class MediaStoreExporter
    @Inject
    constructor(
        private val mediaStoreClient: MediaStoreClient,
        @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) {
        suspend fun exportJpeg(
            displayName: String,
            existingGalleryUri: String? = null,
            writer: (OutputStream) -> Unit,
        ): AppResult<String> =
            withContext(ioDispatcher) {
                runAppCatching {
                    val existingUri =
                        existingGalleryUri
                            ?.takeIf { it.isNotBlank() }
                            ?.let { runCatching { Uri.parse(it) }.getOrNull() }
                    val newUri = insertNewPendingRow(displayName = displayName, writer = writer)
                    if (existingUri != null && existingUri.toString() != newUri) {
                        deleteSupersededRowBestEffort(existingUri)
                    }
                    newUri
                }
            }

        private fun deleteSupersededRowBestEffort(existingUri: Uri) {
            try {
                mediaStoreClient.delete(existingUri)
            } catch (e: CancellationException) {
                throw e
            } catch (_: SecurityException) {
                // Best-effort cleanup: app may no longer own the prior MediaStore row.
            } catch (_: Throwable) {
                // Best-effort cleanup: never fail an already-published export if old row removal fails.
            }
        }

        private fun insertNewPendingRow(
            displayName: String,
            writer: (OutputStream) -> Unit,
        ): String {
            val pendingUri =
                mediaStoreClient.insertPendingImage(
                    displayName = displayName,
                    mimeType = MIME_TYPE_JPEG,
                    relativePath = SNAPNOTE_PICTURES_RELATIVE_PATH,
                ) ?: throw IOException("Failed to insert pending MediaStore image")

            try {
                val stream =
                    mediaStoreClient.openOutputStream(pendingUri, MODE_WRITE_NEW)
                        ?: throw IOException("Failed to open MediaStore output stream for $pendingUri")
                stream.use { out ->
                    writer(out)
                    out.flush()
                }
                val cleared = mediaStoreClient.markNotPending(pendingUri)
                if (!cleared) {
                    throw IOException("Failed to clear IS_PENDING for $pendingUri")
                }
                return pendingUri.toString()
            } catch (t: Throwable) {
                runCatching { mediaStoreClient.delete(pendingUri) }
                throw t
            }
        }

        companion object {
            const val MIME_TYPE_JPEG = "image/jpeg"
            const val MODE_WRITE_NEW = "w"
            val SNAPNOTE_PICTURES_RELATIVE_PATH: String = "${Environment.DIRECTORY_PICTURES}/SnapNote"
        }
    }
