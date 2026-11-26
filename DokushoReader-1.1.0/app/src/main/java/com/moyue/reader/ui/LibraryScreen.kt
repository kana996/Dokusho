package com.moyue.reader.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import com.moyue.reader.data.Book

private enum class LibraryFilter(val label: String) {
    ALL("全部"), RECENT("最近"), FAVORITE("收藏")
}

private enum class SortMode(val label: String) {
    RECENT("最近阅读"), ADDED("导入时间"), TITLE("书名")
}

@Composable
fun LibraryScreen(
    books: List<Book>,
    loading: Boolean,
    onOpenBook: (Book) -> Unit,
    onImport: () -> Unit,
    onLongPressBook: (Book) -> Unit,
    onGoSearch: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var filterName by rememberSaveable { mutableStateOf(LibraryFilter.ALL.name) }
    var sortName by rememberSaveable { mutableStateOf(SortMode.RECENT.name) }
    var sortMenu by remember { mutableStateOf(false) }
    val filter = LibraryFilter.valueOf(filterName)
    val sort = SortMode.valueOf(sortName)

    val filtered = remember(books, query, filter, sort) {
        books.asSequence()
            .filter { book ->
                query.isBlank() ||
                    book.title.contains(query, ignoreCase = true) ||
                    book.author.contains(query, ignoreCase = true)
            }
            .filter {
                when (filter) {
                    LibraryFilter.ALL -> true
                    LibraryFilter.RECENT -> it.lastOpenedAt > 0
                    LibraryFilter.FAVORITE -> it.favorite
                }
            }
            .sortedWith(
                when (sort) {
                    SortMode.RECENT -> compareByDescending<Book> { if (it.lastOpenedAt > 0) it.lastOpenedAt else it.addedAt }
                    SortMode.ADDED -> compareByDescending { it.addedAt }
                    SortMode.TITLE -> compareBy { it.title.lowercase() }
                }
            )
            .toList()
    }
    val continueBook = remember(books) {
        books.filter { it.lastOpenedAt > 0 }.maxByOrNull { it.lastOpenedAt }
    }

    if (loading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        }
        return
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 138.dp),
        state = rememberLazyGridState(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 30.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Dokusho",
                            style = MaterialTheme.typography.displaySmall,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = if (books.isEmpty()) "你的离线书房" else "离线书房 · ${books.size} 本",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    FilledTonalIconButton(
                        onClick = onImport,
                        shape = CircleShape,
                        modifier = Modifier.size(44.dp),
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "导入电子书")
                    }
                }
                Spacer(Modifier.height(18.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(15.dp),
                    placeholder = { Text("搜书名、作者", color = MaterialTheme.colorScheme.onSurfaceVariant) },
                    leadingIcon = {
                        Icon(Icons.Filled.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            TextButton(onClick = { query = "" }) { Text("清除") }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onGoSearch() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.62f),
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    ),
                )
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LibraryFilter.entries.forEach { item ->
                        FilterChip(
                            selected = filter == item,
                            onClick = { filterName = item.name },
                            label = { Text(item.label, fontSize = 13.sp) },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.padding(end = 7.dp),
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Box {
                        TextButton(onClick = { sortMenu = true }, contentPadding = PaddingValues(horizontal = 6.dp)) {
                            Text(sort.label, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Icon(
                                Icons.Filled.KeyboardArrowDown,
                                contentDescription = "排序",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                            SortMode.entries.forEach { mode ->
                                DropdownMenuItem(
                                    text = { Text(mode.label) },
                                    onClick = {
                                        sortName = mode.name
                                        sortMenu = false
                                    },
                                )
                            }
                        }
                    }
                }
                if (continueBook != null && query.isBlank() && filter == LibraryFilter.ALL) {
                    Spacer(Modifier.height(16.dp))
                    ContinueReadingCard(book = continueBook, onClick = { onOpenBook(continueBook) })
                }
                Spacer(Modifier.height(20.dp))
            }
        }

        if (books.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                EmptyLibrary(onImport = onImport)
            }
        } else if (filtered.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 48.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("没有匹配的书", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "换个关键词，或清除筛选条件",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = {
                        query = ""
                        filterName = LibraryFilter.ALL.name
                    }) { Text("清除筛选") }
                }
            }
        } else {
            items(filtered, key = { it.id }) { book ->
                BookCard(
                    book = book,
                    onClick = { onOpenBook(book) },
                    onLongClick = { onLongPressBook(book) },
                )
            }
        }
    }
}

