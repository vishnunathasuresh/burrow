package app.burrow.android

// Screen hierarchy and small arch treatment adapt the user supplied Burrow starter UI.
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.burrow.core.model.*

@Composable
fun SavedScreen(
    model: BurrowViewModel,
    readlist: Boolean,
    open: (Work) -> Unit,
    openSeries: (String) -> Unit,
    settings: () -> Unit,
) {
    val saved by model.saved.collectAsStateWithLifecycle()
    val savedSeries by model.savedSeries.collectAsStateWithLifecycle()
    var filter by
        remember(readlist) { mutableStateOf(if (readlist) ReadingState.WANT_TO_READ else null) }
    var query by remember { mutableStateOf("") }
    val filtered =
        saved.filter {
            (filter == null || it.state == filter) &&
                (query.isBlank() ||
                    (it.work.title + it.work.authors.joinToString()).contains(query, true))
        }
    Column(Modifier.fillMaxSize()) {
        Header(settings)
        Text(
            if (readlist) "Readlist" else "Library",
            Modifier.padding(horizontal = 24.dp),
            style = MaterialTheme.typography.headlineMedium,
        )
        Text(
            if (readlist) "Books you have saved to read." else "Your saved books and series.",
            Modifier.padding(horizontal = 24.dp, vertical = 6.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
            query,
            { query = it },
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
            label = { Text("Filter saved books") },
            singleLine = true,
        )
        Row(
            Modifier.fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(filter == null, { filter = null }, label = { Text("All") })
            ReadingState.entries.forEach { s ->
                FilterChip(
                    filter == s,
                    { filter = if (filter == s) null else s },
                    label = { Text(s.label) },
                )
            }
        }
        if (filtered.isEmpty() && savedSeries.isEmpty())
            EmptyState(
                if (saved.isEmpty()) "Nothing saved yet" else "No books match this filter",
                if (saved.isEmpty()) "Save a book from its details page to add it here."
                else "Try another reading state or search term.",
            )
        else
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(filtered, key = { it.work.id }) { item ->
                    Row(
                        Modifier.fillMaxWidth()
                            .heightIn(min = 116.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { open(item.work) }
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BookCover(item.work, Modifier.width(64.dp).aspectRatio(2f / 3f))
                        Column(
                            Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Text(item.work.title, style = MaterialTheme.typography.titleMedium)
                            if (item.work.authors.isNotEmpty())
                                Text(
                                    item.work.authors.joinToString(),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            Text(
                                item.state.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        BurrowIcon(Glyph.NEXT)
                    }
                }
                if (savedSeries.isNotEmpty())
                    item {
                        Text(
                            "Saved series",
                            Modifier.padding(top = 12.dp),
                            style = MaterialTheme.typography.titleLarge,
                        )
                    }
                items(savedSeries, key = { "series:${it.key}" }) { s ->
                    OutlinedButton(
                        onClick = { openSeries(s.key) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    ) {
                        Text(s.title, Modifier.weight(1f))
                        BurrowIcon(Glyph.NEXT)
                    }
                }
            }
    }
}

@Composable
fun SettingsScreen(model: BurrowViewModel, back: () -> Unit) {
    val selected by model.theme.collectAsStateWithLifecycle()
    var licensesOpen by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = back) { BurrowIcon(Glyph.BACK, "Back") }
            Text("Settings", style = MaterialTheme.typography.headlineMedium)
        }
        Text("Appearance", style = MaterialTheme.typography.titleLarge)
        ThemeMode.entries.forEach { mode ->
            FilterChip(
                selected == mode,
                { model.setTheme(mode) },
                label = { Text(mode.label) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            )
        }
        HorizontalDivider()
        Text("Sources", style = MaterialTheme.typography.titleLarge)
        model.acquisitionProviders.forEach { source ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(source.info.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    source.info.statusMessage ?: source.info.status.name,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        BurrowViewModel.pendingSourceProviders.forEach { source ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(source.info.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    source.info.statusMessage ?: source.info.status.name,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            "Z-Library and Mobilism are not queried. Their supported access and authorization " +
                "could not be verified. Burrow will not bypass logins or access challenges.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        HorizontalDivider()
        Text("Reading space", style = MaterialTheme.typography.titleLarge)
        Text("My reading space", style = MaterialTheme.typography.bodyLarge)
        Text(
            "Saved books and reading states stay on this device.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(onClick = { licensesOpen = true }) { Text("Licences and source") }
    }
    if (licensesOpen) LicencesDialog { licensesOpen = false }
}

@Composable
private fun LicencesDialog(close: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val names =
        listOf(
            "NOTICE.txt",
            "GPL-3.0-only.txt",
            "Apache-2.0.txt",
            "Manrope-OFL.txt",
            "Lora-OFL.txt",
        )
    var selected by remember { mutableStateOf(names.first()) }
    val text by
        produceState("", selected) {
            value =
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    context.assets.open("licenses/$selected").bufferedReader().use { it.readText() }
                }
        }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Open source") },
        text = {
            Column {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    names.forEach { name ->
                        FilterChip(
                            selected == name,
                            { selected = name },
                            label = { Text(name.substringBeforeLast('.')) },
                        )
                    }
                }
                androidx.compose.foundation.text.selection.SelectionContainer {
                    Text(
                        text,
                        Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = close) { Text("Done") } },
    )
}
