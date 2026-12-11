package app.burrow.data.catalogue

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Explicit opt-in check; routine CI never calls third-party APIs. */
class LiveCatalogueSmokeTest {
    @Test
    fun realSearchDetailsAndOrderedSeries() {
        assumeTrue(System.getProperty("burrow.liveSmoke") == "true")
        runBlocking {
            val provider = OpenLibraryProvider(OkHttpClient())
            val results = provider.search("The Clockwise Man Justin Richards")
            assertTrue(results.works.any { it.title.contains("Clockwise", ignoreCase = true) })
            val series = provider.series(OpenLibraryProvider.EXAMPLE_SERIES)
            assertTrue(series.works.size >= 3)
            assertEquals("/works/OL5709594W", series.works.first().key)
            val first = provider.details(series.works.first().key)
            assertEquals("1", first.series.first { it.key == series.key }.position)
            assertTrue(first.authors.isNotEmpty())
            println(
                "LIVE Open Library: ${results.works.size} search results; ${series.title}, ${series.works.size} recorded members; first ${first.title}, position 1."
            )
        }
    }
}
