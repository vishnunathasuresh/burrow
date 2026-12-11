package app.burrow.android

// Search interaction follows the user supplied starter's native catalogue layout.
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.burrow.core.model.*

@Composable
fun DiscoverScreen(model: BurrowViewModel, open: (Work) -> Unit, settings: () -> Unit) {
    val query by model.query.collectAsStateWithLifecycle()
    val resource by model.search.collectAsStateWithLifecycle()
    val more by model.loadingMore.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current
    val listState = rememberLazyListState()
    LaunchedEffect(query, resource.data?.page, resource.data?.works?.size) {
        val layout = listState.layoutInfo
        if (
            query.isNotBlank() &&
                resource.data?.hasMore == true &&
                layout.visibleItemsInfo.lastOrNull()?.index?.let {
                    it >= layout.totalItemsCount - 3
                } == true
        )
            model.loadMore()
    }
    Column(Modifier.fillMaxSize()) {
        Header(settings)
        OutlinedTextField(
            query,
            model::setQuery,
            Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            label = { Text("Search books in any language") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
            trailingIcon = {
                if (query.isNotEmpty())
                    TextButton(onClick = { model.setQuery("") }) { Text("Clear") }
            },
        )
        Row(
            Modifier.fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Catalogue.entries
                .filter { it.query != null }
                .forEach { catalogue ->
                    AssistChip(
                        onClick = { model.setQuery(catalogue.query.orEmpty()) },
                        label = { Text(catalogue.label) },
                    )
                }
        }
        if (query.isBlank())
            EmptyState(
                "A world of books",
                "Search by title, author, subject, or language. Results come from Open Library.",
            )
        else
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val works = resource.data?.works.orEmpty()
                items(works, key = { it.id }) { work -> SearchResult(work, open) }
                if (resource.refreshing && works.isEmpty()) item { LoadingBooks() }
                resource.error?.let { error ->
                    item {
                        Notice(
                            if (works.isNotEmpty()) "Showing cached results. $error" else error,
                            { model.setQuery(query, true) },
                        )
                    }
                }
                if (!resource.refreshing && works.isEmpty() && resource.error == null)
                    item {
                        EmptyState("No results yet", "Try a title, author, or a broader search.")
                    }
                if (resource.data?.hasMore == true)
                    item {
                        OutlinedButton(
                            onClick = model::loadMore,
                            enabled = !more,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) {
                            Text(if (more) "Loading more…" else "Load more")
                        }
                    }
            }
    }
}

@Composable
private fun SearchResult(work: Work, open: (Work) -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .heightIn(min = 112.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable { open(work) }
            .padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BookCover(work, Modifier.width(62.dp).aspectRatio(2f / 3f))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(
                work.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (work.authors.isNotEmpty())
                Text(
                    work.authors.joinToString(),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            work.firstPublished?.let {
                Text(
                    "First published $it",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        BurrowIcon(Glyph.NEXT)
    }
}
