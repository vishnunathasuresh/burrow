package app.burrow.data.providers

import app.burrow.core.model.*
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.URI
import java.nio.file.Files
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.*
import okhttp3.*

/**
 * A transfer primitive, not a rights assertion. The caller supplies exact-edition authorization.
 * Cancellation before publication removes temporary data. Exclusive publication is a one-way
 * commit: a complete destination may remain if cancellation races with that commit. The future
 * download-job ledger must reconcile this outcome; never delete a published user's file to hide it.
 */
class AuthorizedDownloader internal constructor(transport: OkHttpClient) {
    constructor() : this(OkHttpClient())

    private val client =
        transport
            .newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .cookieJar(CookieJar.NO_COOKIES)
            .authenticator(Authenticator.NONE)
            .proxyAuthenticator(Authenticator.NONE)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.MINUTES)
            .apply {
                interceptors().clear()
                networkInterceptors().clear()
            }
            .build()

    suspend fun download(
        candidate: EditionCandidate,
        authorization: AuthorizationProvenance,
        destination: File,
        maxBytes: Long,
    ): File {
        require(maxBytes in 1..(2L shl 30))
        val uri =
            candidate.downloadUri?.let(::URI)
                ?: throw ProviderException(
                    SourceErrorKind.UNSUPPORTED,
                    "No resolved download is available",
                )
        require(
            authorization.sourceId == candidate.sourceId &&
                authorization.sourceWorkId == candidate.sourceWorkId &&
                authorization.resolvedDownloadUri == uri.toString()
        ) {
            "Authorization does not match this edition and URL"
        }
        require(candidate.providerOrigin == authorization.providerOrigin) {
            "Authorization belongs to a different provider origin"
        }
        require(candidate.format != EditionFormat.UNKNOWN) { "The format is not supported" }
        require(
            uri.scheme.equals("https", true) &&
                !uri.host.isNullOrBlank() &&
                uri.userInfo == null &&
                uri.fragment == null
        ) {
            "Download requires HTTPS without credentials or fragments"
        }
        val advertisedSize = candidate.sizeBytes
        require(advertisedSize == null || advertisedSize <= maxBytes) {
            "Advertised file exceeds the size limit"
        }
        return withContext(Dispatchers.IO) {
            val target = destination.absoluteFile
            if (Files.exists(target.toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS))
                throw IOException("Destination already exists")
            val parent = target.parentFile ?: throw IOException("Invalid destination")
            if (!parent.exists() && !parent.mkdirs())
                throw IOException("Couldn't create destination directory")
            val temp = File(parent, ".${target.name}.${UUID.randomUUID()}.part")
            try {
                fetch(uri.toString(), temp, maxBytes)
                ensureActive()
                if (advertisedSize != null && temp.length() != advertisedSize)
                    throw ProviderException(
                        SourceErrorKind.INVALID_RESPONSE,
                        "File length differs from the selected edition",
                    )
                validatePublicationEnvelope(temp, candidate.format) { ensureActive() }
                ensureActive()
                // An exclusive hard-link promotion is atomic and cannot replace a user's file.
                // Unsupported filesystems fail safely; SAF-specific completion belongs to its
                // adapter.
                Files.createLink(target.toPath(), temp.toPath())
                temp.delete()
                target
            } finally {
                temp.delete()
            }
        }
    }

    private suspend fun fetch(url: String, temp: File, limit: Long): Unit =
        suspendCancellableCoroutine { continuation ->
            val call = client.newCall(Request.Builder().url(url).build())
            continuation.invokeOnCancellation {
                call.cancel()
                temp.delete()
            }
            call.enqueue(
                object : Callback {
                    override fun onFailure(call: Call, e: IOException) {
                        if (continuation.isActive) continuation.resumeWithException(e)
                    }

                    override fun onResponse(call: Call, response: Response) {
                        var written = false
                        try {
                            response.use {
                                if (it.code in 300..399)
                                    throw ProviderException(
                                        SourceErrorKind.UNAVAILABLE,
                                        "Redirect requires a separately verified download URL",
                                    )
                                if (!it.isSuccessful)
                                    throw ProviderException(
                                        SourceErrorKind.UNAVAILABLE,
                                        "Download returned HTTP ${it.code}",
                                    )
                                val type =
                                    it.header("Content-Type")
                                        .orEmpty()
                                        .substringBefore(';')
                                        .lowercase()
                                if (
                                    type in
                                        setOf(
                                            "text/html",
                                            "application/json",
                                            "application/xhtml+xml",
                                        )
                                )
                                    throw ProviderException(
                                        SourceErrorKind.INVALID_RESPONSE,
                                        "Provider returned a page instead of a publication",
                                    )
                                val body = it.body
                                if (body.contentLength() > limit || body.contentLength() == 0L)
                                    throw ProviderException(
                                        SourceErrorKind.TOO_LARGE,
                                        "File size is invalid or exceeds the limit",
                                    )
                                if (!continuation.isActive) throw CancellationException()
                                FileOutputStream(temp).use { file ->
                                    file.buffered().use { output ->
                                        body.byteStream().use { input ->
                                            val buffer = ByteArray(32 * 1024)
                                            var total = 0L
                                            while (true) {
                                                if (!continuation.isActive)
                                                    throw CancellationException()
                                                val count = input.read(buffer)
                                                if (count < 0) break
                                                total += count
                                                if (total > limit)
                                                    throw ProviderException(
                                                        SourceErrorKind.TOO_LARGE,
                                                        "File exceeds the size limit",
                                                    )
                                                output.write(buffer, 0, count)
                                            }
                                            if (
                                                body.contentLength() >= 0 &&
                                                    total != body.contentLength()
                                            )
                                                throw IOException("Incomplete publication response")
                                        }
                                        output.flush()
                                        file.fd.sync()
                                    }
                                }
                            }
                            if (continuation.isActive) {
                                written = true
                                continuation.resume(Unit)
                            }
                        } catch (error: Exception) {
                            if (continuation.isActive) continuation.resumeWithException(error)
                        } finally {
                            if (!written) temp.delete()
                        }
                    }
                }
            )
        }
}
