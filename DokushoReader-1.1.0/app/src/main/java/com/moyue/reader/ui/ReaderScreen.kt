package com.moyue.reader.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.moyue.reader.R
import com.moyue.reader.data.Book
import com.moyue.reader.data.Bookmark
import com.moyue.reader.data.ImportedFont
import com.moyue.reader.data.ReaderSettings
import com.moyue.reader.data.SearchHit
import com.moyue.reader.util.TtsController
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun ReaderScreen(
    book: Book,
    settings: ReaderSettings,
    fonts: List<ImportedFont>,
    startChapter: Int,
    onSettingsChange: ((ReaderSettings) -> ReaderSettings) -> Unit,
    onImportFont: () -> Unit,
    onToggleFavorite: () -> Unit,
    bookmarks: List<Bookmark>,
    onAddBookmark: (Book, Int, Float, Int) -> Unit,
    onDeleteBookmark: (Bookmark) -> Unit,
    onSaveProgress: (Book, Int, Float) -> Unit,
    onBack: () -> Unit,
    onSearch: suspend (String) -> List<SearchHit>,
) {
    val maxIndex = if (book.isPdf) (book.pageCount - 1).coerceAtLeast(0)
    else (book.chapters.size - 1).coerceAtLeast(0)
    val initialIndex = (if (startChapter >= 0) startChapter else book.chapterIndex).coerceIn(0, maxIndex)
    var currentIndex by rememberSaveable(book.id) { mutableIntStateOf(initialIndex) }
    var pdfPage by rememberSaveable(book.id) { mutableIntStateOf(initialIndex) }
    var navigationId by remember(book.id) { mutableIntStateOf(0) }
    var scrollRatio by rememberSaveable(book.id) {
        mutableFloatStateOf(if (initialIndex == book.chapterIndex) book.scrollRatio else 0f)
    }
    val scrollRatioRef = remember(book.id) {
        floatArrayOf(if (initialIndex == book.chapterIndex) book.scrollRatio else 0f)
    }
    val lastUiUpdate = remember(book.id) { longArrayOf(0L) }
    var pinnedAnchor by rememberSaveable(book.id) { mutableStateOf<String?>(null) }
    var loadRatio by rememberSaveable(book.id) {
        mutableFloatStateOf(if (initialIndex == book.chapterIndex) book.scrollRatio else 0f)
    }
    var showSettings by remember { mutableStateOf(false) }
    var showToc by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var pdfJumpTarget by remember { mutableStateOf<Int?>(null) }
    var ttsOn by remember { mutableStateOf(false) }
    var ttsLoading by remember { mutableStateOf(false) }
    val ttsPageRef = remember(book.id) { intArrayOf(-1) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ttsController = remember { TtsController(context) }
    DisposableEffect(Unit) {
        onDispose { ttsController.shutdown() }
    }

    val systemDark = isSystemInDarkTheme()
    val palette = readerPalette(settings, systemDark)
    val css = palette.toCss(settings, settings.customFontFile, comic = book.isComic)
    val chapter = book.chapters.getOrNull(currentIndex)
    val activeIndex = if (book.isPdf) pdfPage else currentIndex
    val currentBookmark = if (book.isPdf) {
        bookmarks.firstOrNull { it.pageIndex == pdfPage }
    } else {
        bookmarks.firstOrNull {
            it.chapterIndex == currentIndex && abs(it.scrollRatio - scrollRatio) < 0.015f
        }
    }

    fun stopTts() {
        ttsOn = false
        ttsLoading = false
        ttsController.stop()
    }

    fun save() {
        val index = if (book.isPdf) pdfPage else currentIndex
        val ratio = if (book.isPdf) 0f else scrollRatioRef[0]
        onSaveProgress(book, index, ratio)
    }

    fun leave() {
        stopTts()
        save()
        onBack()
    }

    fun goToChapter(
        index: Int,
        anchor: String? = null,
        ratio: Float? = null,
        fromTts: Boolean = false,
    ) {
        if (!fromTts) stopTts()
        val safe = index.coerceIn(0, maxIndex)
        currentIndex = safe
        scrollRatioRef[0] = ratio ?: 0f
        scrollRatio = ratio ?: 0f
        loadRatio = ratio ?: 0f
        pinnedAnchor = anchor
        navigationId++
        if (book.isPdf) {
            pdfPage = safe
            pdfJumpTarget = safe
            if (fromTts) ttsPageRef[0] = safe
        }
    }

    fun speakIndex(index: Int) {
        if (!ttsOn || index !in 0..maxIndex) return
        if (book.isPdf) ttsPageRef[0] = index
        val textFile = File(
            book.dir,
            if (book.isPdf) String.format("text/%05d.txt", index)
            else String.format("text/%04d.txt", index),
        )
        ttsLoading = true
        scope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching { if (textFile.isFile) textFile.readText(Charsets.UTF_8) else "" }.getOrDefault("")
            }
            ttsLoading = false
            if (!ttsOn) return@launch
            if (text.isBlank()) {
                ttsOn = false
                Toast.makeText(context, "这里没有可朗读的文字", Toast.LENGTH_SHORT).show()
                return@launch
            }
            ttsController.speak(
                text = text,
                onDone = {
                    if (!ttsOn) return@speak
                    if (index < maxIndex) {
                        val next = index + 1
                        goToChapter(next, ratio = 0f, fromTts = true)
                        speakIndex(next)
                    } else {
                        ttsOn = false
                        Toast.makeText(context, "已经读到末尾了", Toast.LENGTH_SHORT).show()
                    }
                },
                onError = { message ->
                    ttsOn = false
                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                },
            )
        }
    }

    fun toggleTts() {
        if (book.isComic) {
            Toast.makeText(context, "漫画没有可朗读的文字", Toast.LENGTH_SHORT).show()
            return
        }
        if (ttsOn) {
            stopTts()
        } else {
            ttsOn = true
            speakIndex(activeIndex)
        }
    }

    BackHandler(enabled = !showSettings && !showToc && !showSearch) { leave() }

    val lifecycleOwner = LocalLifecycleOwner.current
    val latestIndex by rememberUpdatedState(currentIndex)
    val latestPdfPage by rememberUpdatedState(pdfPage)
    DisposableEffect(lifecycleOwner, book.id) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                onSaveProgress(
                    book,
                    if (book.isPdf) latestPdfPage else latestIndex,
                    if (book.isPdf) 0f else scrollRatioRef[0],
                )
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            onSaveProgress(
                book,
                if (book.isPdf) latestPdfPage else latestIndex,
                if (book.isPdf) 0f else scrollRatioRef[0],
            )
        }
    }

    val progress = if (book.isPdf) {
        if (book.pageCount <= 0) 0f else (pdfPage + 1f) / book.pageCount
    } else {
        if (book.chapters.isEmpty()) 0f else (currentIndex + scrollRatio) / book.chapters.size
    }
    val subtitleBase = when {
        book.isPdf -> "第 ${pdfPage + 1} / ${book.pageCount.coerceAtLeast(1)} 页"
        book.isComic -> "第 ${currentIndex + 1} / ${book.chapters.size.coerceAtLeast(1)} 页"
        else -> "第 ${currentIndex + 1} / ${book.chapters.size.coerceAtLeast(1)} 章"
    }
    val subtitle = if (ttsOn) "$subtitleBase · 朗读中" else subtitleBase

    Scaffold(
        containerColor = palette.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            book.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontFamily = FontFamily.Serif,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.secondary,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { leave() }) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "返回书架", tint = palette.text)
                    }
                },
                actions = {
                    if (!book.isComic) {
                        IconButton(onClick = { toggleTts() }) {
                            Icon(
                                painter = painterResource(
                                    if (ttsOn) R.drawable.ic_stop else R.drawable.ic_volume_up
                                ),
                                contentDescription = if (ttsOn) "停止朗读" else "朗读",
                                tint = if (ttsOn) palette.accent else palette.text,
                            )
                        }
                    }
                    IconButton(onClick = {
                        val mark = currentBookmark
                        if (mark != null) {
                            onDeleteBookmark(mark)
                            Toast.makeText(context, "书签已删除", Toast.LENGTH_SHORT).show()
                        } else {
                            if (!book.isPdf) scrollRatio = scrollRatioRef[0]
                            onAddBookmark(
                                book,
                                if (book.isPdf) -1 else currentIndex,
                                if (book.isPdf) 0f else scrollRatioRef[0],
                                if (book.isPdf) pdfPage else -1,
                            )
                            Toast.makeText(context, "书签已添加", Toast.LENGTH_SHORT).show()
                        }
                    }) {
                        Icon(
                            painter = painterResource(
                                if (currentBookmark != null) R.drawable.ic_bookmark else R.drawable.ic_bookmark_border
                            ),
                            contentDescription = if (currentBookmark != null) "删除书签" else "添加书签",
                            tint = if (currentBookmark != null) Color(0xFFC98A3A) else palette.text,
                        )
                    }
                    IconButton(onClick = onToggleFavorite) {
                        Icon(
                            if (book.favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = if (book.favorite) "取消收藏" else "收藏",
                            tint = if (book.favorite) Color(0xFFC98A3A) else palette.text,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = palette.surface.copy(alpha = 0.98f),
                    titleContentColor = palette.text,
                    navigationIconContentColor = palette.text,
                    actionIconContentColor = palette.text,
                ),
            )
        },
        bottomBar = {
            ReaderBottomBar(
                palette = palette,
                progress = progress,
                subtitle = subtitle,
                isPdf = book.isPdf,
                isPaged = book.isPaged,
                hasPrevious = activeIndex > 0,
                hasNext = activeIndex < maxIndex,
                pdfPage = pdfPage,
                pageCount = book.pageCount,
                onPrevious = {
                    if (book.isPdf) {
                        stopTts()
                        val target = (pdfPage - 1).coerceAtLeast(0)
                        pdfPage = target
                        pdfJumpTarget = target
                    } else {
                        goToChapter(currentIndex - 1)
                    }
                },
                onNext = {
                    if (book.isPdf) {
                        stopTts()
                        val target = (pdfPage + 1).coerceAtMost(maxIndex)
                        pdfPage = target
                        pdfJumpTarget = target
                    } else {
                        goToChapter(currentIndex + 1)
                    }
                },
                onToc = { showToc = true },
                onSearch = { showSearch = true },
                onSettings = { showSettings = true },
                onPdfSeekFinished = { target ->
                    stopTts()
                    pdfPage = target
                    pdfJumpTarget = target
                },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (book.isPdf) {
                PdfReaderView(
                    book = book,
                    initialPage = pdfPage,
                    palette = palette,
                    jumpToPage = pdfJumpTarget,
                    onJumpHandled = { pdfJumpTarget = null },
                    onPageChanged = { page ->
                        if (ttsOn && page != ttsPageRef[0]) stopTts()
                        pdfPage = page
                    },
                )
                if (settings.eyeCare) {
                    Box(
                        Modifier
                            .matchParentSize()
                            .background(
                                Color(0xFFFFB35C).copy(alpha = if (palette.isDark) 0.035f else 0.06f)
                            )
                    )
                }
            } else if (chapter != null) {
                WebReader(
                    book = book,
                    chapter = chapter,
                    navigationId = navigationId,
                    initialRatio = if (navigationId == 0) scrollRatio else loadRatio,
                    anchor = pinnedAnchor,
                    css = css,
                    paletteBackground = palette.background.toArgb(),
                    onChapterLink = { index, anchor -> goToChapter(index, anchor) },
                    onScrollRatio = { ratio ->
                        scrollRatioRef[0] = ratio
                        val now = System.currentTimeMillis()
                        if (now - lastUiUpdate[0] > 350 || abs(ratio - scrollRatio) > 0.08f) {
                            lastUiUpdate[0] = now
                            scrollRatio = ratio
                        }
                    },
                )
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("章节内容不可用", color = palette.text)
                }
            }
        }
    }

    if (showSettings) {
        ReaderSettingsSheet(
            settings = settings,
            fonts = fonts,
            palette = palette,
            onDismiss = { showSettings = false },
            onSettingsChange = onSettingsChange,
            onImportFont = onImportFont,
        )
    }
    if (showToc) {
        TocSheet(
            book = book,
            current = activeIndex,
            bookmarks = bookmarks,
            palette = palette,
            onDismiss = { showToc = false },
            onSelect = { goToChapter(it) },
            onSelectBookmark = { mark ->
                if (book.isPdf) {
                    goToChapter(mark.pageIndex)
                } else {
                    goToChapter(mark.chapterIndex, ratio = mark.scrollRatio)
                }
            },
            onDeleteBookmark = onDeleteBookmark,
        )
    }
    if (showSearch) {
        ReaderSearchSheet(
            palette = palette,
            onDismiss = { showSearch = false },
            onSearch = onSearch,
            onSelect = { hit ->
                goToChapter(hit.chapterIndex)
                showSearch = false
            },
        )
    }
}

