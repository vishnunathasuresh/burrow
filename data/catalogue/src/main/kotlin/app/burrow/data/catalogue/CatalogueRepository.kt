package app.burrow.data.catalogue

import androidx.room.withTransaction
import app.burrow.core.model.*
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

class CatalogueRepository(
    private val database: BurrowDatabase,
    private val provider: MetadataProvider,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val dao = database.dao()
    private val json = Json { ignoreUnknownKeys = true }
    val saved: Flow<List<SavedWork>> =
        dao.saved(DEFAULT_PROFILE)
            .map { rows ->
                rows.map {
                    SavedWork(
                        decodeWork(it.work),
                        ReadingState.valueOf(it.entry.state),
                        it.entry.savedAt,
                    )
                }
            }
            .flowOn(Dispatchers.Default)
    val savedSeries: Flow<List<LiterarySeries>> =
        dao.savedSeries(DEFAULT_PROFILE)
            .map { rows -> rows.map { json.decodeFromString<LiterarySeries>(it.payload) } }
            .flowOn(Dispatchers.Default)

    fun catalogue(catalogue: Catalogue, refresh: Boolean = false): Flow<Resource<CataloguePage>> =
        cached("${provider.id}:catalogue:$catalogue", refresh) {
            provider.catalogue(catalogue).also { page -> page.works.forEach { remember(it) } }
        }

    fun search(
        query: String,
        page: Int = 1,
        refresh: Boolean = false,
    ): Flow<Resource<CataloguePage>> =
        cached("${provider.id}:search:${query.trim()}:$page", refresh) {
            provider.search(query.trim(), page).also { result ->
                result.works.forEach { remember(it) }
            }
        }

    fun details(key: String, refresh: Boolean = false): Flow<Resource<Work>> =
        flow {
                val known = dao.work(Work(key, "").id)?.let(::decodeWork)
                if (known != null)
                    emit(Resource(data = known, refreshing = !known.detailed || refresh))
                cached("${provider.id}:details:$key", refresh) { remember(provider.details(key)) }
                    .collect { state ->
                        emit(
                            state.copy(
                                data = state.data ?: known,
                                stale = state.stale || (state.error != null && known != null),
                            )
                        )
                    }
            }
            .flowOn(Dispatchers.IO)

    fun series(key: String, refresh: Boolean = false): Flow<Resource<LiterarySeries>> =
        flow<Resource<LiterarySeries>> {
                val saved =
                    dao.savedSeries(DEFAULT_PROFILE, key)?.let {
                        json.decodeFromString<LiterarySeries>(it.payload)
                    }
                if (saved != null) emit(Resource(saved, refreshing = true))
                cached("${provider.id}:series:$key", refresh) {
                        provider.series(key).also { result ->
                            result.works.forEach { remember(it) }
                            dao.savedSeries(DEFAULT_PROFILE, key)?.let { existing ->
                                dao.saveSeries(existing.copy(payload = json.encodeToString(result)))
                            }
                        }
                    }
                    .collect { state ->
                        emit(
                            state.copy(
                                data = state.data ?: saved,
                                stale = state.stale || (state.error != null && saved != null),
                            )
                        )
                    }
            }
            .flowOn(Dispatchers.IO)

    suspend fun save(work: Work, state: ReadingState = ReadingState.WANT_TO_READ) {
        database.withTransaction {
            dao.ensureProfile(ProfileEntity())
            remember(work)
            val existing = dao.entry(DEFAULT_PROFILE, work.id)
            dao.upsertReadlist(
                ReadlistEntity(DEFAULT_PROFILE, work.id, state.name, existing?.savedAt ?: now())
            )
        }
    }

    suspend fun remove(work: Work) = dao.remove(DEFAULT_PROFILE, work.id)

    suspend fun save(series: LiterarySeries) =
        database.withTransaction {
            dao.ensureProfile(ProfileEntity())
            dao.saveSeries(
                SavedSeriesEntity(DEFAULT_PROFILE, series.key, json.encodeToString(series), now())
            )
        }

    suspend fun remove(series: LiterarySeries) = dao.removeSeries(DEFAULT_PROFILE, series.key)

    private suspend fun remember(work: Work): Work =
        database.withTransaction {
            val existing = dao.work(work.id)?.let(::decodeWork)
            val merged = existing?.merge(work) ?: work
            dao.upsertWork(
                WorkEntity(merged.id, merged.provider, merged.key, json.encodeToString(merged))
            )
            merged
        }

    private fun decodeWork(entity: WorkEntity): Work = json.decodeFromString(entity.payload)

    private inline fun <reified T> cached(
        key: String,
        refresh: Boolean,
        crossinline fetch: suspend () -> T,
    ): Flow<Resource<T>> =
        flow<Resource<T>> {
                val cache = dao.cache(key)
                val value =
                    cache?.let { runCatching { json.decodeFromString<T>(it.payload) }.getOrNull() }
                val stale =
                    cache == null || now() - cache.fetchedAt > CACHE_TTL || now() < cache.fetchedAt
                if (value != null)
                    emit(Resource(value, refreshing = stale || refresh, stale = stale))
                if (value != null && !stale && !refresh) return@flow
                if (value == null) emit(Resource(refreshing = true))
                try {
                    val result = fetch()
                    dao.cache(CacheEntity(key, json.encodeToString(result), now()))
                    dao.pruneCache()
                    emit(Resource(result))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    emit(
                        Resource(
                            value,
                            stale = value != null,
                            error =
                                when (error) {
                                    is IOException ->
                                        "Couldn't reach Open Library. ${if (value != null) "Showing saved information." else "Check your connection and retry."}"
                                    else -> "This catalogue couldn't be loaded. Try again later."
                                },
                        )
                    )
                }
            }
            .flowOn(Dispatchers.IO)

    companion object {
        const val CACHE_TTL = 24L * 60 * 60 * 1_000
    }
}
