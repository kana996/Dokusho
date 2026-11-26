package com.moyue.reader.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class ReaderDatabase(context: Context) : SQLiteOpenHelper(context, "moyue.db", null, 2) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE books (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                author TEXT NOT NULL DEFAULT '',
                format TEXT NOT NULL,
                dir_path TEXT NOT NULL,
                cover_path TEXT,
                chapters_json TEXT NOT NULL DEFAULT '[]',
                toc_json TEXT NOT NULL DEFAULT '[]',
                page_count INTEGER NOT NULL DEFAULT 0,
                file_size INTEGER NOT NULL DEFAULT 0,
                added_at INTEGER NOT NULL,
                last_opened_at INTEGER NOT NULL DEFAULT 0,
                progress REAL NOT NULL DEFAULT 0,
                chapter_index INTEGER NOT NULL DEFAULT 0,
                scroll_ratio REAL NOT NULL DEFAULT 0,
                favorite INTEGER NOT NULL DEFAULT 0,
                description TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_books_last_opened ON books(last_opened_at DESC)")
        createBookmarksTable(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) createBookmarksTable(db)
    }

    private fun createBookmarksTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS bookmarks (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                book_id INTEGER NOT NULL,
                chapter_index INTEGER NOT NULL DEFAULT -1,
                scroll_ratio REAL NOT NULL DEFAULT 0,
                page_index INTEGER NOT NULL DEFAULT -1,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_bookmarks_book ON bookmarks(book_id, created_at DESC)")
    }

    fun insert(book: Book): Long {
        val values = ContentValues().apply {
            put("title", book.title)
            put("author", book.author)
            put("format", book.format.name)
            put("dir_path", book.dirPath)
            put("cover_path", book.coverPath)
            put("chapters_json", JsonCodec.chaptersToJson(book.chapters))
            put("toc_json", JsonCodec.tocToJson(book.toc))
            put("page_count", book.pageCount)
            put("file_size", book.fileSize)
            put("added_at", book.addedAt)
            put("last_opened_at", book.lastOpenedAt)
            put("progress", book.progress)
            put("chapter_index", book.chapterIndex)
            put("scroll_ratio", book.scrollRatio)
            put("favorite", if (book.favorite) 1 else 0)
            put("description", book.description)
        }
        return writableDatabase.insert("books", null, values)
    }

    fun update(book: Book) {
        val values = ContentValues().apply {
            put("title", book.title)
            put("author", book.author)
            put("cover_path", book.coverPath)
            put("chapters_json", JsonCodec.chaptersToJson(book.chapters))
            put("toc_json", JsonCodec.tocToJson(book.toc))
            put("page_count", book.pageCount)
            put("last_opened_at", book.lastOpenedAt)
            put("progress", book.progress)
            put("chapter_index", book.chapterIndex)
            put("scroll_ratio", book.scrollRatio)
            put("favorite", if (book.favorite) 1 else 0)
            put("description", book.description)
        }
        writableDatabase.update("books", values, "id = ?", arrayOf(book.id.toString()))
    }

    fun updateProgress(id: Long, chapter: Int, ratio: Float, progress: Float, openedAt: Long) {
        val values = ContentValues().apply {
            put("chapter_index", chapter)
            put("scroll_ratio", ratio)
            put("progress", progress.coerceIn(0f, 1f))
            put("last_opened_at", openedAt)
        }
        writableDatabase.update("books", values, "id = ?", arrayOf(id.toString()))
    }

    fun setFavorite(id: Long, favorite: Boolean) {
        val values = ContentValues().apply { put("favorite", if (favorite) 1 else 0) }
        writableDatabase.update("books", values, "id = ?", arrayOf(id.toString()))
    }

    fun delete(id: Long) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("bookmarks", "book_id = ?", arrayOf(id.toString()))
            db.delete("books", "id = ?", arrayOf(id.toString()))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun insertBookmark(bookmark: Bookmark): Long {
        val values = ContentValues().apply {
            put("book_id", bookmark.bookId)
            put("chapter_index", bookmark.chapterIndex)
            put("scroll_ratio", bookmark.scrollRatio.coerceIn(0f, 1f))
            put("page_index", bookmark.pageIndex)
            put("created_at", bookmark.createdAt)
        }
        return writableDatabase.insert("bookmarks", null, values)
    }

    fun bookmarks(bookId: Long): List<Bookmark> {
        val result = mutableListOf<Bookmark>()
        readableDatabase.query(
            "bookmarks", null, "book_id = ?", arrayOf(bookId.toString()),
            null, null, "created_at DESC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(
                    Bookmark(
                        id = cursor.getLong(cursor.getColumnIndexOrThrow("id")),
                        bookId = cursor.getLong(cursor.getColumnIndexOrThrow("book_id")),
                        chapterIndex = cursor.getInt(cursor.getColumnIndexOrThrow("chapter_index")),
                        scrollRatio = cursor.getFloat(cursor.getColumnIndexOrThrow("scroll_ratio")),
                        pageIndex = cursor.getInt(cursor.getColumnIndexOrThrow("page_index")),
                        createdAt = cursor.getLong(cursor.getColumnIndexOrThrow("created_at")),
                    )
                )
            }
        }
        return result
    }

    fun deleteBookmark(id: Long) {
        writableDatabase.delete("bookmarks", "id = ?", arrayOf(id.toString()))
    }

    fun all(): List<Book> {
        val result = mutableListOf<Book>()
        readableDatabase.query(
            "books", null, null, null, null, null,
            "CASE WHEN last_opened_at > 0 THEN last_opened_at ELSE added_at END DESC"
        ).use { cursor ->
            while (cursor.moveToNext()) result.add(cursor.toBook())
        }
        return result
    }

    fun find(id: Long): Book? {
        readableDatabase.query("books", null, "id = ?", arrayOf(id.toString()), null, null, null).use { cursor ->
            return if (cursor.moveToFirst()) cursor.toBook() else null
        }
    }

    private fun Cursor.toBook(): Book = Book(
        id = getLong(getColumnIndexOrThrow("id")),
        title = getString(getColumnIndexOrThrow("title")),
        author = getString(getColumnIndexOrThrow("author")),
        format = BookFormat.fromName(getString(getColumnIndexOrThrow("format"))),
        dirPath = getString(getColumnIndexOrThrow("dir_path")),
        coverPath = getStringOrNull(getColumnIndexOrThrow("cover_path")),
        chapters = JsonCodec.chaptersFromJson(getStringOrNull(getColumnIndexOrThrow("chapters_json"))),
        toc = JsonCodec.tocFromJson(getStringOrNull(getColumnIndexOrThrow("toc_json"))),
        pageCount = getInt(getColumnIndexOrThrow("page_count")),
        fileSize = getLong(getColumnIndexOrThrow("file_size")),
        addedAt = getLong(getColumnIndexOrThrow("added_at")),
        lastOpenedAt = getLong(getColumnIndexOrThrow("last_opened_at")),
        progress = getFloat(getColumnIndexOrThrow("progress")),
        chapterIndex = getInt(getColumnIndexOrThrow("chapter_index")),
        scrollRatio = getFloat(getColumnIndexOrThrow("scroll_ratio")),
        favorite = getInt(getColumnIndexOrThrow("favorite")) == 1,
        description = getString(getColumnIndexOrThrow("description")),
    )

    private fun Cursor.getStringOrNull(index: Int): String? = if (isNull(index)) null else getString(index)
}
