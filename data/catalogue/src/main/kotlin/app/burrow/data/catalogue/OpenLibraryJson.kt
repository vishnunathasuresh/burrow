package app.burrow.data.catalogue

import app.burrow.core.model.*
import java.io.IOException
import kotlinx.serialization.json.*

internal object OpenLibraryJson {
    private val json = Json { ignoreUnknownKeys = true }
    private val workKey = Regex("/works/OL[0-9]+W")
    private val seriesKey = Regex("/series/OL[0-9]+L")

    fun objectFrom(body: String): JsonObject =
        json.parseToJsonElement(body) as? JsonObject
            ?: throw IOException("Invalid catalogue response")

    fun validWorkKey(key: String): Boolean = workKey.matches(key)

    fun validSeriesKey(key: String): Boolean = seriesKey.matches(key)

    fun page(body: String, page: Int, trending: Boolean = false): CataloguePage {
        val root = objectFrom(body)
        val field = if (trending) "works" else "docs"
        val entries = root[field] as? JsonArray ?: throw IOException("Missing book results")
        val works = entries.mapNotNull { (it as? JsonObject)?.summary() }.distinctBy { it.id }
        val total = root.number("numFound") ?: root.number("num_found") ?: 0
        return CataloguePage(works, !trending && page * PAGE_SIZE < total, page)
    }

    private fun JsonObject.summary(): Work? {
        val key = text("key") ?: return null
        val title = text("title")?.takeIf { it.isNotBlank() } ?: return null
        if (!validWorkKey(key)) return null
        return Work(
            key,
            title,
            authors = strings("author_name"),
            coverId = number("cover_i")?.takeIf { it > 0 },
            firstPublished = text("first_publish_year"),
            languages = strings("language"),
            editionCount = number("edition_count")?.toInt(),
        )
    }

    fun work(key: String, body: String, authors: List<String>): Work {
        val root = objectFrom(body)
        val title =
            root.text("title")?.takeIf { it.isNotBlank() }
                ?: throw IOException("Missing book title")
        val description =
            when (val element = root["description"]) {
                is JsonPrimitive -> element.contentOrNull
                is JsonObject -> element.text("value")
                else -> null
            }
        val membership =
            (root["series"] as? JsonArray).orEmpty().mapNotNull { value ->
                val record = value as? JsonObject ?: return@mapNotNull null
                val series =
                    (record["series"] as? JsonObject)?.text("key") ?: return@mapNotNull null
                if (!validSeriesKey(series)) return@mapNotNull null
                SeriesMembership(series, record.text("position"))
            }
        return Work(
            key,
            title,
            authors,
            coverId =
                (root["covers"] as? JsonArray)
                    ?.mapNotNull { (it as? JsonPrimitive)?.longOrNull }
                    ?.firstOrNull { it > 0 },
            description = description,
            subjects = root.strings("subjects").take(20),
            firstPublished = root.text("first_publish_date"),
            series = membership,
            detailed = true,
        )
    }

    fun authors(body: String): List<String> =
        (objectFrom(body)["authors"] as? JsonArray)
            .orEmpty()
            .mapNotNull {
                val record = it as? JsonObject ?: return@mapNotNull null
                ((record["author"] as? JsonObject) ?: record).text("key")?.takeIf { key ->
                    Regex("/authors/OL[0-9]+A").matches(key)
                }
            }
            .distinct()
            .take(3)

    fun author(body: String): String? = objectFrom(body).text("name")

    fun series(key: String, metadata: String, members: String): LiterarySeries {
        val root = objectFrom(metadata)
        val seeds = objectFrom(members)
        val entries = seeds["entries"] as? JsonArray ?: throw IOException("Missing series members")
        val works =
            entries
                .mapNotNull { value ->
                    val entry = value as? JsonObject ?: return@mapNotNull null
                    val work = entry.text("url")?.takeIf(::validWorkKey) ?: return@mapNotNull null
                    val title = entry.text("title") ?: return@mapNotNull null
                    val picture = (entry["picture"] as? JsonObject)?.text("url")
                    val cover =
                        picture?.let {
                            Regex("/id/([0-9]+)-").find(it)?.groupValues?.get(1)?.toLongOrNull()
                        }
                    Work(work, title, coverId = cover)
                }
                .distinctBy { it.id }
        return LiterarySeries(
            key,
            root.text("name") ?: throw IOException("Missing series name"),
            (seeds.number("size") ?: works.size.toLong()).toInt(),
            works,
        )
    }

    internal fun JsonObject.text(key: String): String? = (get(key) as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.number(key: String): Long? = (get(key) as? JsonPrimitive)?.longOrNull

    private fun JsonObject.strings(key: String): List<String> =
        (get(key) as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }

    const val PAGE_SIZE = 20
}
