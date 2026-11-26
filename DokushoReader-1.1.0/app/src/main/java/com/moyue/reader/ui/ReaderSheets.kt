package com.moyue.reader.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moyue.reader.data.Book
import com.moyue.reader.data.Bookmark
import com.moyue.reader.data.ImportedFont
import com.moyue.reader.data.ReaderSettings
import com.moyue.reader.data.SearchHit
import com.moyue.reader.data.ThemeMode
import com.moyue.reader.ui.theme.MoYueTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

@Composable
fun ReaderSettingsSheet(
    settings: ReaderSettings,
    fonts: List<ImportedFont>,
    palette: ReaderPalette,
    onDismiss: () -> Unit,
    onSettingsChange: ((ReaderSettings) -> ReaderSettings) -> Unit,
    onImportFont: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.surface,
    ) {
        MoYueTheme(themeMode = if (palette.isDark) ThemeMode.DARK else ThemeMode.LIGHT) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, bottom = 28.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "阅读设置",
                        style = MaterialTheme.typography.titleLarge,
                        fontFamily = FontFamily.Serif,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Clear, contentDescription = "关闭")
                    }
                }
                Spacer(Modifier.height(6.dp))
                ThemeModeControl(settings, onSettingsChange)
                Spacer(Modifier.height(16.dp))
                BackgroundControl(settings, onSettingsChange)
                Spacer(Modifier.height(16.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(14.dp))
                EyeCareControl(settings, onSettingsChange)
                Spacer(Modifier.height(16.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(14.dp))
                FontSizeControl(settings, onSettingsChange, compact = true)
                Spacer(Modifier.height(6.dp))
                LineHeightControl(settings, onSettingsChange)
                Spacer(Modifier.height(6.dp))
                MarginControl(settings, onSettingsChange)
                Spacer(Modifier.height(8.dp))
                IndentControl(settings, onSettingsChange)
                Spacer(Modifier.height(16.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(14.dp))
                FontFamilyControl(
                    settings = settings,
                    fonts = fonts,
                    onChange = onSettingsChange,
                    onImportFont = onImportFont,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "背景选择「跟随系统」时，会随手机的深色模式自动切换。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun TocSheet(
    book: Book,
    current: Int,
    bookmarks: List<Bookmark>,
    palette: ReaderPalette,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit,
    onSelectBookmark: (Bookmark) -> Unit,
    onDeleteBookmark: (Bookmark) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showBookmarks by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.surface,
    ) {
        MoYueTheme(themeMode = if (palette.isDark) ThemeMode.DARK else ThemeMode.LIGHT) {
            Column(
                Modifier
                    .fillMaxHeight(0.82f)
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("目录", style = MaterialTheme.typography.titleLarge, fontFamily = FontFamily.Serif)
                        Text(
                            if (book.isPaged) "共 ${if (book.isPdf) book.pageCount else book.chapters.size} 页"
                            else "共 ${book.chapters.size} 章",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Clear, contentDescription = "关闭")
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !showBookmarks,
                        onClick = { showBookmarks = false },
                        label = { Text("目录") },
                        shape = RoundedCornerShape(9.dp),
                    )
                    FilterChip(
                        selected = showBookmarks,
                        onClick = { showBookmarks = true },
                        label = { Text("书签 ${bookmarks.size}") },
                        shape = RoundedCornerShape(9.dp),
                    )
                }
                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                if (showBookmarks) {
                    if (bookmarks.isEmpty()) {
                        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                            Text(
                                "还没有书签\n阅读时点顶部的书签图标即可添加",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            )
                        }
                    } else {
                        LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                            items(bookmarks, key = { it.id }) { mark ->
                                BookmarkRow(
                                    bookmark = mark,
                                    book = book,
                                    onClick = {
                                        onSelectBookmark(mark)
                                        onDismiss()
                                    },
                                    onDelete = { onDeleteBookmark(mark) },
                                )
                            }
                        }
                    }
                } else if (book.isPdf) {
                    LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                        items(book.pageCount) { page ->
                            TocRow(
                                title = "第 ${page + 1} 页",
                                selected = page == current,
                                onClick = {
                                    onSelect(page)
                                    onDismiss()
                                },
                            )
                        }
                    }
                } else {
                    val entries = book.toc.ifEmpty {
                        book.chapters.mapIndexed { index, chapter ->
                            com.moyue.reader.data.TocItem(chapter.title, index)
                        }
                    }
                    LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                        itemsIndexed(entries) { _, item ->
                            TocRow(
                                title = item.title,
                                selected = item.chapterIndex == current,
                                onClick = {
                                    onSelect(item.chapterIndex)
                                    onDismiss()
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BookmarkRow(
    bookmark: Bookmark,
    book: Book,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                if (book.isPdf) "第 ${bookmark.pageIndex + 1} 页"
                else book.chapters.getOrNull(bookmark.chapterIndex)?.title?.ifBlank { "第 ${bookmark.chapterIndex + 1} 章" }
                    ?: "第 ${bookmark.chapterIndex + 1} 章",
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                buildString {
                    if (!book.isPdf && bookmark.scrollRatio > 0.01f) {
                        append("${(bookmark.scrollRatio * 100).roundToInt()}% · ")
                    }
                    append(
                        SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
                            .format(Date(bookmark.createdAt))
                    )
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onDelete) {
            Icon(
                Icons.Filled.Delete,
                contentDescription = "删除书签",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

@Composable
private fun TocRow(title: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 13.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(6.dp)
                .then(
                    if (selected) Modifier.background(MaterialTheme.colorScheme.primary, CircleShape)
                    else Modifier
                )
        )
        Spacer(Modifier.width(11.dp))
        Text(
            title,
            style = MaterialTheme.typography.bodyMedium,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            fontFamily = if (selected) FontFamily.Serif else FontFamily.Default,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
fun ReaderSearchSheet(
    palette: ReaderPalette,
    onDismiss: () -> Unit,
    onSearch: suspend (String) -> List<SearchHit>,
    onSelect: (SearchHit) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<SearchHit>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var searched by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(query) {
        if (query.isBlank()) {
            results = emptyList()
            searching = false
            return@LaunchedEffect
        }
        delay(260)
        searching = true
        results = onSearch(query)
        searched = query
        searching = false
    }
    LaunchedEffect(Unit) {
        delay(220)
        focusRequester.requestFocus()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.surface,
    ) {
        MoYueTheme(themeMode = if (palette.isDark) ThemeMode.DARK else ThemeMode.LIGHT) {
            Column(
                Modifier
                    .fillMaxHeight(0.86f)
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "在本书中搜索",
                        style = MaterialTheme.typography.titleLarge,
                        fontFamily = FontFamily.Serif,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Clear, contentDescription = "关闭")
                    }
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                    singleLine = true,
                    shape = RoundedCornerShape(13.dp),
                    placeholder = { Text("输入正文关键字") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                )
                if (searching) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(2.dp),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Spacer(Modifier.height(8.dp))
                when {
                    query.isBlank() -> {
                        Text(
                            "输入一个词，会在这本书的正文里查找并定位到章节或页码。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 24.dp),
                        )
                    }
                    results.isEmpty() && !searching && searched.isNotBlank() -> {
                        Text(
                            "没有找到「$query」",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 24.dp),
                        )
                    }
                    else -> {
                        Text(
                            if (searching) "正在查找…" else "找到 ${results.size} 处",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                        LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                            itemsIndexed(results) { _, hit ->
                                Column(
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            keyboard?.hide()
                                            onSelect(hit)
                                        }
                                        .padding(vertical = 11.dp)
                                ) {
                                    Text(
                                        hit.chapterTitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        highlightQuery(hit.snippet, searched),
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    HorizontalDivider(
                                        modifier = Modifier.padding(top = 10.dp),
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun highlightQuery(text: String, query: String): AnnotatedString {
    if (query.isBlank()) return AnnotatedString(text)
    return buildAnnotatedString {
        var start = 0
        val lower = text.lowercase()
        val target = query.lowercase()
        while (start < text.length) {
            val index = lower.indexOf(target, start)
            if (index < 0) {
                append(text.substring(start))
                break
            }
            append(text.substring(start, index))
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = androidx.compose.ui.graphics.Color(0xFFB07A4A))) {
                append(text.substring(index, index + query.length))
            }
            start = index + query.length
        }
    }
}
