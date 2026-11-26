package com.moyue.reader.ui

import android.app.Activity
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.moyue.reader.data.Book
import com.moyue.reader.data.ImportProgress
import com.moyue.reader.data.ThemeMode
import kotlinx.coroutines.delay

private enum class HomeTab(val label: String) {
    LIBRARY("书架"), SEARCH("检索"), SETTINGS("设置")
}

@Composable
fun AppRoot(viewModel: AppViewModel, incomingUri: Uri?) {
    val snackbarHostState = remember { SnackbarHostState() }
    var tabName by rememberSaveable { mutableStateOf(HomeTab.LIBRARY.name) }
    var readingId by rememberSaveable { mutableLongStateOf(-1L) }
    var startChapter by rememberSaveable { mutableIntStateOf(-1) }
    var actionBook by remember { mutableStateOf<Book?>(null) }
    var handledIncoming by rememberSaveable { mutableStateOf(false) }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        viewModel.importBooks(uris)
    }
    val fontLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importFont(uri)
    }

    LaunchedEffect(incomingUri) {
        if (incomingUri != null && !handledIncoming) {
            handledIncoming = true
            viewModel.importBooks(listOf(incomingUri))
        }
    }

    LaunchedEffect(viewModel.message?.id) {
        val msg = viewModel.message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(
            message = msg.text,
            withDismissAction = true,
            duration = if (msg.error) SnackbarDuration.Long else SnackbarDuration.Short,
        )
        viewModel.consumeMessage()
    }

    val readingBook = readingId.takeIf { it > 0 }?.let { id -> viewModel.books.firstOrNull { it.id == id } }
    LaunchedEffect(readingId) {
        if (readingId > 0) viewModel.loadBookmarks(readingId)
    }
    val appDark = when (viewModel.settings.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val readerDark = readingBook?.let { readerPalette(viewModel.settings, isSystemInDarkTheme()).isDark } ?: appDark
    SetSystemBars(dark = readerDark)

    if (readingId > 0 && readingBook == null && !viewModel.loading) {
        LaunchedEffect(readingId) {
            readingId = -1L
            startChapter = -1
        }
    }

    if (readingBook != null) {
        ReaderScreen(
            book = readingBook,
            settings = viewModel.settings,
            fonts = viewModel.fonts,
            startChapter = startChapter,
            onSettingsChange = viewModel::updateSettings,
            onImportFont = { fontLauncher.launch(arrayOf("*/*")) },
            onToggleFavorite = { viewModel.toggleFavorite(readingBook) },
            bookmarks = viewModel.bookmarks,
            onAddBookmark = { book, chapter, ratio, page -> viewModel.addBookmark(book, chapter, ratio, page) },
            onDeleteBookmark = viewModel::deleteBookmark,
            onSaveProgress = { book, chapter, ratio -> viewModel.saveProgress(book, chapter, ratio) },
            onBack = {
                readingId = -1L
                startChapter = -1
            },
            onSearch = { query -> viewModel.searchInBook(readingBook, query) },
        )
    } else if (readingId > 0) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        }
    } else {
        val tab = HomeTab.entries.firstOrNull { it.name == tabName } ?: HomeTab.LIBRARY
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp,
                ) {
                    HomeTab.entries.forEach { item ->
                        NavigationBarItem(
                            selected = tab == item,
                            onClick = { tabName = item.name },
                            icon = {
                                Icon(
                                    imageVector = when (item) {
                                        HomeTab.LIBRARY -> Icons.Filled.Home
                                        HomeTab.SEARCH -> Icons.Filled.Search
                                        HomeTab.SETTINGS -> Icons.Filled.Settings
                                    },
                                    contentDescription = item.label,
                                )
                            },
                            label = { Text(item.label) },
                        )
                    }
                }
            },
        ) { innerPadding ->
            Box(Modifier.fillMaxSize().padding(innerPadding)) {
                when (tab) {
                    HomeTab.LIBRARY -> LibraryScreen(
                        books = viewModel.books,
                        loading = viewModel.loading,
                        onOpenBook = { book ->
                            startChapter = -1
                            readingId = book.id
                        },
                        onImport = { importLauncher.launch(arrayOf("*/*")) },
                        onLongPressBook = { actionBook = it },
                        onGoSearch = { tabName = HomeTab.SEARCH.name },
                    )
                    HomeTab.SEARCH -> SearchScreen(
                        bookCount = viewModel.books.size,
                        onSearch = { query -> viewModel.searchAll(query) },
                        onOpenBook = { book, chapter ->
                            startChapter = chapter
                            readingId = book.id
                        },
                    )
                    HomeTab.SETTINGS -> SettingsScreen(
                        settings = viewModel.settings,
                        fonts = viewModel.fonts,
                        books = viewModel.books,
                        storageBytes = viewModel.storageBytes,
                        onSettingsChange = viewModel::updateSettings,
                        onImportFont = { fontLauncher.launch(arrayOf("*/*")) },
                        onDeleteFont = viewModel::deleteFont,
                    )
                }
            }
        }
    }

    viewModel.importProgress?.takeIf { it.active }?.let { progress ->
        ImportProgressDialog(progress)
    }

    actionBook?.let { book ->
        BookActionsSheet(
            book = book,
            onDismiss = { actionBook = null },
            onToggleFavorite = { viewModel.toggleFavorite(book) },
            onDelete = { viewModel.deleteBook(book) },
        )
    }
}

@Composable
private fun SetSystemBars(dark: Boolean) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
}

@Composable
private fun ImportProgressDialog(progress: ImportProgress) {
    AlertDialog(
        onDismissRequest = {},
        icon = {
            CircularProgressIndicator(
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(34.dp),
                color = MaterialTheme.colorScheme.primary,
            )
        },
        title = { Text(progress.title, style = MaterialTheme.typography.titleMedium) },
        text = {
            Column {
                Text(
                    progress.detail.ifBlank { "正在准备…" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (progress.total > 1) {
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { progress.current.toFloat() / progress.total.toFloat() },
                        modifier = Modifier.fillMaxWidth().height(3.dp),
                    )
                }
            }
        },
        confirmButton = {
            Box(Modifier.width(1.dp).height(1.dp))
        },
    )
}

@Suppress("unused")
@Composable
private fun LoadingPill(text: String) {
    Surface(shape = RoundedCornerShape(12.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text(text)
        }
    }
}
