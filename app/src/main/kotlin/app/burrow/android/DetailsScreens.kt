package app.burrow.android

// Screen hierarchy and small arch treatment adapt the user supplied Burrow starter UI.
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.burrow.core.model.*
import kotlinx.coroutines.launch

@Composable
fun DetailsScreen(
    model: BurrowViewModel,
    key: String,
    back: () -> Unit,
    openSeries: (String) -> Unit,
) {
    val context = LocalContext.current
    var refresh by remember(key) { mutableIntStateOf(0) }
    val resource by
        remember(key, refresh) { model.repository.details(key, refresh > 0) }
            .collectAsStateWithLifecycle(initialValue = Resource())
    val saved by model.saved.collectAsStateWithLifecycle()
    val work = resource.data
    val isSaved = work?.let { w -> saved.any { it.work.id == w.id } } == true
    DisposableEffect(work?.id) {
        work?.let(model::activateEditionWork)
        onDispose { work?.let { model.deactivateEditionWork(it.id.toString()) } }
    }
    val documentPicker =
        androidx.activity.compose.rememberLauncherForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()
        ) { directory ->
            if (directory != null)
                model.downloadPendingPublication(directory) { savedUri ->
                    val sendIntent =
                        android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                            type = "application/epub+zip"
                            putExtra(android.content.Intent.EXTRA_STREAM, savedUri)
                            clipData =
                                android.content.ClipData.newUri(
                                    context.contentResolver,
                                    "EPUB book",
                                    savedUri,
                                )
                            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                    context.startActivity(
                        android.content.Intent.createChooser(sendIntent, "Send EPUB to a reader")
                    )
                }
            else model.cancelPublicationDownload()
        }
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
                item {
                    EditionSourcesSection(model, work) { candidate ->
                        model.preparePublicationDownload(candidate)
                        documentPicker.launch(null)
                    }
                }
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
private fun EditionSourcesSection(
    model: BurrowViewModel,
    work: Work,
    requestFolder: (EditionCandidate) -> Unit,
) {
    val editionState by model.editionSearch.collectAsStateWithLifecycle()
    val state = editionState?.takeIf { it.workId == work.id.toString() }
    val search = state?.results ?: Resource()
    var consentCandidate by remember { mutableStateOf<EditionCandidate?>(null) }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Find an edition", style = MaterialTheme.typography.titleLarge)
        Text(
            "Search Project Gutenberg for eligible ebooks and LibriVox for public-domain audio. " +
                "Sources are checked only when you ask. A saved EPUB can then be shared to Kindle " +
                "or another compatible reading app if it appears in Android’s share sheet.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(
            onClick = { model.findEditions(work) },
            enabled = !search.refreshing,
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Text(if (search.refreshing) "Searching sources…" else "Find editions")
        }
        search.error?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        state?.message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        if (state?.downloadingKey != null)
            Text(
                "Downloading and validating the selected EPUB…",
                style = MaterialTheme.typography.bodySmall,
            )
        search.data?.let { results ->
            if (results.isEmpty()) Text("No enabled sources returned a match.")
            results.forEach { result ->
                val provider =
                    model.acquisitionProviders.firstOrNull { it.info.id == result.sourceId }
                val providerName = provider?.info?.name ?: result.sourceId
                val canResolve =
                    provider?.info?.capabilities?.contains(SourceCapability.RESOLVE) == true
                Text(providerName, style = MaterialTheme.typography.titleMedium)
                result.error?.let {
                    Text(
                        "This source could not be searched right now.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                result.candidates.forEach { candidate ->
                    Column(
                        Modifier.fillMaxWidth()
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant,
                                MaterialTheme.shapes.medium,
                            )
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(candidate.title, style = MaterialTheme.typography.titleSmall)
                        if (candidate.authors.isNotEmpty())
                            Text(
                                candidate.authors.joinToString(),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        val format =
                            when (candidate.format) {
                                EditionFormat.UNKNOWN -> "Format not yet confirmed"
                                EditionFormat.MP3 -> "Chaptered MP3 · not M4B"
                                else -> candidate.format.name
                            }
                        Text(format, style = MaterialTheme.typography.labelMedium)
                        if (candidate.chapters.isNotEmpty())
                            Text(
                                "${candidate.chapters.size} audio chapters · playback is not available yet",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        val key = "${candidate.sourceId}:${candidate.sourceWorkId}"
                        val resolvedCandidate = state?.resolvedCandidates?.get(key)
                        if (candidate.format == EditionFormat.UNKNOWN && canResolve) {
                            OutlinedButton(
                                onClick = {
                                    model.resolveEdition(work, candidate, EditionFormat.EPUB)
                                },
                                enabled = key !in state?.resolving.orEmpty(),
                                modifier = Modifier.heightIn(min = 44.dp),
                            ) {
                                Text(
                                    if (key in state?.resolving.orEmpty()) "Checking EPUB…"
                                    else "Check EPUB"
                                )
                            }
                        }
                        if (resolvedCandidate != null) {
                            Text(
                                resolvedCandidate.attribution.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            OutlinedButton(
                                onClick = { consentCandidate = resolvedCandidate },
                                enabled = state?.downloadingKey == null,
                                modifier = Modifier.heightIn(min = 44.dp),
                            ) {
                                Text("Save EPUB & send to reader")
                            }
                        }
                    }
                }
            }
            if (results.none { it.error == null && it.candidates.isNotEmpty() })
                Text(
                    "A source listing is not the same as a verified downloadable edition. " +
                        "Burrow checks formats and access before importing files.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
        }
    }
    consentCandidate?.let { candidate ->
        AlertDialog(
            onDismissRequest = { consentCandidate = null },
            title = { Text("Confirm this edition") },
            text = {
                Text(
                    "${candidate.attribution.orEmpty()}\n\n" +
                        "Check the source's rights statement and confirm you are allowed to " +
                        "access this edition where you live before saving it."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        consentCandidate = null
                        requestFolder(candidate)
                    }
                ) {
                    Text("I can access this edition")
                }
            },
            dismissButton = { TextButton(onClick = { consentCandidate = null }) { Text("Cancel") } },
        )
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
