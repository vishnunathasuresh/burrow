package app.burrow.android

// Screen hierarchy and small arch treatment adapt the user supplied Burrow starter UI.
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.burrow.core.model.*

@Composable
fun DetailsScreen(
    model: BurrowViewModel,
    key: String,
    back: () -> Unit,
    openSeries: (String) -> Unit,
) {
    var refresh by remember(key) { mutableIntStateOf(0) }
    val resource by
        remember(key, refresh) { model.repository.details(key, refresh > 0) }
            .collectAsStateWithLifecycle(initialValue = Resource())
    val saved by model.saved.collectAsStateWithLifecycle()
    val work = resource.data
    val isSaved = work?.let { w -> saved.any { it.work.id == w.id } } == true
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = back) { BurrowIcon(Glyph.BACK, "Back") }
            Text("Book details", style = MaterialTheme.typography.titleLarge)
        }
        if (work == null && resource.refreshing) LoadingBooks()
        else if (work == null)
            Notice(
                resource.error ?: "Book details are unavailable.",
                { refresh++ },
                Modifier.padding(24.dp),
            )
        else
            LazyColumn(
                contentPadding = PaddingValues(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BookCover(work, Modifier.width(142.dp).aspectRatio(2f / 3f))
                        Column(
                            Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(work.title, style = MaterialTheme.typography.headlineSmall)
                            if (work.authors.isNotEmpty())
                                Text(
                                    work.authors.joinToString(),
                                    style = MaterialTheme.typography.titleMedium,
                                )
                            work.firstPublished?.let {
                                Text(
                                    "First published $it",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                            Button(
                                onClick = { model.toggle(work) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text(if (isSaved) "Remove from readlist" else "Save to readlist")
                            }
                        }
                    }
                }
                if (resource.refreshing || resource.error != null)
                    item {
                        Notice(
                            resource.error ?: "Updating book information…",
                            { refresh++ },
                            Modifier.padding(horizontal = 24.dp),
                        )
                    }
                val description = work.description
                if (!description.isNullOrBlank())
                    item {
                        Column(
                            Modifier.padding(horizontal = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("About this book", style = MaterialTheme.typography.titleLarge)
                            Text(description, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                if (work.subjects.isNotEmpty())
                    item {
                        Column(
                            Modifier.padding(horizontal = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("Subjects", style = MaterialTheme.typography.titleLarge)
                            Text(
                                work.subjects.take(14).joinToString(" · "),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                if (work.languages.isNotEmpty())
                    item { MetadataLine("Languages", work.languages.joinToString()) }
                work.editionCount?.let { item { MetadataLine("Recorded editions", it.toString()) } }
                item { MetadataLine("Metadata source", "Open Library") }
                if (work.series.isNotEmpty())
                    item {
                        Column(
                            Modifier.padding(horizontal = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("Series", style = MaterialTheme.typography.titleLarge)
                            work.series.forEach { membership ->
                                OutlinedButton(
                                    onClick = { openSeries(membership.key) },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                ) {
                                    Text(
                                        "Browse series" +
                                            (membership.position?.let { " · position $it" } ?: "")
                                    )
                                }
                            }
                        }
                    }
                item {
                    Text(
                        "Reading state",
                        Modifier.padding(horizontal = 24.dp),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                if (isSaved)
                    item {
                        ReadingStatePicker(saved.first { it.work.id == work.id }.state) {
                            model.setState(work, it)
                        }
                    }
                if (!isSaved)
                    item {
                        Text(
                            "Save this book to track its reading state locally.",
                            Modifier.padding(horizontal = 24.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
            }
    }
}

@Composable
private fun MetadataLine(label: String, value: String) {
    Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun ReadingStatePicker(selected: ReadingState, onSelect: (ReadingState) -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ReadingState.entries.forEach { state ->
            FilterChip(
                selected == state,
                { onSelect(state) },
                label = { Text(state.label) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            )
        }
    }
}

@Composable
fun SeriesScreen(
    model: BurrowViewModel,
    key: String,
    open: (Work) -> Unit,
    openSeries: (String) -> Unit,
    back: () -> Unit,
) {
    var refresh by remember(key) { mutableIntStateOf(0) }
    val resource by
        remember(key, refresh) { model.repository.series(key, refresh > 0) }
            .collectAsStateWithLifecycle(initialValue = Resource())
    val saved by model.savedSeries.collectAsStateWithLifecycle()
    val series = resource.data
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = back) { BurrowIcon(Glyph.BACK, "Back") }
            Text("Series", style = MaterialTheme.typography.titleLarge)
        }
        if (series == null && resource.refreshing) LoadingBooks()
        else if (series == null)
            Notice(
                resource.error ?: "This series is unavailable.",
                { refresh++ },
                Modifier.padding(24.dp),
            )
        else
            LazyColumn(
                contentPadding = PaddingValues(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Column(
                        Modifier.padding(horizontal = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(series.title, style = MaterialTheme.typography.headlineMedium)
                        Text(
                            "${series.recordedCount} recorded works · provider order",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedButton(
                            onClick = { model.toggle(series) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(
                                if (saved.any { it.key == series.key }) "Remove saved series"
                                else "Save series"
                            )
                        }
                    }
                }
                if (resource.error != null || resource.refreshing)
                    item {
                        Notice(
                            resource.error ?: "Updating series…",
                            { refresh++ },
                            Modifier.padding(horizontal = 24.dp),
                        )
                    }
                itemsIndexed(series.works, key = { index, work -> "${work.id}:$index" }) {
                    index,
                    work ->
                    Column {
                        Row(
                            Modifier.fillMaxWidth()
                                .heightIn(min = 112.dp)
                                .clickable { open(work) }
                                .padding(horizontal = 20.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BookCover(work, Modifier.width(62.dp).aspectRatio(2f / 3f))
                            Column(
                                Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(work.title, style = MaterialTheme.typography.titleMedium)
                                if (work.authors.isNotEmpty())
                                    Text(
                                        work.authors.joinToString(),
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                work.series
                                    .firstOrNull { it.key == series.key }
                                    ?.position
                                    ?.let {
                                        Text(
                                            "Position $it",
                                            style = MaterialTheme.typography.labelMedium,
                                        )
                                    }
                            }
                            BurrowIcon(Glyph.NEXT)
                        }
                        if (index < series.works.lastIndex)
                            HorizontalDivider(Modifier.padding(start = 96.dp))
                    }
                }
                item {
                    Text(
                        "Provider order is shown as recorded. This list may not include every work.",
                        Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
    }
}
