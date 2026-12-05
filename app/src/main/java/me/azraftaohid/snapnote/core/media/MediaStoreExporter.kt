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
 * Overwriting an existing [existingGalleryUri] never deletes the user's prior photo if writing
 * fails; only newly inserted pending rows are deleted on failure.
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
                    if (existingUri != null && tryOverwriteExisting(existingUri, writer)) {
                        existingUri.toString()
                    } else {
                        insertNewPendingRow(displayName = displayName, writer = writer)
                    }
                }
            }

        private fun tryOverwriteExisting(
            existingUri: Uri,
            writer: (OutputStream) -> Unit,
        ): Boolean =
            try {
                val stream = mediaStoreClient.openOutputStream(existingUri, MODE_OVERWRITE) ?: return false
                stream.use { out ->
                    writer(out)
                    out.flush()
                }
                true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Never delete the user's prior gallery photo when overwriting fails.
                false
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
            const val MODE_OVERWRITE = "wt"
            val SNAPNOTE_PICTURES_RELATIVE_PATH: String = "${Environment.DIRECTORY_PICTURES}/SnapNote"
        }
    }
