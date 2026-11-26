package com.moyue.reader.format

import com.moyue.reader.data.Chapter
import com.moyue.reader.data.TocItem
import java.io.File

class BookWriter(val workDir: File) {
    val contentDir: File = File(workDir, "content").apply { mkdirs() }
    val textDir: File = File(workDir, "text").apply { mkdirs() }
    val chapters = mutableListOf<Chapter>()
    val toc = mutableListOf<TocItem>()

    fun addChapter(title: String, bodyHtml: String, tocTitle: String? = title): Int {
        val index = chapters.size
        val cleanTitle = title.trim().ifBlank { "第 ${index + 1} 章" }.take(100)
        val file = File(contentDir, String.format("%04d.html", index))
        val cleaned = HtmlTools.sanitizeBody(bodyHtml, "", emptyMap())
        file.writeText(wrapHtml(cleaned.html), Charsets.UTF_8)
        File(textDir, String.format("%04d.txt", index)).writeText(cleaned.text, Charsets.UTF_8)
        chapters.add(Chapter(cleanTitle, "content/${file.name}"))
        if (tocTitle != null) {
            toc.add(TocItem(tocTitle.ifBlank { cleanTitle }, index))
        }
        return index
    }

    fun addChapterWithText(title: String, bodyHtml: String, plainText: String): Int {
        val index = chapters.size
        val cleanTitle = title.trim().ifBlank { "第 ${index + 1} 章" }.take(100)
        val file = File(contentDir, String.format("%04d.html", index))
        val cleaned = HtmlTools.sanitizeBody(bodyHtml, "", emptyMap())
        file.writeText(wrapHtml(cleaned.html), Charsets.UTF_8)
        File(textDir, String.format("%04d.txt", index)).writeText(plainText, Charsets.UTF_8)
        chapters.add(Chapter(cleanTitle, "content/${file.name}"))
        toc.add(TocItem(cleanTitle, index))
        return index
    }

    fun writeSanitized(pathRelativeToContent: String, index: Int, cleaned: CleanedChapter): Chapter {
        val file = File(contentDir, pathRelativeToContent)
        file.parentFile?.mkdirs()
        file.writeText(wrapHtml(cleaned.html), Charsets.UTF_8)
        File(textDir, String.format("%04d.txt", index)).writeText(cleaned.text, Charsets.UTF_8)
        val chapter = Chapter(cleaned.title.ifBlank { "第 ${index + 1} 章" }, "content/$pathRelativeToContent")
        return chapter
    }

    fun writeWrappedHtml(pathRelativeToContent: String, html: String) {
        val file = File(contentDir, pathRelativeToContent)
        file.parentFile?.mkdirs()
        file.writeText(wrapHtml(html), Charsets.UTF_8)
    }

    fun writeText(index: Int, text: String) {
        File(textDir, String.format("%04d.txt", index)).writeText(text, Charsets.UTF_8)
    }

    fun readText(index: Int): String {
        val file = File(textDir, String.format("%04d.txt", index))
        return if (file.isFile) file.readText(Charsets.UTF_8) else ""
    }

    private fun wrapHtml(body: String): String = """
        <!DOCTYPE html>
        <html><head><meta charset="utf-8"/><title>Dokusho</title></head>
        <body>$body</body></html>
    """.trimIndent()
}
