package app.burrow.data.providers

import app.burrow.core.model.AcquisitionQuery
import app.burrow.core.model.AcquisitionSourceInfo
import app.burrow.core.model.AuthorizationProvenance
import app.burrow.core.model.EditionCandidate
import app.burrow.core.model.EditionFormat
import app.burrow.core.model.MatchConfidence
import app.burrow.core.model.SourceCapability
import app.burrow.core.model.SourceErrorKind
import app.burrow.core.model.SourceStatus
import java.io.File
import java.net.URI
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class AcquisitionTest {
    @Test
    fun fanoutIsolatesProviderFailure() = runBlocking {
        val good = provider("good") { emptyList() }
        val bad =
            provider("bad") { throw ProviderException(SourceErrorKind.CHALLENGE, "challenge") }
        val results = AcquisitionEngine(listOf(good, bad)).search(AcquisitionQuery("title"))
        assertEquals(2, results.size)
        assertEquals(SourceErrorKind.CHALLENGE, results.first { it.sourceId == "bad" }.error?.kind)
        assertEquals(
            emptyList<EditionCandidate>(),
            results.first { it.sourceId == "good" }.candidates,
        )
    }

    @Test
    fun fanoutEmitsIncrementallyAndBoundsConcurrency() = runBlocking {
        val active = AtomicInteger()
        val peak = AtomicInteger()
        val rows =
            (1..5).map { index ->
                provider("p$index") {
                    val now = active.incrementAndGet()
                    peak.updateAndGet { maxOf(it, now) }
                    delay(40)
                    active.decrementAndGet()
                    emptyList()
                }
            }
        val engine = AcquisitionEngine(rows, maxParallel = 2, perProviderTimeoutMillis = 2000)
        assertEquals(5, engine.search(AcquisitionQuery("title")).size)
        assertEquals(2, peak.get())
        assertEquals(0, engine.searchIncremental(AcquisitionQuery("title")).first().candidates.size)
    }

    @Test
    fun providerTimeoutIsReturnedAsItsOwnStatus() = runBlocking {
        val slow =
            provider("slow") {
                delay(2_000)
                emptyList()
            }
        val result =
            AcquisitionEngine(listOf(slow), perProviderTimeoutMillis = 100)
                .search(AcquisitionQuery("title"))
                .single()
        assertEquals(SourceErrorKind.TIMEOUT, result.error?.kind)
    }

    @Test
    fun zlibRequiresExplicitBareHttpsOrigin() {
        assertEquals(SourceStatus.DISABLED, ZLibraryEapiProvider(null).info.status)
        assertThrows(IllegalArgumentException::class.java) {
            ZLibraryEapiProvider("http://example.org")
        }
        assertThrows(IllegalArgumentException::class.java) {
            ZLibraryEapiProvider("https://user:pass@example.org")
        }
        assertThrows(IllegalArgumentException::class.java) {
            ZLibraryEapiProvider("https://127.0.0.1")
        }
    }

    @Test
    fun zlibFileResolutionUsesEapiJsonResponseShapeAndRelativeLink() {
        val origin = URI("https://configured.example")
        val resolved =
            resolveEapiFileUrl(
                """{"success":1,"file":{"downloadLink":"https://cdn.example/file.epub"}}""",
                origin,
            )
        assertEquals("https://cdn.example/file.epub", resolved.toString())
        val relative =
            resolveEapiFileUrl("""{"success":1,"downloadLink":"/download/book.epub"}""", origin)
        assertEquals("https://configured.example/download/book.epub", relative.toString())
    }

    @Test
    fun downloaderRejectsUnboundAuthorizationAndCleansPartial() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse(body = "%PDF-1.7 fixture"))
        server.start()
        val candidate =
            EditionCandidate(
                "src",
                "book-1",
                "Book",
                emptyList(),
                EditionFormat.PDF,
                matchConfidence = MatchConfidence.HIGH,
                downloadUri = server.url("/file").toString(),
            )
        val target = File.createTempFile("burrow", ".pdf").apply { delete() }
        try {
            assertThrows(IllegalArgumentException::class.java) {
                runBlocking {
                    AuthorizedDownloader()
                        .download(
                            candidate,
                            AuthorizationProvenance(
                                "I have rights",
                                1,
                                "other",
                                "book-1",
                                candidate.downloadUri!!,
                            ),
                            target,
                            1000,
                        )
                }
            }
            assertFalse(target.exists())
            assertEquals(0, server.requestCount)
        } finally {
            target.delete()
            server.close()
        }
    }

    @Test
    fun downloaderRequiresHttpsBeforeStartingNetworkCall() = runBlocking {
        val server = MockWebServer()
        server.start()
        val uri = server.url("/file").toString()
        val candidate =
            EditionCandidate(
                "src",
                "book-1",
                "Book",
                emptyList(),
                EditionFormat.PDF,
                matchConfidence = MatchConfidence.HIGH,
                downloadUri = uri,
            )
        val target = File.createTempFile("burrow", ".pdf").apply { delete() }
        try {
            val auth =
                AuthorizationProvenance(
                    "I am authorized to acquire this edition",
                    1,
                    "src",
                    "book-1",
                    uri,
                )
            assertThrows(IllegalArgumentException::class.java) {
                runBlocking { AuthorizedDownloader().download(candidate, auth, target, 1000) }
            }
            assertFalse(target.exists())
            assertEquals(0, server.requestCount)
        } finally {
            target.delete()
            server.close()
        }
    }

    private fun provider(id: String, action: suspend () -> List<EditionCandidate>) =
        object : AcquisitionProvider {
            override val info =
                AcquisitionSourceInfo(
                    id,
                    id,
                    setOf(SourceCapability.SEARCH),
                    SourceStatus.AVAILABLE,
                )

            override suspend fun search(query: AcquisitionQuery) = action()
        }
}
