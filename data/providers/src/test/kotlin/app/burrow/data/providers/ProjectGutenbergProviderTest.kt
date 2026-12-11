package app.burrow.data.providers

import app.burrow.core.model.EditionFormat
import app.burrow.core.model.SourceErrorKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ProjectGutenbergProviderTest {
    private val provider = ProjectGutenbergProvider(minimumRequestIntervalMillis = 0)

    @Test
    fun searchParsesLiveObservedOpdsEntryWithoutInventingDownloadLink() {
        val candidate = provider.parseSearch(fixture("gutenberg-search.opds")).single()

        assertEquals("project-gutenberg", candidate.sourceId)
        assertEquals("2554", candidate.sourceWorkId)
        assertEquals("Crime and Punishment", candidate.title)
        assertEquals(listOf("Fyodor Dostoyevsky"), candidate.authors)
        assertEquals(EditionFormat.UNKNOWN, candidate.format)
        assertNull(candidate.downloadUri)
        assertEquals("https://www.gutenberg.org/ebooks/2554.opds", candidate.metadataUri)
    }

    @Test
    fun selectedEpubResolvesOnlyAdvertisedOfficialAcquisitionLink() {
        val result =
            provider.parseAcquisition(fixture("gutenberg-detail.opds"), "2554", EditionFormat.EPUB)

        assertEquals("https://www.gutenberg.org/ebooks/2554.epub.noimages", result.uri.toString())
        assertEquals(627089L, result.length)
        assertEquals("Public domain in the USA.", result.rights)
    }

    @Test
    fun doesNotMislabelGutenbergsKindleMobipocketAsAzw3() {
        val error = expectProviderError {
            provider.parseAcquisition(fixture("gutenberg-detail.opds"), "2554", EditionFormat.AZW3)
        }

        assertEquals(SourceErrorKind.UNSUPPORTED, error.kind)
    }

    @Test
    fun rejectsForeignAcquisitionHost() {
        val error = expectProviderError {
            provider.parseAcquisition(
                fixture("gutenberg-unsafe-detail.opds"),
                "2554",
                EditionFormat.EPUB,
            )
        }

        assertEquals(SourceErrorKind.INVALID_RESPONSE, error.kind)
    }

    @Test
    fun rejectsDoctypeAndExternalEntityPayloads() {
        val error = expectProviderError {
            provider.parseSearch(
                """
                <!DOCTYPE feed [<!ENTITY x SYSTEM "file:///etc/passwd">]>
                <feed xmlns="http://www.w3.org/2005/Atom"><entry><title>&x;</title></entry></feed>
                """
                    .trimIndent()
            )
        }

        assertEquals(SourceErrorKind.INVALID_RESPONSE, error.kind)
        assertTrue(error.message!!.contains("invalid or unsafe"))
    }

    private fun fixture(name: String): String =
        javaClass.getResourceAsStream("/app/burrow/data/providers/$name")!!.bufferedReader().use {
            it.readText()
        }

    private fun expectProviderError(block: () -> Unit): ProviderException =
        try {
            block()
            fail("Expected ProviderException")
            error("unreachable")
        } catch (error: ProviderException) {
            error
        }
}
