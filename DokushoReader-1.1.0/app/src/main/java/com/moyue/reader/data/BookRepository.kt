package com.moyue.reader.data

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import com.moyue.reader.format.BookWriter
import com.moyue.reader.format.ComicImporter
import com.moyue.reader.format.DocxImporter
import com.moyue.reader.format.EpubImporter
import com.moyue.reader.format.Fb2Importer
import com.moyue.reader.format.ImportedBook
import com.moyue.reader.format.MobiImporter
import com.moyue.reader.format.PdfImporter
import com.moyue.reader.format.TextBookImporter
import com.moyue.reader.util.FileUtils
import java.io.File
import java.util.zip.ZipFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class BookRepository(private val context: Context) {
    private val database = ReaderDatabase(context)
    val settingsStore = SettingsStore(context)
    private val booksDir = File(context.filesDir, "books").apply { mkdirs() }
    private val importDir = File(context.cacheDir, "imports").apply { mkdirs() }

    suspend fun loadBooks(): List<Book> = withContext(Dispatchers.IO) {
        database.all().filter { File(it.dirPath).isDirectory }
    }

    suspend fun findBook(id: Long): Book? = withContext(Dispatchers.IO) { database.find(id) }

    suspend fun importBook(
        uri: Uri,
        displayName: String,
        onProgress: (String) -> Unit,
    ): Book = withContext(Dispatchers.IO) {
        val safeName = displayName.ifBlank { "未命名" }
        val temp = File(importDir, "source_${System.currentTimeMillis()}")
        val workDir = FileUtils.newWorkDir(booksDir)
        try {
            onProgress("正在复制文件…")
            val copied = FileUtils.copyUriToFile(context, uri, temp)
            if (copied <= 0L) throw IllegalStateException("文件为空")
            val format = detectFormat(temp, safeName, context.contentResolver.getType(uri))
                ?: throw IllegalStateException("暂不支持这个文件格式")
            onProgress("正在识别《${safeName.substringBeforeLast('.')}》…")

            val imported: ImportedBook = when (format) {
                BookFormat.EPUB -> EpubImporter().import(temp, workDir, safeName, onProgress)
                BookFormat.PDF -> PdfImporter(context).import(temp, workDir, safeName, onProgress)
                BookFormat.TXT, BookFormat.HTML, BookFormat.MARKDOWN ->
                    TextBookImporter().import(temp, workDir, safeName, format, onProgress)
                BookFormat.DOCX -> DocxImporter().import(temp, workDir, safeName, onProgress)
                BookFormat.FB2 -> Fb2Importer().import(temp, workDir, safeName, onProgress)
                BookFormat.MOBI, BookFormat.AZW3 ->
                    MobiImporter().import(temp, workDir, safeName, format, onProgress)
                BookFormat.CBZ, BookFormat.CBR ->
                    ComicImporter().import(temp, workDir, safeName, format, onProgress)
                else -> throw IllegalStateException("暂不支持这个文件格式")
            }

            val book = Book(
                title = imported.title.ifBlank { safeName.substringBeforeLast('.') },
                author = imported.author,
                format = imported.format,
                dirPath = imported.dir.absolutePath,
                coverPath = imported.cover?.absolutePath,
                chapters = imported.chapters,
                toc = imported.toc.ifEmpty {
                    imported.chapters.mapIndexed { index, chapter -> TocItem(chapter.title, index) }
                },
                pageCount = imported.pageCount,
                fileSize = imported.fileSize,
                addedAt = System.currentTimeMillis(),
                description = imported.description,
            )
            val id = database.insert(book)
            if (id <= 0) throw IllegalStateException("无法写入书库")
            book.copy(id = id)
        } catch (t: Throwable) {
            FileUtils.deleteRecursively(workDir)
            throw t
        } finally {
            if (temp.exists()) temp.delete()
        }
    }

    suspend fun deleteBook(book: Book) = withContext(Dispatchers.IO) {
        database.delete(book.id)
        FileUtils.deleteRecursively(File(book.dirPath))
    }

    suspend fun setFavorite(book: Book, favorite: Boolean) = withContext(Dispatchers.IO) {
        database.setFavorite(book.id, favorite)
    }

    suspend fun addBookmark(
        book: Book,
        chapterIndex: Int,
        scrollRatio: Float,
        pageIndex: Int,
    ): Bookmark = withContext(Dispatchers.IO) {
        val bookmark = Bookmark(
            bookId = book.id,
            chapterIndex = chapterIndex,
            scrollRatio = scrollRatio.coerceIn(0f, 1f),
            pageIndex = pageIndex,
        )
        val id = database.insertBookmark(bookmark)
        if (id <= 0) throw IllegalStateException("无法保存书签")
        bookmark.copy(id = id)
    }

    suspend fun bookmarks(bookId: Long): List<Bookmark> = withContext(Dispatchers.IO) {
        database.bookmarks(bookId)
    }

    suspend fun deleteBookmark(bookmark: Bookmark) = withContext(Dispatchers.IO) {
        database.deleteBookmark(bookmark.id)
    }

    suspend fun saveProgress(book: Book, chapter: Int, ratio: Float) = withContext(Dispatchers.IO) {
        val safeChapter = if (book.isPdf) {
            chapter.coerceIn(0, (book.pageCount - 1).coerceAtLeast(0))
        } else {
            chapter.coerceIn(0, (book.chapters.size - 1).coerceAtLeast(0))
        }
        val progress = if (book.isPdf) {
            if (book.pageCount <= 0) 0f else (safeChapter + 1f) / book.pageCount
        } else {
            if (book.chapters.isEmpty()) 0f else (safeChapter + ratio.coerceIn(0f, 1f)) / book.chapters.size
        }
        database.updateProgress(book.id, safeChapter, ratio.coerceIn(0f, 1f), progress, System.currentTimeMillis())
    }

    suspend fun searchAll(books: List<Book>, rawQuery: String): List<SearchHit> = withContext(Dispatchers.IO) {
        val query = rawQuery.trim()
        if (query.isBlank()) return@withContext emptyList()
        val lower = query.lowercase()
        val hits = mutableListOf<SearchHit>()

        books.forEach { book ->
            if (book.title.lowercase().contains(lower) || book.author.lowercase().contains(lower)) {
                hits.add(
                    SearchHit(
                        book = book,
                        chapterIndex = book.chapterIndex,
                        chapterTitle = "书籍信息",
                        snippet = "${book.title} · ${book.displayAuthor}",
                        metadataOnly = true,
                    )
                )
            }
        }

        for (book in books) {
            if (hits.size >= MAX_RESULTS) break
            val count = if (book.isPdf) book.pageCount else book.chapters.size
            for (index in 0 until count) {
                if (hits.size >= MAX_RESULTS) break
                val text = readSearchText(book, index)
                if (text.isBlank()) continue
                val match = text.lowercase().indexOf(lower)
                if (match < 0) continue
                val title = if (book.isPdf) "第 ${index + 1} 页" else book.chapters.getOrNull(index)?.title.orEmpty()
                hits.add(
                    SearchHit(
                        book = book,
                        chapterIndex = index,
                        chapterTitle = title.ifBlank { "第 ${index + 1} 节" },
                        snippet = snippet(text, match, query.length),
                    )
                )
            }
        }
        hits.take(MAX_RESULTS)
    }

    suspend fun searchInBook(book: Book, rawQuery: String): List<SearchHit> = withContext(Dispatchers.IO) {
        val query = rawQuery.trim()
        if (query.isBlank()) return@withContext emptyList()
        val lower = query.lowercase()
        val result = mutableListOf<SearchHit>()
        val count = if (book.isPdf) book.pageCount else book.chapters.size
        for (index in 0 until count) {
            if (result.size >= MAX_RESULTS) break
            val text = readSearchText(book, index)
            if (text.isBlank()) continue
            var from = 0
            var perChapter = 0
            while (perChapter < 3 && result.size < MAX_RESULTS) {
                val match = text.lowercase().indexOf(lower, from)
                if (match < 0) break
                val title = if (book.isPdf) "第 ${index + 1} 页" else book.chapters.getOrNull(index)?.title.orEmpty()
                result.add(
                    SearchHit(
                        book = book,
                        chapterIndex = index,
                        chapterTitle = title.ifBlank { "第 ${index + 1} 节" },
                        snippet = snippet(text, match, query.length),
                    )
                )
                from = match + query.length.coerceAtLeast(1)
                perChapter++
            }
        }
        result
    }

    suspend fun importFont(uri: Uri, displayName: String): ImportedFont = withContext(Dispatchers.IO) {
        val extension = displayName.substringAfterLast('.', "").lowercase()
        if (extension !in setOf("ttf", "otf", "ttc", "woff", "woff2")) {
            throw IllegalArgumentException("请选择 TTF、OTF、TTC 或 WOFF 字体文件")
        }
        val base = FileUtils.safeFileName(displayName.substringBeforeLast('.'))
        val dest = FileUtils.uniqueFile(settingsStore.fontsDir, base, extension)
        FileUtils.copyUriToFile(context, uri, dest)
        try {
            Typeface.createFromFile(dest)
        } catch (t: Throwable) {
            dest.delete()
            throw IllegalArgumentException("这个字体文件无法读取：${t.message ?: "格式不兼容"}")
        }
        ImportedFont(
            fileName = dest.name,
            displayName = dest.nameWithoutExtension.replace('_', ' '),
            path = dest.absolutePath,
        )
    }

    suspend fun deleteFont(fileName: String) = withContext(Dispatchers.IO) {
        settingsStore.deleteFont(fileName)
    }

    suspend fun storageBytes(): Long = withContext(Dispatchers.IO) { settingsStore.storageBytes() }

    private fun readSearchText(book: Book, index: Int): String {
        val name = if (book.isPdf) String.format("%05d.txt", index) else String.format("%04d.txt", index)
        val file = File(book.dir, "text/$name")
        if (!file.isFile) return ""
        return runCatching { file.readText(Charsets.UTF_8) }.getOrDefault("")
    }

    private fun snippet(text: String, index: Int, queryLength: Int): String {
        val start = (index - 48).coerceAtLeast(0)
        val end = (index + queryLength + 64).coerceAtMost(text.length)
        val body = text.substring(start, end).replace(Regex("\\s+"), " ").trim()
        return buildString {
            if (start > 0) append("…")
            append(body)
            if (end < text.length) append("…")
        }
    }

    private fun detectFormat(file: File, displayName: String, mime: String?): BookFormat? {
        BookFormat.fromFileName(displayName)?.let { return it }
        BookFormat.fromFileName(file.name)?.let { return it }
        val mimeLower = mime.orEmpty().lowercase()
        when {
            "epub" in mimeLower -> return BookFormat.EPUB
            "pdf" in mimeLower -> return BookFormat.PDF
            "mobipocket" in mimeLower || "amazon.ebook" in mimeLower -> return BookFormat.MOBI
            "fictionbook" in mimeLower -> return BookFormat.FB2
            "wordprocessingml" in mimeLower -> return BookFormat.DOCX
            "comicbook+zip" in mimeLower || "x-cbz" in mimeLower -> return BookFormat.CBZ
            "comicbook-rar" in mimeLower || "x-cbr" in mimeLower -> return BookFormat.CBR
            mimeLower.startsWith("text/plain") -> return BookFormat.TXT
            mimeLower.startsWith("text/html") -> return BookFormat.HTML
        }
        val head = ByteArray(minOf(file.length(), 8192).toInt())
        runCatching { file.inputStream().use { it.read(head) } }
        if (head.size >= 4 && String(head, 0, 4, Charsets.ISO_8859_1) == "%PDF") return BookFormat.PDF
        if (head.size >= 2 && head[0] == 'P'.code.toByte() && head[1] == 'K'.code.toByte()) {
            return runCatching {
                ZipFile(file).use { zip ->
                    val mimeEntry = zip.getEntry("mimetype")
                    if (mimeEntry != null) {
                        val value = zip.getInputStream(mimeEntry).use { it.readBytes().toString(Charsets.UTF_8) }
                        if (value.contains("epub", true)) return BookFormat.EPUB
                    }
                    if (zip.getEntry("word/document.xml") != null) return BookFormat.DOCX
                    val hasImage = zip.entries().asSequence().any { entry ->
                        !entry.isDirectory && entry.name.substringAfterLast('.', "").lowercase() in
                            setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")
                    }
                    if (hasImage) return BookFormat.CBZ
                    null
                }
            }.getOrNull()
        }
        val prefix = String(head, Charsets.ISO_8859_1)
        if (prefix.startsWith("Rar!")) return BookFormat.CBR
        if (prefix.contains("BOOKMOBI") || prefix.contains("TEXtREAd")) return BookFormat.MOBI
        if (prefix.contains("<FictionBook", true)) return BookFormat.FB2
        if (prefix.contains("<html", true)) return BookFormat.HTML
        return null
    }

    companion object {
        private const val MAX_RESULTS = 80
    }
}
