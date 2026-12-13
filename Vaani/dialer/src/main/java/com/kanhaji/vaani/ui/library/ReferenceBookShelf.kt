package com.kanhaji.vaani.ui.library

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kanhaji.vaani.data.library.ReferenceSummary
import com.kanhaji.vaani.ui.components.VaaniOutlinedCard

@Composable
internal fun ReferenceBookShelf(
    books: Map<String, List<ReferenceSummary>>,
    state: LazyListState,
    onOpenBook: (String) -> Unit
) {
    LazyRow(
        state = state,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(books.keys.toList(), key = { it }) { name ->
            val chapters = books.getValue(name).count { !it.bookIndex }
            ReferenceBookCover(name, chapters) { onOpenBook(name) }
        }
    }
}

@Composable
private fun ReferenceBookCover(name: String, chapters: Int, onOpen: () -> Unit) {
    val outline = MaterialTheme.colorScheme.outline
    val spine = MaterialTheme.colorScheme.outlineVariant
    Box(
        Modifier.width(154.dp).drawBehind {
            val stroke = 1.dp.toPx()
            val right = size.width - stroke
            val bottom = size.height - stroke
            val radius = 12.dp.toPx()
            val pageEdge = Path().apply {
                moveTo(right, radius)
                lineTo(right, bottom - radius)
                quadraticTo(right, bottom, right - radius, bottom)
                lineTo(radius, bottom)
            }
            drawPath(pageEdge, color = spine, style = Stroke(stroke))
        }
    ) {
        VaaniOutlinedCard(
            modifier = Modifier.fillMaxWidth().padding(end = 5.dp, bottom = 5.dp),
            cornerRadius = 12.dp,
            idleBorderColor = outline.copy(alpha = 0.7f),
            onClick = onOpen
        ) {
            Column(
                Modifier.fillMaxWidth().heightIn(min = 178.dp)
                    .drawBehind {
                        val binding = 13.dp.toPx()
                        drawLine(spine, Offset(binding, 0f), Offset(binding, size.height), 1.dp.toPx())
                    }
                    .padding(start = 25.dp, end = 13.dp, top = 16.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    name,
                    style = MaterialTheme.typography.titleLarge,
                    fontFamily = FontFamily.Serif,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    if (chapters == 1) "1 chapter" else "$chapters chapters",
                    modifier = Modifier.padding(top = 10.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
