package app.burrow.android

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.burrow.core.model.*
import app.burrow.data.catalogue.BurrowDatabase
import app.burrow.data.catalogue.CatalogueRepository
import app.burrow.data.providers.AcquisitionEngine
import app.burrow.data.providers.AcquisitionProvider
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Exercises the real catalogue UI/repository/Room path with deterministic provider responses. */
@RunWith(AndroidJUnit4::class)
class CatalogueFlowTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var database: BurrowDatabase
    private lateinit var model: BurrowViewModel
    private lateinit var provider: FakeMetadataProvider
    private lateinit var sourceProvider: FakeAcquisitionProvider
    private lateinit var dbName: String
    private val viewModelStore = ViewModelStore()

    private val seriesKey = "/series/OL000123L"
    private val book =
        Work(
            key = "/works/OL000123W",
            title = "The Burrowed Archive",
            authors = listOf("A. Reader"),
            description = "A book returned by the test metadata provider.",
            subjects = listOf("Fiction"),
            series = listOf(SeriesMembership(seriesKey, "1")),
        )

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        dbName = "burrow-ui-test-${UUID.randomUUID()}.db"
        database = BurrowDatabase.open(context, dbName)
        provider = FakeMetadataProvider(book)
        sourceProvider = FakeAcquisitionProvider()
        model =
            BurrowViewModel(
                CatalogueRepository(database, provider),
                ReadingPreferences(context),
                AcquisitionEngine(listOf(sourceProvider)),
                listOf(sourceProvider),
            )
        viewModelStore.put("catalogue-flow", model)
        compose.setContent { BurrowTheme(ThemeMode.LIGHT) { BurrowApp(model) } }
    }

    @After
    fun tearDown() {
        viewModelStore.clear()
        database.close()
        ApplicationProvider.getApplicationContext<Context>().deleteDatabase(dbName)
    }

    @Test
    fun discoverDetailsSaveAndReopenFromReadlist() = runBlocking {
        compose.onNodeWithText("Discover").performClick()
        compose.onNodeWithText("Search books in any language").performTextInput("burrowed")
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("The Burrowed Archive").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("The Burrowed Archive").performClick()
        compose.onNodeWithText("A book returned by the test metadata provider.").assertIsDisplayed()
        compose.onNodeWithText("Save to readlist").performClick()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Readlist").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("The Burrowed Archive").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("The Burrowed Archive").assertIsDisplayed()
        compose.onAllNodesWithText("Want to read").assertCountEquals(2)

        viewModelStore.clear()
        database.close()
        database = BurrowDatabase.open(ApplicationProvider.getApplicationContext(), dbName)
        val reopened = CatalogueRepository(database, provider).saved.first()
        assertEquals(listOf(book.id), reopened.map { it.work.id })
        assertEquals(ReadingState.WANT_TO_READ, reopened.single().state)
    }

    @Test
    fun detailsSearchesAcquisitionSourcesOnlyOnRequest() {
        compose.onNodeWithText("Discover").performClick()
        compose.onNodeWithText("Search books in any language").performTextInput("burrowed")
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("The Burrowed Archive").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("The Burrowed Archive").performClick()
        compose.onNodeWithText("Find editions").performClick()
        compose.waitUntil(10_000) {
            compose
                .onAllNodesWithText("A sample authorized edition")
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        compose.onNodeWithText("Sample source").assertIsDisplayed()
        compose.onNodeWithText("Format not yet confirmed").assertIsDisplayed()
    }

    private class FakeMetadataProvider(private val work: Work) : MetadataProvider {
        override val id = "test"

        override suspend fun catalogue(catalogue: Catalogue, page: Int) =
            CataloguePage(listOf(work))

        override suspend fun search(query: String, page: Int) =
            CataloguePage(if (query.contains("burrowed", true)) listOf(work) else emptyList())

        override suspend fun details(key: String) = work.copy(detailed = true)

        override suspend fun series(key: String) =
            LiterarySeries(key, "The Archive", 1, listOf(work))
    }

    private class FakeAcquisitionProvider : AcquisitionProvider {
        override val info =
            AcquisitionSourceInfo(
                id = "sample-source",
                name = "Sample source",
                capabilities = setOf(SourceCapability.SEARCH),
                status = SourceStatus.AVAILABLE,
            )

        override suspend fun search(query: AcquisitionQuery) =
            listOf(
                EditionCandidate(
                    sourceId = info.id,
                    sourceWorkId = "edition-1",
                    title = "A sample authorized edition",
                    authors = listOf("A. Reader"),
                    format = EditionFormat.UNKNOWN,
                    matchConfidence = MatchConfidence.LOW,
                    metadataUri = "https://example.org/book",
                )
            )
    }
}
