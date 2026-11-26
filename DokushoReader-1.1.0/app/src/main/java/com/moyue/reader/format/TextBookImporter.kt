package com.moyue.reader.format

import com.moyue.reader.data.BookFormat
import com.moyue.reader.data.TocItem
import java.io.File

class TextBookImporter {

    fun import(
        tempFile: File,
        workDir: File,
        displayName: String,
        format: BookFormat,
        onProgress: (String) -> Unit,
    ): ImportedBook {
        val writer = BookWriter(workDir)
        val baseTitle = displayName.substringBeforeLast('.').ifBlank { "未命名" }
        val rawText = TextDecoding.decode(tempFile.readBytes())

        when (format) {
            BookFormat.TXT -> {
                onProgress("正在识别章节…")
                val parts = splitTextChapters(rawText)
                parts.forEachIndexed { index, part ->
                    onProgress("正在排版第 ${index + 1}/${parts.size} 章…")
                    writer.addChapter(part.title, HtmlTools.textToHtml(part.text))
                }
            }

            BookFormat.HTML -> {
                onProgress("正在解析 HTML…")
                val doc = HtmlTools.parseHtml(rawText)
                doc.select("img").remove()
                val parts = HtmlTools.splitIntoChapters(doc)
                parts.forEachIndexed { index, (title, html) ->
                    onProgress("正在排版第 ${index + 1}/${parts.size} 章…")
                    writer.addChapter(title, html)
                }
            }

            BookFormat.MARKDOWN -> {
                onProgress("正在转换 Markdown…")
                val html = Markdown.render(rawText)
                val doc = HtmlTools.parseHtml("<html><head><title>${HtmlTools.escapeHtml(baseTitle)}</title></head><body>$html</body></html>")
                val parts = HtmlTools.splitIntoChapters(doc)
                parts.forEachIndexed { index, (title, body) ->
                    onProgress("正在排版第 ${index + 1}/${parts.size} 章…")
                    writer.addChapter(title, body)
                }
            }

            else -> throw IllegalArgumentException("不支持的文本格式")
        }

        if (writer.chapters.isEmpty()) throw IllegalStateException("文件中没有可阅读的文本")
        val toc = writer.toc.ifEmpty {
            writer.chapters.mapIndexed { index, chapter -> TocItem(chapter.title, index) }
        }

        return ImportedBook(
            title = baseTitle.take(200),
            author = "未知作者",
            format = format,
            dir = workDir,
            cover = null,
            chapters = writer.chapters,
            toc = toc,
            fileSize = tempFile.length(),
        )
    }

    data class TextPart(val title: String, val text: String)

    fun splitTextChapters(text: String): List<TextPart> {
        val normalized = text.replace("\r\n", "\n").replace('\r', '\n').trim()
        if (normalized.isBlank()) return emptyList()
        val headingRegex = Regex(
            "(?m)^[ \\t]*(第[0-9一二三四五六七八九十百千万零两〇]{1,12}[章节回卷部篇集][^\\n]{0,36}|" +
                "Chapter\\s+[0-9IVXLC]+[^\\n]{0,60}|CHAPTER\\s+[0-9IVXLC]+[^\\n]{0,60})[ \\t]*$",
            RegexOption.IGNORE_CASE
        )
        val matches = headingRegex.findAll(normalized).toList()
        if (matches.size >= 2) {
            val result = mutableListOf<TextPart>()
            val prefaceEnd = matches.first().range.first
            if (prefaceEnd > 0) {
                val preface = normalized.substring(0, prefaceEnd).trim()
                if (preface.isNotBlank()) result.add(TextPart("前言", preface))
            }
            matches.forEachIndexed { index, match ->
                val start = match.range.first
                val end = if (index + 1 < matches.size) matches[index + 1].range.first else normalized.length
                val chunk = normalized.substring(start, end).trim()
                if (chunk.isBlank()) return@forEachIndexed
                val title = match.value.trim().lineSequence().firstOrNull().orEmpty().take(60)
                result.add(TextPart(title.ifBlank { "第 ${index + 1} 章" }, chunk))
            }
            if (result.isNotEmpty()) return result
        }

        if (normalized.length <= 36000) return listOf(TextPart("正文", normalized))

        val result = mutableListOf<TextPart>()
        var start = 0
        while (start < normalized.length) {
            var end = minOf(start + 30000, normalized.length)
            if (end < normalized.length) {
                val newline = normalized.lastIndexOf('\n', end)
                if (newline > start + 15000) end = newline
            }
            val chunk = normalized.substring(start, end).trim()
            if (chunk.isNotBlank()) result.add(TextPart("第 ${result.size + 1} 部分", chunk))
            start = end
        }
        return result
    }
}

