package com.moyue.reader.format

import com.moyue.reader.data.BookFormat
import java.io.File
import java.util.zip.ZipFile

class DocxImporter {
    fun import(
        tempFile: File,
        workDir: File,
        displayName: String,
        onProgress: (String) -> Unit,
    ): ImportedBook {
        onProgress("正在读取 Word 文档…")
        val writer = BookWriter(workDir)
        var title = displayName.substringBeforeLast('.').ifBlank { "未命名文档" }
        var author = "未知作者"
        var documentXml: String? = null
        var coreXml: String? = null

        ZipFile(tempFile).use { zip ->
            zip.getEntry("word/document.xml")?.let { entry ->
                zip.getInputStream(entry).use { documentXml = it.readBytes().toString(Charsets.UTF_8) }
            }
            zip.getEntry("docProps/core.xml")?.let { entry ->
                zip.getInputStream(entry).use { coreXml = it.readBytes().toString(Charsets.UTF_8) }
            }
        }
        val xml = documentXml ?: throw IllegalStateException("Word 文档缺少正文")
        coreXml?.let { raw ->
            runCatching {
                val core = HtmlTools.parseXml(raw)
                core.getElementsByTag("dc:title").firstOrNull()?.text()?.trim()?.takeIf { it.isNotBlank() }?.let { title = it }
                core.getElementsByTag("dc:creator").firstOrNull()?.text()?.trim()?.takeIf { it.isNotBlank() }?.let { author = it }
            }
        }

        val doc = HtmlTools.parseXml(xml)
        val paragraphs = doc.getElementsByTag("w:p")
        if (paragraphs.isEmpty()) throw IllegalStateException("Word 文档没有可阅读的段落")

        val groups = mutableListOf<Pair<String, String>>()
        var currentTitle = "正文"
        val buffer = StringBuilder()
        var hasContent = false

        fun flush() {
            if (buffer.isNotBlank()) groups.add(currentTitle to buffer.toString())
            buffer.setLength(0)
            hasContent = false
        }

        paragraphs.forEach { paragraph ->
            val text = paragraph.getElementsByTag("w:t").joinToString("") { it.text() }.trim()
            val style = paragraph.getElementsByTag("w:pStyle").firstOrNull()?.attr("w:val").orEmpty()
            val isHeading = style.contains("Heading", true) || style.contains("标题") ||
                style == "1" || style == "2" || style == "Title"
            if (text.isBlank()) return@forEach
            if (isHeading) {
                if (hasContent) flush()
                currentTitle = text.take(80)
                buffer.append("<h2>").append(HtmlTools.escapeHtml(text)).append("</h2>")
                hasContent = true
            } else {
                buffer.append("<p>").append(HtmlTools.escapeHtml(text)).append("</p>")
                hasContent = true
            }
        }
        flush()
        if (groups.isEmpty()) throw IllegalStateException("Word 文档没有可阅读的文字")

        groups.forEachIndexed { index, (chapterTitle, html) ->
            onProgress("正在排版第 ${index + 1}/${groups.size} 节…")
            writer.addChapter(chapterTitle, html)
        }

        return ImportedBook(
            title = title.take(200),
            author = author.take(120),
            format = BookFormat.DOCX,
            dir = workDir,
            cover = null,
            chapters = writer.chapters,
            toc = writer.toc,
            fileSize = tempFile.length(),
        )
    }
}
