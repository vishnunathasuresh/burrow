package app.burrow.android

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.burrow.core.model.*
import app.burrow.data.catalogue.CatalogueRepository
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class BurrowViewModel(
    val repository: CatalogueRepository,
    private val preferences: ReadingPreferences,
) : ViewModel() {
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
    private var searchJob: Job? = null
    private var moreJob: Job? = null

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
    }
}
