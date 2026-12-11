package app.burrow.data.providers

import app.burrow.core.model.AcquisitionQuery
import app.burrow.core.model.AcquisitionSourceInfo
import app.burrow.core.model.AudioChapter
import app.burrow.core.model.EditionCandidate
import app.burrow.core.model.EditionFormat
import app.burrow.core.model.MatchConfidence
import app.burrow.core.model.SourceCapability
import app.burrow.core.model.SourceStatus
import java.net.URLEncoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request

/** Native adapter for LibriVox's public JSON feed. It advertises MP3/chapter data as supplied. */
class LibriVoxProvider : AcquisitionProvider {
    private val client =
        OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .callTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
            .build()
    override val info =
        AcquisitionSourceInfo(
            "librivox",
            "LibriVox",
            setOf(SourceCapability.SEARCH, SourceCapability.AUDIOBOOKS),
            SourceStatus.AVAILABLE,
            "Catalog supplies chaptered MP3 tracks; this build does not bundle an M4B playback path",
        )

    override suspend fun search(query: AcquisitionQuery): List<EditionCandidate> {
        val encoded = URLEncoder.encode(query.title, "UTF-8")
        val url =
            "https://librivox.org/api/feed/audiobooks/?title=$encoded&format=json&limit=50&extended=1"
        val request = Request.Builder().url(url).header("Accept", "application/json").build()
        val response = executeBounded(client, request, 2 * 1024 * 1024)
        if (response.code !in 200..299)
            throw ProviderException(
                app.burrow.core.model.SourceErrorKind.UNAVAILABLE,
                "LibriVox returned HTTP ${response.code}",
            )
        return parseSearch(response.body)
    }

    internal fun parseSearch(body: String): List<EditionCandidate> {
        val root = Json.parseToJsonElement(body).jsonObject
        val rows = root["books"]?.jsonArray ?: return emptyList()
        return rows.mapNotNull { node ->
            val book = node.jsonObject
            val id = book["id"]?.jsonPrimitive?.content ?: return@mapNotNull null
            val title = book["title"]?.jsonPrimitive?.content ?: return@mapNotNull null
            val chapters =
                book["sections"]
                    ?.jsonArray
                    ?.mapNotNull { section ->
                        val s = section.jsonObject
                        val chapterTitle =
                            s["title"]?.jsonPrimitive?.content ?: return@mapNotNull null
                        val audio = s["listen_url"]?.jsonPrimitive?.content
                        AudioChapter(chapterTitle, null, audio)
                    }
                    .orEmpty()
            // The optional ZIP contains multiple MP3 tracks, not one supported M4B file.
            val authors =
                book["authors"]
                    ?.jsonArray
                    ?.mapNotNull {
                        it.jsonObject["first_name"]?.jsonPrimitive?.content?.let { first ->
                            first + " " + (it.jsonObject["last_name"]?.jsonPrimitive?.content ?: "")
                        }
                    }
                    .orEmpty()
            EditionCandidate(
                sourceId = info.id,
                sourceWorkId = id,
                title = title,
                authors = authors,
                format =
                    if (
                        chapters.isNotEmpty() &&
                            chapters.all { it.uri?.endsWith(".mp3", true) == true }
                    )
                        EditionFormat.MP3
                    else EditionFormat.UNKNOWN,
                language = book["language"]?.jsonPrimitive?.content,
                matchConfidence = MatchConfidence.LOW,
                downloadUri = null,
                metadataUri = book["url_librivox"]?.jsonPrimitive?.content,
                attribution = "LibriVox catalog record $id",
                chapters = chapters,
            )
        }
    }
}
