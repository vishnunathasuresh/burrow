package app.burrow.core.model

import java.text.Normalizer
import java.util.Locale
import java.util.UUID
import kotlinx.serialization.Serializable

@Serializable
data class Work(
    val key: String,
    val title: String,
    val authors: List<String> = emptyList(),
    val coverId: Long? = null,
    val description: String? = null,
    val subjects: List<String> = emptyList(),
    val firstPublished: String? = null,
    val languages: List<String> = emptyList(),
    val editionCount: Int? = null,
    val series: List<SeriesMembership> = emptyList(),
    val provider: String = "openlibrary",
    val detailed: Boolean = false,
) {
    val id: String
        get() = UUID.nameUUIDFromBytes("$provider:$key".toByteArray(Charsets.UTF_8)).toString()

    val coverUrl: String?
        get() =
            coverId
                ?.takeIf { it > 0 }
                ?.let { "https://covers.openlibrary.org/b/id/$it-L.jpg?default=false" }

    fun merge(incoming: Work): Work {
        require(id == incoming.id) { "Uncertain identities must not be merged" }
        return incoming.copy(
            authors = incoming.authors.ifEmpty { authors },
            coverId = incoming.coverId ?: coverId,
            description = incoming.description ?: description,
            subjects = incoming.subjects.ifEmpty { subjects },
            firstPublished = incoming.firstPublished ?: firstPublished,
            languages = incoming.languages.ifEmpty { languages },
            editionCount = incoming.editionCount ?: editionCount,
            series = incoming.series.ifEmpty { series },
            detailed = detailed || incoming.detailed,
        )
    }
}

@Serializable data class SeriesMembership(val key: String, val position: String? = null)

@Serializable
data class LiterarySeries(
    val key: String,
    val title: String,
    val recordedCount: Int,
    val works: List<Work>,
)

@Serializable
data class CataloguePage(val works: List<Work>, val hasMore: Boolean = false, val page: Int = 1)

enum class ReadingState(val label: String) {
    WANT_TO_READ("Want to read"),
    READING("Currently reading"),
    COMPLETED("Completed"),
    PAUSED("Paused"),
    DID_NOT_FINISH("Did not finish"),
}

data class SavedWork(val work: Work, val state: ReadingState, val savedAt: Long)

data class Resource<T>(
    val data: T? = null,
    val refreshing: Boolean = false,
    val stale: Boolean = false,
    val error: String? = null,
)

enum class Catalogue(val label: String, val query: String?) {
    TRENDING("Trending on Open Library", null),
    FANTASY("Fantasy & other worlds", "subject:fantasy cover_i:*"),
    FICTION("Literary fiction", "subject:literary_fiction cover_i:*"),
    SCIENCE_FICTION("Science fiction", "subject:science_fiction cover_i:*"),
    MYSTERY("Mystery & suspense", "subject:mystery cover_i:*"),
}

fun normalizedTitle(value: String): String =
    Normalizer.normalize(value, Normalizer.Form.NFKC)
        .trim()
        .lowercase(Locale.ROOT)
        .replace(Regex("\\s+"), " ")
