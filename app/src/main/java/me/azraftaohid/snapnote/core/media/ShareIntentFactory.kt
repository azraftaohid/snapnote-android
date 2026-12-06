package me.azraftaohid.snapnote.core.media

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import me.azraftaohid.snapnote.core.common.AppResult
import me.azraftaohid.snapnote.core.common.Clock
import me.azraftaohid.snapnote.core.common.IoDispatcher
import me.azraftaohid.snapnote.core.common.runAppCatching
import me.azraftaohid.snapnote.core.storage.SnapFileStore
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Builds FileProvider share chooser intents without touching MediaStore or Room, and purges expired
 * temporary files in `cacheDir/shared` at startup.
 */
@Singleton
class ShareIntentFactory
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val snapFileStore: SnapFileStore,
        private val clock: Clock,
        @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) {
        suspend fun createShareChooserIntent(
            file: File,
            caption: String,
            chooserTitle: String,
        ): Intent =
            withContext(ioDispatcher) {
                require(file.isFile) { "Share target file does not exist: ${file.path}" }
                val uri =
                    FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        file,
                    )
                val sendIntent =
                    Intent(Intent.ACTION_SEND).apply {
                        type = MIME_TYPE_JPEG
                        putExtra(Intent.EXTRA_STREAM, uri)
                        putExtra(Intent.EXTRA_TEXT, caption)
                        clipData = ClipData.newRawUri(caption, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                Intent.createChooser(sendIntent, chooserTitle).apply {
                    clipData = ClipData.newRawUri(caption, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }

        suspend fun purgeExpiredSharedFiles(maxAgeMillis: Long = DEFAULT_SHARED_FILE_MAX_AGE_MILLIS): AppResult<Int> =
            withContext(ioDispatcher) {
                runAppCatching {
                    val cutoffMillis = clock.nowMillis() - maxAgeMillis
                    snapFileStore.purgeExpiredSharedFiles(cutoffMillis)
                }
            }

        companion object {
            const val MIME_TYPE_JPEG = "image/jpeg"
            const val DEFAULT_SHARED_FILE_MAX_AGE_MILLIS: Long = 24L * 60L * 60L * 1000L
        }
    }
