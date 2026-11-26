package com.moyue.reader.ui

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.moyue.reader.data.Book
import com.moyue.reader.data.Bookmark
import com.moyue.reader.data.BookRepository
import com.moyue.reader.data.ImportProgress
import com.moyue.reader.data.ImportedFont
import com.moyue.reader.data.ReaderSettings
import com.moyue.reader.data.SearchHit
import com.moyue.reader.util.FileUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class UiMessage(val text: String, val error: Boolean = false, val id: Long = System.nanoTime())

class AppViewModel(application: Application) : AndroidViewModel(application) {
    val repository = BookRepository(application)
    private val settingsStore = repository.settingsStore

    var books by mutableStateOf<List<Book>>(emptyList())
        private set
    var settings by mutableStateOf(settingsStore.load())
        private set
    var fonts by mutableStateOf(settingsStore.fonts())
        private set
    var loading by mutableStateOf(true)
        private set
    var importProgress by mutableStateOf<ImportProgress?>(null)
        private set
    var message by mutableStateOf<UiMessage?>(null)
        private set
    var storageBytes by mutableStateOf(0L)
        private set
    var bookmarks by mutableStateOf<List<Bookmark>>(emptyList())
        private set

    init {
        viewModelScope.launch {
            books = repository.loadBooks()
            storageBytes = repository.storageBytes()
            loading = false
        }
    }

    fun updateSettings(transform: (ReaderSettings) -> ReaderSettings) {
        val updated = transform(settings)
        settings = updated
        settingsStore.save(updated)
    }

    fun setThemeMode(mode: com.moyue.reader.data.ThemeMode) = updateSettings { it.copy(themeMode = mode) }
    fun setBackground(background: com.moyue.reader.data.ReadingBackground) = updateSettings { it.copy(background = background) }
    fun setEyeCare(enabled: Boolean) = updateSettings { it.copy(eyeCare = enabled) }

    fun refreshFonts() {
        fonts = settingsStore.fonts()
    }

    fun importBooks(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            var success = 0
            val failures = mutableListOf<String>()
            uris.forEachIndexed { fileIndex, uri ->
                val name = withContext(Dispatchers.IO) { FileUtils.displayName(getApplication(), uri) }
                importProgress = ImportProgress(
                    active = true,
                    title = "正在导入《${name.substringBeforeLast('.')}》",
                    detail = "准备中…",
                    current = fileIndex + 1,
                    total = uris.size,
                )
                try {
                    val book = withContext(Dispatchers.IO) {
                        repository.importBook(uri, name) { detail ->
                            viewModelScope.launch(Dispatchers.Main) {
                                importProgress = importProgress?.copy(detail = detail)
                            }
                        }
                    }
                    success++
                    books = repository.loadBooks()
                    storageBytes = repository.storageBytes()
                    bookstoreNotice("已导入《${book.title}》")
                } catch (t: Throwable) {
                    failures.add(name.substringBeforeLast('.') + "：" + (t.message ?: "导入失败"))
                }
            }
            importProgress = null
            if (failures.isNotEmpty()) {
                message = UiMessage("有 ${failures.size} 个文件导入失败\n" + failures.joinToString("\n").take(400), error = true)
            } else if (success > 0) {
                message = UiMessage("成功导入 $success 本书")
            }
        }
    }

    private fun bookstoreNotice(text: String) {
        message = UiMessage(text)
    }

    fun importFont(uri: Uri) {
        viewModelScope.launch {
            val name = withContext(Dispatchers.IO) { FileUtils.displayName(getApplication(), uri) }
            try {
                val font = withContext(Dispatchers.IO) { repository.importFont(uri, name) }
                fonts = settingsStore.fonts()
                updateSettings { it.copy(fontId = "custom:${font.fileName}") }
                message = UiMessage("字体「${font.displayName}」已导入")
            } catch (t: Throwable) {
                message = UiMessage(t.message ?: "字体导入失败", error = true)
            }
        }
    }

    fun deleteFont(font: ImportedFont) {
        viewModelScope.launch {
            repository.deleteFont(font.fileName)
            fonts = settingsStore.fonts()
            if (settings.fontId == "custom:${font.fileName}") {
                updateSettings { it.copy(fontId = "serif") }
            }
            message = UiMessage("已删除字体「${font.displayName}」")
        }
    }

    fun loadBookmarks(bookId: Long) {
        bookmarks = emptyList()
        viewModelScope.launch {
            bookmarks = repository.bookmarks(bookId)
        }
    }

    fun addBookmark(book: Book, chapter: Int, ratio: Float, page: Int) {
        viewModelScope.launch {
            try {
                repository.addBookmark(book, chapter, ratio, page)
                bookmarks = repository.bookmarks(book.id)
                message = UiMessage("书签已添加")
            } catch (t: Throwable) {
                message = UiMessage(t.message ?: "书签添加失败", error = true)
            }
        }
    }

    fun deleteBookmark(bookmark: Bookmark) {
        viewModelScope.launch {
            repository.deleteBookmark(bookmark)
            bookmarks = bookmarks.filterNot { it.id == bookmark.id }
            message = UiMessage("书签已删除")
        }
    }

    fun toggleFavorite(book: Book) {
        viewModelScope.launch {
            repository.setFavorite(book, !book.favorite)
            books = books.map { if (it.id == book.id) it.copy(favorite = !book.favorite) else it }
        }
    }

    fun deleteBook(book: Book) {
        viewModelScope.launch {
            repository.deleteBook(book)
            books = books.filterNot { it.id == book.id }
            if (bookmarks.any { it.bookId == book.id }) bookmarks = emptyList()
            storageBytes = repository.storageBytes()
            message = UiMessage("已删除《${book.title}》")
        }
    }

    fun saveProgress(book: Book, chapter: Int, ratio: Float) {
        viewModelScope.launch {
            repository.saveProgress(book, chapter, ratio)
            val progress = if (book.isPdf) {
                if (book.pageCount <= 0) 0f else (chapter + 1f) / book.pageCount
            } else {
                if (book.chapters.isEmpty()) 0f else (chapter + ratio) / book.chapters.size
            }
            books = books.map {
                if (it.id == book.id) it.copy(
                    chapterIndex = chapter,
                    scrollRatio = ratio,
                    progress = progress,
                    lastOpenedAt = System.currentTimeMillis(),
                ) else it
            }
        }
    }

    fun findBook(id: Long): Book? = books.firstOrNull { it.id == id }

    suspend fun searchAll(query: String): List<SearchHit> = repository.searchAll(books, query)

    suspend fun searchInBook(book: Book, query: String): List<SearchHit> = repository.searchInBook(book, query)

    fun refreshStorage() {
        viewModelScope.launch { storageBytes = repository.storageBytes() }
    }

    fun consumeMessage() {
        message = null
    }
}
