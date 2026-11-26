package com.moyue.reader.format

import com.moyue.reader.data.BookFormat
import com.moyue.reader.util.FileUtils
import java.io.File
import java.util.Base64
import org.jsoup.nodes.Element

class Fb2Importer {
    fun import(
        tempFile: File,
        workDir: File,
        displayName: String,
        onProgress: (String) -> Unit,
    ): ImportedBook {
        onProgress("正在解析 FB2…")
        val writer = BookWriter(workDir)
        val imagesDir = File(writer.contentDir, "images").apply { mkdirs() }
        val raw = TextDecoding.decode(tempFile.readBytes())
        val doc = HtmlTools.parseXml(raw)
        val title = doc.getElementsByTag("book-title").firstOrNull()?.text()?.trim()
            ?.takeIf { it.isNotBlank() } ?: displayName.substringBeforeLast('.')
        val author = buildString {
            val first = doc.getElementsByTag("first-name").firstOrNull()?.text().orEmpty()
            val last = doc.getElementsByTag("last-name").firstOrNull()?.text().orEmpty()
            append(listOf(first, last).filter { it.isNotBlank() }.joinToString(" "))
        }.ifBlank { "未知作者" }

        val imageMap = mutableMapOf<String, String>()
        doc.getElementsByTag("binary").forEach { binary ->
            val id = binary.attr("id")
            if (id.isBlank()) return@forEach
            val contentType = binary.attr("content-type").ifBlank { "image/jpeg" }
            val extension = when {
                contentType.contains("png", true) -> "png"
                contentType.contains("gif", true) -> "gif"
                contentType.contains("webp", true) -> "webp"
                contentType.contains("svg", true) -> "svg"
                else -> "jpg"
            }
            runCatching {
                val decoded = Base64.getMimeDecoder().decode(binary.text())
                if (decoded.size < 32 || decoded.size > 15 * 1024 * 1024) return@runCatching
                val file = File(imagesDir, FileUtils.safeFileName(id) + "." + extension)
                file.writeBytes(decoded)
                imageMap[id] = "images/${file.name}"
            }
        }
        doc.getElementsByTag("binary").remove()

        doc.getElementsByTag("image").forEach { image ->
            val hrefAttr = image.attributes().asList().firstOrNull { it.key.endsWith("href", true) }?.value
                ?: image.attr("href")
            val id = hrefAttr.removePrefix("#")
            val mapped = imageMap[id]
            if (mapped != null) {
                image.attr("src", mapped)
            } else {
                image.remove()
            }
        }

        val cover = runCatching {
            val image = doc.getElementsByTag("coverpage").firstOrNull()
                ?.getElementsByTag("image")?.firstOrNull() ?: return@runCatching null
            val src = image.attr("src")
            if (src.isBlank()) return@runCatching null
            val source = File(writer.contentDir, src)
            if (!source.isFile) return@runCatching null
            source.copyTo(File(workDir, "cover.${source.extension}"), overwrite = true)
        }.getOrNull()

        val bodies = doc.getElementsByTag("body")
        val mainBody = bodies.firstOrNull { !it.attr("name").contains("notes", true) } ?: bodies.firstOrNull()
            ?: throw IllegalStateException("FB2 没有正文")
        val sections = mainBody.children().filter { it.tagName().equals("section", true) }
        val parts: List<Pair<String, String>> = if (sections.isNotEmpty()) {
            sections.mapIndexed { index, section ->
                val heading = section.children().firstOrNull { it.tagName().equals("title", true) }
                    ?.text()?.trim().orEmpty().ifBlank { "第 ${index + 1} 节" }
                heading to section.outerHtml()
            }
        } else {
            listOf((doc.getElementsByTag("book-title").firstOrNull()?.text() ?: "正文") to mainBody.html())
        }

        parts.forEachIndexed { index, (chapterTitle, html) ->
            onProgress("正在排版第 ${index + 1}/${parts.size} 节…")
            writer.addChapter(chapterTitle, html)
        }
        if (writer.chapters.isEmpty()) throw IllegalStateException("FB2 没有可阅读的内容")

        return ImportedBook(
            title = title.take(200),
            author = author.take(120),
            format = BookFormat.FB2,
            dir = workDir,
            cover = cover,
            chapters = writer.chapters,
            toc = writer.toc,
            fileSize = tempFile.length(),
        )
    }
}
