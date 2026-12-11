package app.burrow.core.model

import org.junit.Assert.*
import org.junit.Test

class IdentityTest {
    @Test
    fun externalIdentityIsStableAndNotDerivedFromTheTitle() {
        val first = Work(key = "/works/OL5709594W", title = "The Clockwise Man")
        assertEquals(first.id, first.copy(title = "A translated title").id)
        assertNotEquals(first.id, first.copy(key = "/works/OL514897W").id)
        assertNotEquals(first.id, first.copy(provider = "hardcover").id)
    }

    @Test
    fun normalizationPreservesNonLatinLettersAndDoesNotDecideIdentity() {
        assertEquals("കഥ", normalizedTitle("  കഥ  "))
        assertEquals("the left hand", normalizedTitle("The   Left Hand"))
        assertNotEquals(Work("/works/OL1W", "Same").id, Work("/works/OL2W", "Same").id)
    }

    @Test
    fun metadataRefreshDoesNotDiscardRicherKnownFields() {
        val detailed =
            Work(
                "/works/OL1W",
                "Book",
                authors = listOf("Author"),
                description = "Text",
                detailed = true,
            )
        val refreshed = detailed.merge(Work("/works/OL1W", "Book updated", coverId = 12))
        assertEquals("Text", refreshed.description)
        assertEquals(listOf("Author"), refreshed.authors)
        assertEquals(12L, refreshed.coverId)
        assertTrue(refreshed.detailed)
    }
}
