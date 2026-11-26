package com.moyue.reader.data

import java.io.File
import kotlin.math.roundToInt

enum class BookFormat(val display: String, val extensions: Set<String>) {
    EPUB("EPUB", setOf("epub")),
    PDF("PDF", setOf("pdf")),
    TXT("TXT", setOf("txt")),
    HTML("HTML", setOf("html", "htm", "xhtml")),
    FB2("FB2", setOf("fb2")),
    DOCX("Word", setOf("docx")),
    MOBI("MOBI", setOf("mobi", "prc", "azw")),
    AZW3("AZW3", setOf("azw3")),
    MARKDOWN("Markdown", setOf("md", "markdown")),
    CBZ("CBZ", setOf("cbz")),
    CBR("CBR", setOf("cbr")),
    UNKNOWN("未知", emptySet());

    companion object {
        fun fromName(name: String?): BookFormat =
            entries.firstOrNull { it.name == name } ?: UNKNOWN

        fun fromFileName(name: String?): BookFormat? {
            val ext = name?.substringAfterLast('.', "")?.lowercase() ?: return null
            if (ext.isBlank()) return null
            return entries.firstOrNull { ext in it.extensions }
        }
    }
}

data class Chapter(
    val title: String,
    val path: String,
)

data class TocItem(
    val title: String,
    val chapterIndex: Int,
)

data class Book(
    val id: Long = 0L,
    val title: String,
    val author: String = "",
    val format: BookFormat,
    val dirPath: String,
    val coverPath: String? = null,
    val chapters: List<Chapter> = emptyList(),
    val toc: List<TocItem> = emptyList(),
    val pageCount: Int = 0,
    val fileSize: Long = 0L,
    val addedAt: Long = System.currentTimeMillis(),
    val lastOpenedAt: Long = 0L,
    val progress: Float = 0f,
    val chapterIndex: Int = 0,
    val scrollRatio: Float = 0f,
    val favorite: Boolean = false,
    val description: String = "",
) {
    val dir: File get() = File(dirPath)
    val coverFile: File? get() = coverPath?.let(::File)?.takeIf { it.exists() }
    val displayAuthor: String get() = author.ifBlank { "未知作者" }
    val progressPercent: Int get() = (progress * 100f).roundToInt().coerceIn(0, 100)
    val isPdf: Boolean get() = format == BookFormat.PDF
    val isComic: Boolean get() = format == BookFormat.CBZ || format == BookFormat.CBR
    val isPaged: Boolean get() = isPdf || isComic
    val unitCount: Int get() = if (isPdf) pageCount else chapters.size
    val canRead: Boolean get() = if (isPdf) pageCount > 0 else chapters.isNotEmpty()
}

enum class ThemeMode(val id: String, val label: String) {
    SYSTEM("system", "跟随系统"),
    LIGHT("light", "浅色"),
    DARK("dark", "深色");

    companion object {
        fun fromId(id: String?): ThemeMode = entries.firstOrNull { it.id == id } ?: SYSTEM
    }
}

enum class ReadingBackground(
    val id: String,
    val label: String,
    val lightColor: Long,
    val darkColor: Long,
) {
    SYSTEM("system", "跟随系统", 0xFFF7F2E8, 0xFF14161A),
    PAPER("paper", "纸白", 0xFFFBF8F1, 0xFF1B1D21),
    SEPIA("sepia", "米黄", 0xFFF3E7CD, 0xFF2A241B),
    GREEN("green", "豆绿", 0xFFE4EDD8, 0xFF1D241C),
    GRAY("gray", "浅灰", 0xFFECEDEA, 0xFF202220),
    NIGHT("night", "深夜", 0xFF16181C, 0xFF16181C),
    BLACK("black", "纯黑", 0xFF000000, 0xFF000000);

    companion object {
        fun fromId(id: String?): ReadingBackground = entries.firstOrNull { it.id == id } ?: SYSTEM
    }
}

data class ReaderSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val background: ReadingBackground = ReadingBackground.SYSTEM,
    val fontSize: Int = 19,
    val lineHeight: Float = 1.75f,
    val margin: Int = 20,
    val fontId: String = "serif",
    val eyeCare: Boolean = false,
    val paragraphIndent: Boolean = true,
) {
    val isCustomFont: Boolean get() = fontId.startsWith("custom:")
    val customFontFile: String? get() = if (isCustomFont) fontId.removePrefix("custom:") else null
}

data class Bookmark(
    val id: Long = 0L,
    val bookId: Long,
    val chapterIndex: Int = -1,
    val scrollRatio: Float = 0f,
    val pageIndex: Int = -1,
    val createdAt: Long = System.currentTimeMillis(),
) {
    val isPdfMark: Boolean get() = pageIndex >= 0
}

data class ImportedFont(
    val fileName: String,
    val displayName: String,
    val path: String,
)

data class SearchHit(
    val book: Book,
    val chapterIndex: Int,
    val chapterTitle: String,
    val snippet: String,
    val metadataOnly: Boolean = false,
)

data class ImportProgress(
    val active: Boolean = false,
    val title: String = "",
    val detail: String = "",
    val current: Int = 0,
    val total: Int = 0,
)

data class FontOption(
    val id: String,
    val label: String,
)