@Composable
private fun ContinueReadingCard(book: Book, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BookCover(book = book, modifier = Modifier.width(54.dp).height(76.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "上次读到",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.65f),
                    letterSpacing = 1.sp,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    book.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontFamily = FontFamily.Serif,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "${book.progressPercent}% · ${if (book.isPaged) "第 ${book.chapterIndex + 1} 页" else "第 ${book.chapterIndex + 1} 章"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f),
                )
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { book.progress.coerceIn(0f, 1f) },
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.14f),
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                    drawStopIndicator = {},
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                Icons.Filled.KeyboardArrowRight,
                contentDescription = "继续阅读",
                tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
            )
        }
    }
}

@Composable
private fun EmptyLibrary(onImport: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        EmptyBooksArt()
        Spacer(Modifier.height(26.dp))
        Text(
            "书架还是空的",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "把电子书放进来，离线慢慢读。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(22.dp))
        Button(onClick = onImport, shape = RoundedCornerShape(14.dp)) {
            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("导入电子书")
        }
        Spacer(Modifier.height(22.dp))
        Text(
            "EPUB · PDF · TXT · MOBI · AZW3\nFB2 · DOCX · HTML · Markdown · CBZ · CBR",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            lineHeight = 19.sp,
        )
    }
}

@Composable
private fun EmptyBooksArt() {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val outline = MaterialTheme.colorScheme.outline
    val surface = MaterialTheme.colorScheme.surface
    Canvas(Modifier.size(166.dp, 118.dp)) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            color = primary.copy(alpha = 0.10f),
            topLeft = Offset(w * 0.06f, h * 0.12f),
            size = Size(w * 0.88f, h * 0.76f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(22.dp.toPx()),
        )
        drawRoundRect(
            color = secondary,
            topLeft = Offset(w * 0.16f, h * 0.30f),
            size = Size(w * 0.19f, h * 0.50f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(5.dp.toPx()),
        )
        drawRoundRect(
            color = primary,
            topLeft = Offset(w * 0.38f, h * 0.22f),
            size = Size(w * 0.22f, h * 0.58f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(5.dp.toPx()),
        )
        drawRoundRect(
            color = surface,
            topLeft = Offset(w * 0.63f, h * 0.27f),
            size = Size(w * 0.21f, h * 0.53f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(5.dp.toPx()),
        )
        drawRoundRect(
            color = outline,
            topLeft = Offset(w * 0.63f, h * 0.27f),
            size = Size(w * 0.21f, h * 0.53f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(5.dp.toPx()),
            style = Stroke(width = 1.2.dp.toPx()),
        )
        repeat(4) { i ->
            drawLine(
                color = outline.copy(alpha = 0.55f),
                start = Offset(w * 0.665f, h * (0.36f + i * 0.08f)),
                end = Offset(w * 0.805f, h * (0.36f + i * 0.08f)),
                strokeWidth = 1.4.dp.toPx(),
            )
        }
        drawLine(
            color = secondary,
            start = Offset(w * 0.44f, h * 0.36f),
            end = Offset(w * 0.54f, h * 0.36f),
            strokeWidth = 2.dp.toPx(),
        )
        drawLine(
            color = secondary.copy(alpha = 0.7f),
            start = Offset(w * 0.44f, h * 0.43f),
            end = Offset(w * 0.52f, h * 0.43f),
            strokeWidth = 2.dp.toPx(),
        )
    }
}
