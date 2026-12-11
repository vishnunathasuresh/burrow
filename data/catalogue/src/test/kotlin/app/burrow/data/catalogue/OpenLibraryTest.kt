package app.burrow.data.catalogue

import app.burrow.core.model.*
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.Assert.*
import org.junit.Test

class OpenLibraryTest {
    private fun fixture(name: String) =
        requireNotNull(javaClass.getResource("/$name.json")).readText()

    @Test
    fun searchParsesRealShapeAndSkipsMalformedIdentities() {
        val page = OpenLibraryJson.page(fixture("search"), 1)
        assertEquals(listOf("The Clockwise Man"), page.works.map { it.title })
        assertEquals(listOf("Justin Richards"), page.works.single().authors)
        assertTrue(page.hasMore)
        assertTrue(page.works.single().coverUrl!!.contains("375083-L.jpg"))
    }

    @Test
    fun descriptionSupportsObjectAndUnknownOrMissingFields() {
        val work = OpenLibraryJson.work("/works/OL5709594W", fixture("work"), emptyList())
        assertEquals("An adventure through time.", work.description)
        assertEquals(SeriesMembership("/series/OL327402L", "1"), work.series.single())
        assertNull(
            OpenLibraryJson.work("/works/OL1W", """{"title":"كتاب"}""", emptyList()).description
        )
        assertEquals(
            "Text",
            OpenLibraryJson.work(
                    "/works/OL1W",
                    """{"title":"Book","description":"Text"}""",
                    emptyList(),
                )
                .description,
        )
    }

    @Test
    fun seriesPreservesProviderOrderWithoutInventingPositions() {
        val series =
            OpenLibraryJson.series("/series/OL327402L", fixture("series"), fixture("members"))
        assertEquals(26, series.recordedCount)
        assertEquals(
            listOf("The Clockwise Man", "The Monsters Inside"),
            series.works.map { it.title },
        )
        assertTrue(series.works.all { it.series.isEmpty() })
    }

    @Test
    fun encodedSearchUsesBatchFieldsAndPagination() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse.Builder().body(fixture("search")).build())
            server.start()
            val provider = OpenLibraryProvider(OkHttpClient(), server.url("/"), 0)
            provider.search("കഥ & space", 2)
            val request = requireNotNull(server.takeRequest(2, TimeUnit.SECONDS))
            assertEquals("കഥ & space", request.url.queryParameter("q"))
            assertEquals("2", request.url.queryParameter("page"))
            assertTrue(request.url.queryParameter("fields")!!.contains("author_name"))
        }
    }

    @Test
    fun failureDoesNotPoisonSubsequentRequest() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse.Builder().code(503).build())
            server.enqueue(MockResponse.Builder().body(fixture("search")).build())
            server.start()
            val provider = OpenLibraryProvider(OkHttpClient(), server.url("/"), 0)
            try {
                provider.search("book")
                fail("Expected network failure")
            } catch (_: IOException) {}
            assertEquals(1, provider.search("book").works.size)
        }
    }

    @Test
    fun callerCancellationReleasesNetworkRequest() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(
                MockResponse.Builder()
                    .body(fixture("search"))
                    .headersDelay(2, TimeUnit.SECONDS)
                    .build()
            )
            server.start()
            val provider = OpenLibraryProvider(OkHttpClient(), server.url("/"), 0)
            val request = launch { provider.search("book") }
            withContext(Dispatchers.IO) { assertNotNull(server.takeRequest(2, TimeUnit.SECONDS)) }
            request.cancelAndJoin()
            assertTrue(request.isCancelled)
        }
    }

    @Test
    fun cancellationAfterHeadersClosesTheActiveBodyRead() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(
                MockResponse.Builder()
                    .body(fixture("search"))
                    .bodyDelay(4, TimeUnit.SECONDS)
                    .build()
            )
            server.start()
            val client = OkHttpClient()
            val provider = OpenLibraryProvider(client, server.url("/"), 0)
            val request = launch { provider.search("book") }
            withContext(Dispatchers.IO) { assertNotNull(server.takeRequest(2, TimeUnit.SECONDS)) }
            delay(100)
            request.cancelAndJoin()
            withTimeout(1_000) { while (client.dispatcher.runningCallsCount() != 0) delay(10) }
            assertEquals(0, client.dispatcher.runningCallsCount())
        }
    }

    @Test
    fun foreignPathsCannotBeUsedAsWorkEndpoints() = runBlocking {
        try {
            OpenLibraryProvider(OkHttpClient()).details("https://other.invalid/steal")
            fail("Expected rejection")
        } catch (_: IllegalArgumentException) {}
    }
}
