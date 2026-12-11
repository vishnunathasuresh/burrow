package app.burrow.android

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.burrow.core.model.*
import coil3.compose.AsyncImage

enum class Glyph {
    HOME,
    SEARCH,
    LIBRARY,
    BOOKMARK,
    BACK,
    SETTINGS,
    NEXT,
    CHECK,
    REFRESH,
}

private val glyphs =
    Glyph.entries.associateWith { glyph ->
        ImageVector.Builder(glyph.name, 24.dp, 24.dp, 24f, 24f)
            .apply {
                path(
                    fill = null,
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = 1.65f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                ) {
                    when (glyph) {
                        Glyph.HOME -> {
                            moveTo(3f, 10f)
                            lineTo(12f, 3f)
                            lineTo(21f, 10f)
                            lineTo(21f, 21f)
                            lineTo(15f, 21f)
                            lineTo(15f, 14f)
                            lineTo(9f, 14f)
                            lineTo(9f, 21f)
                            lineTo(3f, 21f)
                            close()
                        }
                        Glyph.SEARCH -> {
                            moveTo(17f, 10f)
                            curveTo(17f, 19f, 3f, 19f, 3f, 10f)
                            curveTo(3f, 1f, 17f, 1f, 17f, 10f)
                            close()
                            moveTo(15f, 15f)
                            lineTo(21f, 21f)
                        }
                        Glyph.LIBRARY -> {
                            moveTo(4f, 4f)
                            lineTo(4f, 21f)
                            lineTo(9f, 21f)
                            lineTo(9f, 4f)
                            close()
                            moveTo(12f, 4f)
                            lineTo(12f, 21f)
                            moveTo(16f, 4f)
                            lineTo(21f, 20f)
                            moveTo(3f, 8f)
                            lineTo(9f, 8f)
                        }
                        Glyph.BOOKMARK -> {
                            moveTo(6f, 3f)
                            lineTo(18f, 3f)
                            lineTo(18f, 21f)
                            lineTo(12f, 17f)
                            lineTo(6f, 21f)
                            close()
                        }
                        Glyph.BACK -> {
                            moveTo(15f, 4f)
                            lineTo(7f, 12f)
                            lineTo(15f, 20f)
                        }
                        Glyph.NEXT -> {
                            moveTo(9f, 5f)
                            lineTo(16f, 12f)
                            lineTo(9f, 19f)
                        }
                        Glyph.CHECK -> {
                            moveTo(4f, 12f)
                            lineTo(9f, 17f)
                            lineTo(20f, 6f)
                        }
                        Glyph.REFRESH -> {
                            moveTo(20f, 10f)
                            curveTo(18f, 1f, 4f, 2f, 4f, 12f)
                            curveTo(4f, 21f, 16f, 23f, 20f, 16f)
                            moveTo(20f, 4f)
                            lineTo(20f, 10f)
                            lineTo(14f, 10f)
                        }
                        Glyph.SETTINGS -> {
                            moveTo(4f, 6f)
                            lineTo(20f, 6f)
                            moveTo(4f, 12f)
                            lineTo(20f, 12f)
                            moveTo(4f, 18f)
                            lineTo(20f, 18f)
                            moveTo(8f, 3f)
                            lineTo(8f, 9f)
                            moveTo(16f, 9f)
                            lineTo(16f, 15f)
                            moveTo(10f, 15f)
                            lineTo(10f, 21f)
                        }
                    }
                }
            }
            .build()
    }

@Composable
fun BurrowIcon(glyph: Glyph, description: String? = null, modifier: Modifier = Modifier) {
    Icon(requireNotNull(glyphs[glyph]), description, modifier.size(24.dp))
}

@Composable
fun BookCover(work: Work, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            work.title,
            Modifier.padding(12.dp),
            style = MaterialTheme.typography.titleSmall,
            maxLines = 5,
            overflow = TextOverflow.Ellipsis,
        )
        AsyncImage(
            model = work.coverUrl,
            contentDescription = null,
            modifier = Modifier.matchParentSize(),
            contentScale = ContentScale.Crop,
        )
    }
}

@Composable
fun CoverCard(work: Work, onClick: (Work) -> Unit) {
    Column(
        Modifier.width(122.dp)
            .clickable(role = Role.Button) { onClick(work) }
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BookCover(work, Modifier.fillMaxWidth().aspectRatio(2f / 3f))
        Text(
            work.title,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (work.authors.isNotEmpty())
            Text(
                work.authors.joinToString(", "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
    }
}

@Composable
fun BookRail(
    title: String,
    works: List<Work>,
    onClick: (Work) -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                title,
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            trailing?.invoke()
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(works, key = { it.id }) { CoverCard(it, onClick) }
        }
    }
}

@Composable
fun LoadingBooks() {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        repeat(3) {
            Box(
                Modifier.weight(1f)
                    .aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(6.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
            )
        }
    }
}

@Composable
fun Notice(text: String, retry: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text,
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (retry != null) TextButton(onClick = retry) { Text("Retry") }
    }
}

@Composable
fun EmptyState(title: String, body: String, action: String? = null, onAction: () -> Unit = {}) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(title, style = MaterialTheme.typography.headlineMedium)
        Text(
            body,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (action != null) FilledTonalButton(onClick = onAction) { Text(action) }
    }
}
