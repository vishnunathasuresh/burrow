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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.burrow.core.model.*
import app.burrow.data.catalogue.OpenLibraryProvider
import coil3.compose.AsyncImage

@Composable
fun Header(onSettings: () -> Unit, onDiscover: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            BurrowArchMark(Modifier.size(27.dp))
            Text(
                "burrow",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
            )
        }
        if (onDiscover != null) TextButton(onClick = onDiscover) { Text("Explore") }
        IconButton(
            onClick = onSettings,
            modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
        ) {
            BurrowIcon(Glyph.SETTINGS, "Settings")
        }
    }
}

/** Small native arch mark adapted from the user supplied starter's Burrow logo treatment. */
@Composable
private fun BurrowArchMark(modifier: Modifier = Modifier) {
    val foreground = MaterialTheme.colorScheme.onSurface
    val accent = MaterialTheme.colorScheme.secondary.copy(alpha = .4f)
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val back =
            Path().apply {
                moveTo(w * .35f, h * .9f)
                lineTo(w * .35f, h * .48f)
                cubicTo(w * .35f, h * .12f, w * .86f, h * .14f, w * .86f, h * .5f)
                lineTo(w * .86f, h * .88f)
            }
        drawPath(back, accent, style = Stroke(w * .12f, cap = StrokeCap.Round))
        val front =
            Path().apply {
                moveTo(w * .18f, h * .88f)
                lineTo(w * .18f, h * .48f)
                cubicTo(w * .18f, h * .14f, w * .68f, h * .14f, w * .68f, h * .5f)
                lineTo(w * .68f, h * .9f)
            }
        drawPath(front, foreground, style = Stroke(w * .16f, cap = StrokeCap.Round))
    }
}

@Composable
fun HomeScreen(
    model: BurrowViewModel,
    open: (Work) -> Unit,
    series: (String) -> Unit,
    settings: () -> Unit,
    discover: () -> Unit,
) {
    val rows by model.rows.collectAsStateWithLifecycle()
    val saved by model.saved.collectAsStateWithLifecycle()
    val savedSeries by model.savedSeries.collectAsStateWithLifecycle()
    val exampleSeries by
        remember { model.repository.series(OpenLibraryProvider.EXAMPLE_SERIES) }
            .collectAsStateWithLifecycle(initialValue = Resource())
    val scroll = rememberScrollState()
    Column(
        Modifier.fillMaxSize().verticalScroll(scroll),
        verticalArrangement = Arrangement.spacedBy(28.dp),
    ) {
        Header(settings, discover)
        val featured = rows[Catalogue.TRENDING]?.data?.works?.firstOrNull()
        if (featured != null) FeaturedBook(featured, open)
        else if (rows[Catalogue.TRENDING]?.refreshing == true || rows[Catalogue.TRENDING] == null)
            LoadingBooks()
        else
            Notice(
                rows[Catalogue.TRENDING]?.error ?: "No featured book is available yet.",
                { model.loadRow(Catalogue.TRENDING, true) },
                Modifier.padding(horizontal = 24.dp),
            )
        rows[Catalogue.TRENDING]?.error?.let {
            Notice(
                if (rows[Catalogue.TRENDING]?.data != null) "Showing saved catalogue. $it" else it,
                { model.loadRow(Catalogue.TRENDING, true) },
                Modifier.padding(horizontal = 24.dp),
            )
        }
        saved
            .takeIf { it.isNotEmpty() }
            ?.let { list -> BookRail("Your saved books", list.map { it.work }, open) }
        rows[Catalogue.TRENDING]
            ?.data
            ?.works
            ?.drop(1)
            ?.takeIf { it.isNotEmpty() }
            ?.let { works -> BookRail("Trending on Open Library", works, open) }
        BurrowViewModel.homeCatalogues.drop(1).forEach { catalogue ->
            val resource = rows[catalogue]
            val page = resource?.data
            if (page?.works?.isNotEmpty() == true) BookRail(catalogue.label, page.works, open)
            else if (resource?.refreshing == true || resource == null) {
                Text(
                    catalogue.label,
                    Modifier.padding(horizontal = 24.dp),
                    style = MaterialTheme.typography.titleLarge,
                )
                LoadingBooks()
            } else
                Notice(
                    resource.error ?: "No books found in this row.",
                    { model.loadRow(catalogue, true) },
                    Modifier.padding(horizontal = 24.dp),
                )
            resource
                ?.error
                ?.takeIf { resource.data != null }
                ?.let {
                    Notice(
                        "Showing saved row. $it",
                        { model.loadRow(catalogue, true) },
                        Modifier.padding(horizontal = 24.dp),
                    )
                }
        }
        val providerSeries = exampleSeries.data
        if (providerSeries != null) {
            BookRail(
                providerSeries.title,
                providerSeries.works,
                open,
                trailing = {
                    TextButton(onClick = { series(providerSeries.key) }) { Text("Series details") }
                },
            )
            exampleSeries.error?.let {
                Notice(
                    "Showing saved series. $it",
                    { /* refresh through series details */
                        series(providerSeries.key)
                    },
                    Modifier.padding(horizontal = 24.dp),
                )
            }
        } else if (exampleSeries.refreshing) {
            Text(
                "A series to explore",
                Modifier.padding(horizontal = 24.dp),
                style = MaterialTheme.typography.titleLarge,
            )
            LoadingBooks()
        } else if (savedSeries.isNotEmpty())
            SeriesInvitation(savedSeries.first().key, savedSeries.first().title, series)
        else
            Notice(
                exampleSeries.error ?: "A provider series is not available right now.",
                { series(OpenLibraryProvider.EXAMPLE_SERIES) },
                Modifier.padding(horizontal = 24.dp),
            )
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun FeaturedBook(work: Work, open: (Work) -> Unit) {
    val background = MaterialTheme.colorScheme.background
    Box(
        Modifier.fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(370.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable { open(work) }
    ) {
        if (work.coverUrl != null)
            AsyncImage(
                work.coverUrl,
                null,
                Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        else Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHigh))
        Box(
            Modifier.fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = .03f),
                            Color.Black.copy(alpha = .22f),
                            background.copy(alpha = .98f),
                        )
                    )
                )
        )
        Column(
            Modifier.align(Alignment.BottomStart).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "TRENDING ON OPEN LIBRARY",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                work.title,
                style = MaterialTheme.typography.headlineMedium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            if (work.authors.isNotEmpty())
                Text(
                    work.authors.joinToString(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            Text(
                "Explore book  →",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun SeriesInvitation(key: String, title: String, onClick: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .padding(horizontal = 24.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .clickable { onClick(key) }
            .padding(20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text("Browse provider order", style = MaterialTheme.typography.bodyMedium)
        }
        BurrowIcon(Glyph.NEXT)
    }
}