object Markdown {
    fun render(markdown: String): String {
        val lines = markdown.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val out = StringBuilder()
        var inCode = false
        var inList = false
        var paragraph = StringBuilder()

        fun flushParagraph() {
            if (paragraph.isNotBlank()) {
                out.append("<p>").append(inline(paragraph.toString().trim())).append("</p>")
                paragraph = StringBuilder()
            }
        }

        fun closeList() {
            if (inList) {
                out.append("</ul>")
                inList = false
            }
        }

        lines.forEach { line ->
            val trimmed = line.trim()
            if (trimmed.startsWith("```")) {
                flushParagraph(); closeList()
                if (inCode) {
                    out.append("</code></pre>")
                } else {
                    out.append("<pre><code>")
                }
                inCode = !inCode
                return@forEach
            }
            if (inCode) {
                out.append(HtmlTools.escapeHtml(line)).append('\n')
                return@forEach
            }
            when {
                trimmed.isBlank() -> {
                    flushParagraph(); closeList()
                }
                trimmed.startsWith("#") -> {
                    flushParagraph(); closeList()
                    val level = trimmed.takeWhile { it == '#' }.length.coerceIn(1, 6)
                    val content = trimmed.drop(level).trim()
                    out.append("<h$level>").append(inline(content)).append("</h$level>")
                }
                trimmed.startsWith(">") -> {
                    flushParagraph(); closeList()
                    out.append("<blockquote>").append(inline(trimmed.trimStart('>', ' '))).append("</blockquote>")
                }
                trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("+ ") -> {
                    flushParagraph()
                    if (!inList) {
                        out.append("<ul>")
                        inList = true
                    }
                    out.append("<li>").append(inline(trimmed.drop(2))).append("</li>")
                }
                trimmed.matches(Regex("^\\d+[.)]\\s+.*")) -> {
                    flushParagraph()
                    if (!inList) {
                        out.append("<ul>")
                        inList = true
                    }
                    out.append("<li>").append(inline(trimmed.substringAfter(' '))).append("</li>")
                }
                else -> {
                    closeList()
                    if (paragraph.isNotEmpty()) paragraph.append(' ')
                    paragraph.append(trimmed)
                }
            }
        }
        flushParagraph(); closeList()
        if (inCode) out.append("</code></pre>")
        return out.toString()
    }

    private fun inline(text: String): String {
        var value = HtmlTools.escapeHtml(text)
        value = value.replace(Regex("!\\[([^]]*)]\\([^)]*\\)"), "$1")
        value = value.replace(Regex("\\[([^]]+)]\\(([^)]+)\\)"), "$1")
        value = value.replace(Regex("`([^`]+)`"), "<code>$1</code>")
        value = value.replace(Regex("\\*\\*([^*]+)\\*\\*"), "<strong>$1</strong>")
        value = value.replace(Regex("__([^_]+)__"), "<strong>$1</strong>")
        value = value.replace(Regex("(?<!\\*)\\*([^*]+)\\*(?!\\*)"), "<em>$1</em>")
        value = value.replace(Regex("(?<!_)_([^_]+)_(?!_)"), "<em>$1</em>")
        value = value.replace("  \n", "<br/>")
        return value
    }
}
