package app.burrow.data.providers

import app.burrow.core.model.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

/** Synthetic fixtures follow the documented upstream envelope; no live accounts or books. */
class SourceParsingTest {
    @Test
    fun zlibSearchRetainsLookupReferenceAndNeverTreatsItAsAFile() {
        val record =
            ZLibraryEapiProvider("https://Configured.example:443/")
                .parseSearch(
                    """{
          "success":1,"books":[{"id":12,"hash":"aabbccdd","title":"Fixture","author":"A Reader","language":"French","extension":"epub","filesize":1024}]
        }"""
                )
                .single()
        assertEquals("12:aabbccdd", record.sourceWorkId)
        assertEquals("https://configured.example", record.providerOrigin)
        assertEquals(EditionFormat.EPUB, record.format)
        assertEquals("French", record.language)
        assertEquals(MatchConfidence.LOW, record.matchConfidence)
        assertNull(record.downloadUri)
    }

    @Test
    fun editionsCannotBeResolvedThroughAnotherMirrorOrigin() = runBlocking {
        val candidate =
            ZLibraryEapiProvider("https://first.example")
                .parseSearch(
                    """{"success":1,"books":[{"id":12,"hash":"aabbccdd","title":"Fixture","extension":"epub"}]}"""
                )
                .single()
        try {
            ZLibraryEapiProvider("https://second.example").resolveDownload(candidate)
            fail("Origin must remain bound")
        } catch (_: IllegalArgumentException) {}
    }

    @Test
    fun accountFailuresAreTypedAndDoNotEchoSensitiveProviderMessages() {
        val error =
            assertThrows(ProviderException::class.java) {
                ZLibraryEapiProvider("https://configured.example")
                    .parseSearch(
                        """{"success":0,"error":"login required private-fixture-string"}"""
                    )
            }
        assertEquals(SourceErrorKind.AUTH_REQUIRED, error.kind)
        assertFalse(error.message!!.contains("private-fixture-string"))
    }

    @Test
    fun librivoxChapterTracksAreIdentifiedAsMp3NotM4bOrOneDownload() {
        val record =
            LibriVoxProvider()
                .parseSearch(
                    """{"books":[{
          "id":"123","title":"Audio fixture","language":"English",
          "authors":[{"first_name":"A","last_name":"Reader"}],
          "url_zip_file":"https://archive.org/download/fixture/tracks.zip",
          "sections":[{"section_number":"1","title":"Chapter One","listen_url":"https://archive.org/download/fixture/01.mp3"}]
        }]}"""
                )
                .single()
        assertEquals(EditionFormat.MP3, record.format)
        assertNull(record.downloadUri)
        assertEquals(listOf("A Reader"), record.authors)
        assertEquals("Chapter One", record.chapters.single().title)
        assertEquals("https://archive.org/download/fixture/01.mp3", record.chapters.single().uri)
    }

    @Test
    fun unsafeResolvedLinksAreRejectedAndMissingNestedEnvelopeCanUseTopLevelLink() {
        val origin = java.net.URI("https://configured.example")
        assertThrows(ProviderException::class.java) {
            resolveEapiFileUrl("""{"success":1,"url":"http://unsafe.example/file"}""", origin)
        }
        assertThrows(ProviderException::class.java) {
            resolveEapiFileUrl(
                """{"success":1,"url":"https://user:pass@unsafe.example/file"}""",
                origin,
            )
        }
        assertEquals(
            "https://configured.example/file",
            resolveEapiFileUrl("""{"success":1,"file":null,"link":"/file"}""", origin).toString(),
        )
    }
}
