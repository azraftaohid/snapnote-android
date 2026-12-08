package me.azraftaohid.snapnote.core.data.backup

import android.content.Context
import android.provider.DocumentsContract
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Inject
import javax.inject.Singleton

interface DocumentStreamProvider {
    fun openOutput(uri: String): OutputStream

    fun openInput(uri: String): InputStream

    fun deleteDocument(uri: String): Boolean
}

@Singleton
class ContentResolverDocumentStreamProvider
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) : DocumentStreamProvider {
        override fun openOutput(uri: String): OutputStream {
            val parsedUri = uri.toUri()
            val resolver = context.contentResolver
            val stream =
                try {
                    resolver.openOutputStream(parsedUri, "wt")
                } catch (_: IllegalArgumentException) {
                    resolver.openOutputStream(parsedUri, "w")
                } catch (_: UnsupportedOperationException) {
                    resolver.openOutputStream(parsedUri, "w")
                } catch (_: FileNotFoundException) {
                    resolver.openOutputStream(parsedUri, "w")
                }
            return stream ?: throw IOException("Unable to open output stream for $uri")
        }

        override fun openInput(uri: String): InputStream =
            context.contentResolver.openInputStream(uri.toUri())
                ?: throw IOException("Unable to open input stream for $uri")

        override fun deleteDocument(uri: String): Boolean =
            runCatching {
                DocumentsContract.deleteDocument(context.contentResolver, uri.toUri())
            }.getOrDefault(false)
    }
