package app.burrow.data.catalogue

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.burrow.core.model.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PersistenceTest {
    private val context
        get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    private val unavailable =
        object : MetadataProvider {
            override val id = "openlibrary"

            override suspend fun catalogue(catalogue: Catalogue, page: Int): CataloguePage =
                error("Network must not be used")

            override suspend fun search(query: String, page: Int): CataloguePage =
                error("Network must not be used")

            override suspend fun details(key: String): Work = error("Network must not be used")

            override suspend fun series(key: String): LiterarySeries =
                error("Network must not be used")
        }

    @Test
    fun savedWorkSurvivesDatabaseCloseAndMetadataUpdate() = runBlocking {
        val name = "persistence-${System.nanoTime()}.db"
        val work =
            Work(
                "/works/OL5709594W",
                "The Clockwise Man",
                authors = listOf("Justin Richards"),
                detailed = true,
            )
        var db = BurrowDatabase.open(context, name)
        try {
            CatalogueRepository(db, unavailable).save(work, ReadingState.READING)
            db.close()
            db = BurrowDatabase.open(context, name)
            val repository = CatalogueRepository(db, unavailable)
            assertEquals(work.id, repository.saved.first().single().work.id)
            assertEquals(ReadingState.READING, repository.saved.first().single().state)
            db.dao()
                .upsertWork(
                    WorkEntity(
                        work.id,
                        work.provider,
                        work.key,
                        kotlinx.serialization.json.Json.encodeToString(
                            work.copy(title = "Updated metadata")
                        ),
                    )
                )
            assertEquals(ReadingState.READING, repository.saved.first().single().state)
            repository.remove(work)
            assertTrue(repository.saved.first().isEmpty())
            assertNotNull(db.dao().work(work.id))
        } finally {
            db.close()
            context.deleteDatabase(name)
        }
    }

    @Test
    fun profilesHaveIndependentReadlistsAndSeriesSavesPersist() = runBlocking {
        val name = "profiles-${System.nanoTime()}.db"
        val db = BurrowDatabase.open(context, name)
        try {
            val repository = CatalogueRepository(db, unavailable)
            val work = Work("/works/OL1W", "A book")
            repository.save(work)
            db.dao().ensureProfile(ProfileEntity("second", "Second reader"))
            assertTrue(db.dao().saved("second").first().isEmpty())
            repository.save(LiterarySeries("/series/OL327402L", "Doctor Who", 26, listOf(work)))
            assertEquals(1, repository.savedSeries.first().size)
            assertTrue(db.dao().savedSeries("second").first().isEmpty())
        } finally {
            db.close()
            context.deleteDatabase(name)
        }
    }

    @Test
    fun staleCacheIsReturnedWhenProviderFails() = runBlocking {
        val name = "offline-${System.nanoTime()}.db"
        val db = BurrowDatabase.open(context, name)
        try {
            val page = CataloguePage(listOf(Work("/works/OL1W", "Cached book")))
            db.dao()
                .cache(
                    CacheEntity(
                        "openlibrary:catalogue:TRENDING",
                        kotlinx.serialization.json.Json.encodeToString(page),
                        0,
                    )
                )
            val states = mutableListOf<Resource<CataloguePage>>()
            CatalogueRepository(db, unavailable).catalogue(Catalogue.TRENDING).collect {
                states.add(it)
            }
            assertEquals(page, states.last().data)
            assertTrue(states.last().stale)
            assertNotNull(states.last().error)
        } finally {
            db.close()
            context.deleteDatabase(name)
        }
    }

    @Test
    fun savedSeriesReopensOfflineWithoutResponseCache() = runBlocking {
        val name = "saved-series-offline-${System.nanoTime()}.db"
        var db = BurrowDatabase.open(context, name)
        val series =
            LiterarySeries(
                "/series/OL327402L",
                "Doctor Who",
                26,
                listOf(Work("/works/OL5709594W", "The Clockwise Man")),
            )
        try {
            CatalogueRepository(db, unavailable).save(series)
            db.close()
            db = BurrowDatabase.open(context, name)
            val states = mutableListOf<Resource<LiterarySeries>>()
            CatalogueRepository(db, unavailable).series(series.key).collect { states.add(it) }
            assertEquals(series, states.last().data)
            assertTrue(states.last().stale)
            assertNotNull(states.last().error)
        } finally {
            db.close()
            context.deleteDatabase(name)
        }
    }
}