@Composable
private fun ReaderBottomBar(
    palette: ReaderPalette,
    progress: Float,
    subtitle: String,
    isPdf: Boolean,
    isPaged: Boolean,
    hasPrevious: Boolean,
    hasNext: Boolean,
    pdfPage: Int,
    pageCount: Int,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToc: () -> Unit,
    onSearch: () -> Unit,
    onSettings: () -> Unit,
    onPdfSeekFinished: (Int) -> Unit,
) {
    var sliderValue by remember(pdfPage) { mutableFloatStateOf(pdfPage.toFloat()) }
    Surface(
        color = palette.surface.copy(alpha = 0.98f),
        shadowElevation = 12.dp,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 2.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = palette.secondary)
                Spacer(Modifier.weight(1f))
                Text(
                    "${(progress * 100).roundToInt().coerceIn(0, 100)}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.accent,
                )
            }
            Spacer(Modifier.height(5.dp))
            if (isPdf && pageCount > 1) {
                Slider(
                    value = sliderValue.coerceIn(0f, (pageCount - 1).toFloat()),
                    onValueChange = { sliderValue = it },
                    onValueChangeFinished = { onPdfSeekFinished(sliderValue.roundToInt()) },
                    valueRange = 0f..(pageCount - 1).toFloat(),
                    colors = androidx.compose.material3.SliderDefaults.colors(
                        thumbColor = palette.accent,
                        activeTrackColor = palette.accent,
                        inactiveTrackColor = palette.text.copy(alpha = 0.15f),
                    ),
                    modifier = Modifier.fillMaxWidth().height(24.dp),
                )
            } else {
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    color = palette.accent,
                    trackColor = palette.text.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth().height(2.dp),
                    drawStopIndicator = {},
                )
            }
            Spacer(Modifier.height(2.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ReaderBarAction(
                    icon = { Icon(Icons.Filled.KeyboardArrowLeft, contentDescription = "上一章", tint = if (hasPrevious) palette.text else palette.text.copy(alpha = 0.25f)) },
                    label = if (isPaged) "上一页" else "上一章",
                    labelColor = palette.secondary,
                    enabled = hasPrevious,
                    onClick = onPrevious,
                )
                ReaderBarAction(
                    icon = { Icon(Icons.Filled.List, contentDescription = "目录", tint = palette.text) },
                    label = "目录",
                    labelColor = palette.secondary,
                    onClick = onToc,
                )
                ReaderBarAction(
                    icon = { Icon(Icons.Filled.Search, contentDescription = "搜索", tint = palette.text) },
                    label = "搜索",
                    labelColor = palette.secondary,
                    onClick = onSearch,
                )
                ReaderBarAction(
                    icon = {
                        Text(
                            "Aa",
                            color = palette.text,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = FontFamily.Serif,
                        )
                    },
                    label = "排版",
                    labelColor = palette.secondary,
                    onClick = onSettings,
                )
                ReaderBarAction(
                    icon = { Icon(Icons.Filled.KeyboardArrowRight, contentDescription = "下一章", tint = if (hasNext) palette.text else palette.text.copy(alpha = 0.25f)) },
                    label = if (isPaged) "下一页" else "下一章",
                    labelColor = palette.secondary,
                    enabled = hasNext,
                    onClick = onNext,
                )
            }
        }
    }
}

@Composable
private fun ReaderBarAction(
    icon: @Composable () -> Unit,
    label: String,
    labelColor: Color,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(60.dp),
    ) {
        IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(38.dp)) {
            icon()
        }
        Text(
            label,
            fontSize = 10.sp,
            color = labelColor,
        )
    }
}
