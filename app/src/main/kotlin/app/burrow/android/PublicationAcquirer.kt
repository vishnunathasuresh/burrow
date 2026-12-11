package app.burrow.android

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import app.burrow.core.model.AuthorizationProvenance
import app.burrow.core.model.EditionCandidate
import app.burrow.data.providers.AuthorizedDownloader
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Downloads and validates one edition before creating a new file in the user's SAF folder. */
class PublicationAcquirer(context: Context) {
    private val appContext = context.applicationContext
    private val downloader = AuthorizedDownloader()

    suspend fun download(candidate: EditionCandidate, directory: Uri, displayName: String): Uri {
        require(directory.scheme == "content") { "Choose a document provider folder" }
        val sourceUrl =
            requireNotNull(candidate.downloadUri) { "Resolve the selected edition first" }
        val authorization =
            AuthorizationProvenance(
                statement =
                    "User confirmed the source rights statement and local access legality for this edition.",
                confirmedAtEpochMillis = System.currentTimeMillis(),
                sourceId = candidate.sourceId,
                sourceWorkId = candidate.sourceWorkId,
                resolvedDownloadUri = sourceUrl,
                providerOrigin = candidate.providerOrigin,
            )
        return withContext(Dispatchers.IO) {
            val suffix =
                when (candidate.format) {
                    app.burrow.core.model.EditionFormat.EPUB -> "epub"
                    app.burrow.core.model.EditionFormat.AZW3 -> "azw3"
                    else ->
                        throw IllegalArgumentException("This edition format cannot be downloaded")
                }
            val temporary = File(appContext.cacheDir, "${UUID.randomUUID()}.$suffix")
            try {
                downloader.download(candidate, authorization, temporary, MAX_PUBLICATION_BYTES)
                val resolver = appContext.contentResolver
                val treeId = DocumentsContract.getTreeDocumentId(directory)
                val parent = DocumentsContract.buildDocumentUriUsingTree(directory, treeId)
                val mimeType =
                    when (candidate.format) {
                        app.burrow.core.model.EditionFormat.EPUB -> "application/epub+zip"
                        app.burrow.core.model.EditionFormat.AZW3 -> "application/vnd.amazon.ebook"
                        else -> "application/octet-stream"
                    }
                val safeName =
                    displayName.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().take(100).ifBlank {
                        "Burrow book.$suffix"
                    }
                // A fresh unique name prevents replacing an existing user document.
                val filename =
                    "${safeName.substringBeforeLast('.', safeName)}-${UUID.randomUUID().toString().take(8)}.$suffix"
                val created =
                    DocumentsContract.createDocument(resolver, parent, mimeType, filename)
                        ?: throw IllegalStateException(
                            "The selected folder could not create a file"
                        )
                val output =
                    try {
                        resolver.openOutputStream(created, "w")
                            ?: throw IllegalStateException("The new file could not be opened")
                    } catch (error: Exception) {
                        runCatching { DocumentsContract.deleteDocument(resolver, created) }
                        throw error
                    }
                try {
                    output.use { stream ->
                        temporary.inputStream().use { input ->
                            val buffer = ByteArray(32 * 1024)
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val count = input.read(buffer)
                                if (count < 0) break
                                stream.write(buffer, 0, count)
                            }
                            stream.flush()
                        }
                    }
                } catch (error: Exception) {
                    // Delete only the file created by this operation, never a pre-existing URI.
                    runCatching { DocumentsContract.deleteDocument(resolver, created) }
                    throw error
                }
                created
            } finally {
                temporary.delete()
            }
        }
    }

    private companion object {
        const val MAX_PUBLICATION_BYTES = 128L * 1024 * 1024
    }
}
