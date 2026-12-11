package app.burrow.android

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.burrow.core.model.*
import app.burrow.data.catalogue.CatalogueRepository
import app.burrow.data.providers.AcquisitionEngine
import app.burrow.data.providers.AcquisitionProvider
import app.burrow.data.providers.MobilismPendingProvider
import app.burrow.data.providers.ProviderException
import app.burrow.data.providers.ZLibraryEapiProvider
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class BurrowViewModel(
    val repository: CatalogueRepository,
    private val preferences: ReadingPreferences,
    private val acquisitionEngine: AcquisitionEngine? = null,
    val acquisitionProviders: List<AcquisitionProvider> = emptyList(),
    private val publicationAcquirer: PublicationAcquirer? = null,
) : ViewModel() {
    data class EditionSearchState(
        val workId: String,
        val results: Resource<List<SourceSearchResult>>,
        val resolvedCandidates: Map<String, EditionCandidate> = emptyMap(),
        val resolving: Set<String> = emptySet(),
        val message: String? = null,
        val downloadingKey: String? = null,
    )

    val saved =
        repository.saved.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val savedSeries =
        repository.savedSeries.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            emptyList(),
        )
    val theme =
        preferences.theme.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            ThemeMode.SYSTEM,
        )
    private val mutableRows = MutableStateFlow<Map<Catalogue, Resource<CataloguePage>>>(emptyMap())
    val rows = mutableRows.asStateFlow()
    private val rowJobs = mutableMapOf<Catalogue, Job>()
    private val mutableQuery = MutableStateFlow("")
    val query = mutableQuery.asStateFlow()
    private val mutableSearch = MutableStateFlow(Resource<CataloguePage>())
    val search = mutableSearch.asStateFlow()
    private val mutableMore = MutableStateFlow(false)
    val loadingMore = mutableMore.asStateFlow()
    private val mutableMessage = MutableStateFlow<String?>(null)
    val message = mutableMessage.asStateFlow()
    private val mutableEditionSearch = MutableStateFlow<EditionSearchState?>(null)
    val editionSearch = mutableEditionSearch.asStateFlow()
    private var searchJob: Job? = null
    private var moreJob: Job? = null
    private var editionSearchJob: Job? = null
    private var activeEditionWorkId: String? = null
    private var pendingDownload: EditionCandidate? = null

    init {
        homeCatalogues.forEach { loadRow(it) }
    }

    fun loadRow(catalogue: Catalogue, refresh: Boolean = false) {
        if (
            !refresh &&
                (rowJobs[catalogue]?.isActive == true || mutableRows.value[catalogue]?.data != null)
        )
            return
        rowJobs[catalogue]?.cancel()
        rowJobs[catalogue] =
            viewModelScope.launch {
                repository.catalogue(catalogue, refresh).collect { result ->
                    mutableRows.update { it + (catalogue to result) }
                }
            }
    }

    fun setQuery(query: String, refresh: Boolean = false) {
        mutableQuery.value = query.take(300)
        searchJob?.cancel()
        moreJob?.cancel()
        mutableMore.value = false
        if (query.isBlank()) {
            mutableSearch.value = Resource()
            return
        }
        mutableSearch.value = Resource(refreshing = true)
        searchJob =
            viewModelScope.launch {
                delay(350)
                repository.search(query, refresh = refresh).collect { mutableSearch.value = it }
            }
    }

    fun loadMore() {
        val current = mutableSearch.value.data ?: return
        if (!current.hasMore || mutableMore.value || mutableSearch.value.refreshing) return
        val query = mutableQuery.value
        moreJob =
            viewModelScope.launch {
                mutableMore.value = true
                try {
                    repository.search(query, current.page + 1).collect { next ->
                        if (mutableQuery.value != query) return@collect
                        val page = next.data
                        if (page != null)
                            mutableSearch.value =
                                next.copy(
                                    data =
                                        page.copy(
                                            works =
                                                (current.works + page.works).distinctBy { it.id }
                                        )
                                )
                        if (next.error != null) mutableMessage.value = next.error
                    }
                } finally {
                    mutableMore.value = false
                }
            }
    }

    fun activateEditionWork(work: Work) {
        val workId = work.id.toString()
        if (activeEditionWorkId == workId) return
        editionSearchJob?.cancel()
        activeEditionWorkId = workId
        mutableEditionSearch.value = null
    }

    fun deactivateEditionWork(workId: String) {
        if (activeEditionWorkId != workId) return
        editionSearchJob?.cancel()
        activeEditionWorkId = null
        mutableEditionSearch.value = null
    }

    /**
     * Query sources only after the user requests editions, and publish each source as it replies.
     */
    fun findEditions(work: Work) {
        val engine = acquisitionEngine ?: return
        activateEditionWork(work)
        val workId = work.id.toString()
        editionSearchJob?.cancel()
        mutableEditionSearch.value =
            EditionSearchState(workId, Resource(data = emptyList(), refreshing = true))
        editionSearchJob =
            viewModelScope.launch {
                try {
                    engine
                        .searchIncremental(
                            AcquisitionQuery(
                                title = work.title,
                                author = work.authors.firstOrNull(),
                                language = work.languages.firstOrNull(),
                            )
                        )
                        .collect { result ->
                            if (activeEditionWorkId != workId) return@collect
                            mutableEditionSearch.update { current ->
                                val prior =
                                    current
                                        ?.takeIf { it.workId == workId }
                                        ?.results
                                        ?.data
                                        .orEmpty()
                                        .filterNot { it.sourceId == result.sourceId }
                                EditionSearchState(
                                    workId,
                                    Resource(data = prior + result, refreshing = true),
                                )
                            }
                        }
                    if (activeEditionWorkId == workId)
                        mutableEditionSearch.update { current ->
                            current
                                ?.takeIf { it.workId == workId }
                                ?.copy(results = current.results.copy(refreshing = false))
                        }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    if (activeEditionWorkId == workId)
                        mutableEditionSearch.update { current ->
                            current
                                ?.takeIf { it.workId == workId }
                                ?.copy(
                                    results =
                                        current.results.copy(
                                            refreshing = false,
                                            error =
                                                "Couldn't search the enabled sources. Try again.",
                                        )
                                )
                        }
                }
            }
    }

    fun resolveEdition(work: Work, candidate: EditionCandidate, format: EditionFormat) {
        val engine = acquisitionEngine ?: return
        val workId = work.id.toString()
        if (activeEditionWorkId != workId) return
        val key = candidate.key()
        mutableEditionSearch.update { current ->
            current
                ?.takeIf { it.workId == workId }
                ?.copy(resolving = current.resolving + key, message = null)
        }
        viewModelScope.launch {
            try {
                val resolved = engine.resolve(candidate, format)
                if (activeEditionWorkId == workId)
                    mutableEditionSearch.update { current ->
                        current
                            ?.takeIf { it.workId == workId }
                            ?.copy(
                                resolvedCandidates = current.resolvedCandidates + (key to resolved)
                            )
                    }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (activeEditionWorkId == workId) {
                    val message =
                        when (error) {
                            is ProviderException ->
                                when (error.kind) {
                                    SourceErrorKind.UNSUPPORTED ->
                                        "This edition does not advertise an EPUB file."
                                    SourceErrorKind.INVALID_RESPONSE ->
                                        "The source returned an invalid edition link."
                                    else -> "The source could not be reached. Try again later."
                                }
                            else -> "The source could not be reached. Try again later."
                        }
                    mutableEditionSearch.update { current ->
                        current?.takeIf { it.workId == workId }?.copy(message = message)
                    }
                }
            } finally {
                if (activeEditionWorkId == workId)
                    mutableEditionSearch.update { current ->
                        current
                            ?.takeIf { it.workId == workId }
                            ?.copy(resolving = current.resolving - key)
                    }
            }
        }
    }

    fun preparePublicationDownload(candidate: EditionCandidate) {
        pendingDownload = candidate
    }

    fun cancelPublicationDownload() {
        pendingDownload = null
    }

    fun downloadPendingPublication(
        directory: android.net.Uri,
        onSaved: (android.net.Uri) -> Unit = {},
    ) {
        val candidate = pendingDownload ?: return
        val acquirer = publicationAcquirer ?: return
        pendingDownload = null
        val workId = activeEditionWorkId ?: return
        val key = candidate.key()
        mutableEditionSearch.update { current ->
            current?.takeIf { it.workId == workId }?.copy(downloadingKey = key, message = null)
        }
        viewModelScope.launch {
            try {
                val savedUri = acquirer.download(candidate, directory, candidate.title)
                if (activeEditionWorkId == workId)
                    mutableEditionSearch.update { current ->
                        current
                            ?.takeIf { it.workId == workId }
                            ?.copy(
                                message =
                                    "Saved the validated EPUB. Choose a compatible reader to share it."
                            )
                    }
                onSaved(savedUri)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (activeEditionWorkId == workId)
                    mutableEditionSearch.update { current ->
                        current
                            ?.takeIf { it.workId == workId }
                            ?.copy(
                                message =
                                    "The EPUB could not be validated or saved. Nothing was replaced."
                            )
                    }
            } finally {
                if (activeEditionWorkId == workId)
                    mutableEditionSearch.update { current ->
                        current?.takeIf { it.workId == workId }?.copy(downloadingKey = null)
                    }
            }
        }
    }

    private fun EditionCandidate.key() = "$sourceId:$sourceWorkId"

    fun toggle(work: Work) = action {
        if (saved.value.any { it.work.id == work.id }) repository.remove(work)
        else repository.save(work)
    }

    fun setState(work: Work, state: ReadingState) = action { repository.save(work, state) }

    fun toggle(series: LiterarySeries) = action {
        if (savedSeries.value.any { it.key == series.key }) repository.remove(series)
        else repository.save(series)
    }

    fun setTheme(theme: ThemeMode) = action { preferences.setTheme(theme) }

    fun clearMessage() {
        mutableMessage.value = null
    }

    private fun action(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutableMessage.value = "Couldn't save your change. Please try again."
            }
        }
    }

    companion object {
        val homeCatalogues = listOf(Catalogue.TRENDING, Catalogue.FANTASY, Catalogue.FICTION)

        /** Pending integrations stay visible for accurate source status, but are never queried. */
        val pendingSourceProviders = listOf(ZLibraryEapiProvider(null), MobilismPendingProvider())
    }
}
