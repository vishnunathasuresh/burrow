package app.burrow.data.catalogue

import app.burrow.core.model.*
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import okio.Buffer

class OpenLibraryProvider(
    client: OkHttpClient,
    private val baseUrl: HttpUrl = "https://openlibrary.org/".toHttpUrl(),
    private val intervalMillis: Long = 1_000,
) : MetadataProvider {
    override val id = "openlibrary"
    private val client =
        client.newBuilder().followRedirects(false).followSslRedirects(false).build()
    private val gate = Mutex()
    private var lastRequestNanos = 0L
    private val authorNames = ConcurrentHashMap<String, String>()

    override suspend fun catalogue(catalogue: Catalogue, page: Int): CataloguePage =
        withContext(Dispatchers.Default) {
            if (catalogue == Catalogue.TRENDING)
                OpenLibraryJson.page(get("trending/daily.json", mapOf("limit" to "20")), 1, true)
            else search(requireNotNull(catalogue.query), page)
        }

    override suspend fun search(query: String, page: Int): CataloguePage {
        require(page > 0)
        return withContext(Dispatchers.Default) {
            OpenLibraryJson.page(
                get(
                    "search.json",
                    mapOf(
                        "q" to query,
                        "page" to page.toString(),
                        "limit" to OpenLibraryJson.PAGE_SIZE.toString(),
                        "fields" to
                            "key,title,author_name,cover_i,first_publish_year,edition_count,language",
                    ),
                ),
                page,
            )
        }
    }

    override suspend fun details(key: String): Work =
        withContext(Dispatchers.Default) {
            require(OpenLibraryJson.validWorkKey(key))
            val body = get("${key.removePrefix("/")}.json")
            val authors =
                OpenLibraryJson.authors(body).mapNotNull { authorKey ->
                    authorNames[authorKey]
                        ?: try {
                            OpenLibraryJson.author(get("${authorKey.removePrefix("/")}.json"))
                                ?.also { authorNames[authorKey] = it }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: IOException) {
                            null
                        }
                }
            OpenLibraryJson.work(key, body, authors)
        }

    override suspend fun series(key: String): LiterarySeries =
        withContext(Dispatchers.Default) {
            require(OpenLibraryJson.validSeriesKey(key))
            val metadata = get("${key.removePrefix("/")}.json")
            val members = get("${key.removePrefix("/")}/seeds.json")
            OpenLibraryJson.series(key, metadata, members)
        }

    private suspend fun get(path: String, query: Map<String, String> = emptyMap()): String =
        withContext(Dispatchers.IO) {
            gate.withLock {
                val elapsed = (System.nanoTime() - lastRequestNanos) / 1_000_000
                if (lastRequestNanos != 0L && elapsed < intervalMillis)
                    delay(intervalMillis - elapsed)
                lastRequestNanos = System.nanoTime()
            }
            val url =
                baseUrl
                    .newBuilder()
                    .addEncodedPathSegments(path)
                    .apply { query.forEach { (key, value) -> addQueryParameter(key, value) } }
                    .build()
            val request =
                Request.Builder()
                    .url(url)
                    .header(
                        "User-Agent",
                        "Burrow/0.1 (https://github.com/vishnunathasuresh/burrow)",
                    )
                    .header("Accept", "application/json")
                    .build()
            suspendCancellableCoroutine { continuation ->
                val call = client.newCall(request)
                continuation.invokeOnCancellation { call.cancel() }
                call.enqueue(
                    object : Callback {
                        override fun onFailure(call: Call, e: IOException) {
                            if (continuation.isActive) continuation.resumeWithException(e)
                        }

                        override fun onResponse(call: Call, response: Response) {
                            try {
                                val body = readBody(response)
                                if (continuation.isActive) continuation.resume(body) { _, _, _ -> }
                            } catch (error: Exception) {
                                response.close()
                                if (continuation.isActive) continuation.resumeWithException(error)
                            }
                        }
                    }
                )
            }
        }

    private fun readBody(response: Response): String =
        response.use {
            if (!it.isSuccessful)
                throw IOException(
                    if (it.code == 429) "Open Library is busy. Try again later."
                    else "Open Library returned HTTP ${it.code}."
                )
            val body = it.body
            if (body.contentLength() > MAX_RESPONSE_BYTES)
                throw IOException("Catalogue response exceeds the size limit")
            val buffer = Buffer()
            val source = body.source()
            while (
                source.read(buffer, minOf(8_192L, MAX_RESPONSE_BYTES - buffer.size + 1)) != -1L
            ) {
                if (buffer.size > MAX_RESPONSE_BYTES)
                    throw IOException("Catalogue response exceeds the size limit")
            }
            buffer.readUtf8()
        }

    companion object {
        const val EXAMPLE_SERIES = "/series/OL327402L"
        private const val MAX_RESPONSE_BYTES = 4L * 1_024 * 1_024
    }
}
