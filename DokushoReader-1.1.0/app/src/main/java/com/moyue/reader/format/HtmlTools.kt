package com.moyue.reader.format

import com.moyue.reader.util.FileUtils
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser

data class CleanedChapter(
    val title: String,
    val html: String,
    val text: String,
)

object HtmlTools {

    fun parseXml(raw: String): Document = Jsoup.parse(raw, "", Parser.xmlParser())

    fun parseHtml(raw: String): Document = Jsoup.parse(raw)

    fun sanitizeBody(
        rawHtml: String,
        chapterDir: String,
        chapterPaths: Map<String, Int>,
    ): CleanedChapter {
        val doc = Jsoup.parse(rawHtml)
        val headingTitle = doc.selectFirst("h1, h2, h3")?.text()?.trim().orEmpty()
            .ifBlank { doc.title().trim() }

        doc.select(
            "script, style, link, iframe, object, embed, form, input, button, select, textarea, " +
                "video, audio, source, track, nav, head, meta, base, noscript"
        ).remove()

        doc.allElements.forEach { element ->
            val attributes = element.attributes().asList().toList()
            attributes.forEach { attribute ->
                val key = attribute.key.lowercase()
                if (key.startsWith("on") || key == "style" || key == "class" || key == "srcset") {
                    element.removeAttr(attribute.key)
                }
            }
        }

        doc.select("a[href]").forEach { anchor ->
            rewriteAnchor(anchor, chapterDir, chapterPaths)
        }

        doc.select("img").forEach { image ->
            val src = image.attr("src").trim()
            if (src.startsWith("http://") || src.startsWith("https://")) {
                image.remove()
            } else {
                image.removeAttr("width")
                image.removeAttr("height")
                image.removeAttr("align")
            }
        }

        val body = doc.body()
        val text = body.text().replace(Regex("\\s+"), " ").trim()
        return CleanedChapter(
            title = headingTitle,
            html = body.html(),
            text = text,
        )
    }

    private fun rewriteAnchor(anchor: Element, chapterDir: String, chapterPaths: Map<String, Int>) {
        val href = anchor.attr("href").trim()
        if (href.isBlank()) {
            anchor.removeAttr("href")
            return
        }
        if (href.startsWith("#")) return
        if (href.startsWith("javascript:", ignoreCase = true)) {
            anchor.removeAttr("href")
            return
        }
        if (href.startsWith("http://", ignoreCase = true) ||
            href.startsWith("https://", ignoreCase = true) ||
            href.startsWith("mailto:", ignoreCase = true)
        ) {
            anchor.removeAttr("href")
            return
        }
        val withoutFragment = href.substringBefore('#')
        val fragment = href.substringAfter('#', "")
        val decoded = runCatching { java.net.URLDecoder.decode(withoutFragment.replace("+", "%2B"), "UTF-8") }
            .getOrDefault(withoutFragment)
        val resolved = FileUtils.normalizeRelativePath(
            if (decoded.startsWith("/")) decoded.trimStart('/')
            else "$chapterDir/$decoded"
        )
        val chapterIndex = chapterPaths[resolved]
        if (chapterIndex != null) {
            anchor.attr(
                "href",
                "reader://chapter/$chapterIndex" + if (fragment.isNotBlank()) "#$fragment" else ""
            )
        } else {
            anchor.removeAttr("href")
        }
    }

    fun splitIntoChapters(doc: Document): List<Pair<String, String>> {
        val body = doc.body()
        val children = body.children().toList()
        if (children.isEmpty()) {
            val html = body.html().ifBlank { doc.html() }
            return listOf(doc.title().ifBlank { "正文" } to html)
        }
        val groups = mutableListOf<Pair<String, String>>()
        var title = doc.title().trim()
        val buffer = StringBuilder()
        var hasContent = false

        fun flush() {
            if (!hasContent && buffer.isBlank()) return
            val html = buffer.toString()
            if (html.isNotBlank()) {
                groups.add((title.ifBlank { "第 ${groups.size + 1} 章" }) to html)
            }
            buffer.setLength(0)
            hasContent = false
        }

        children.forEach { child ->
            val tag = child.tagName().lowercase()
            if (tag == "h1" || tag == "h2") {
                val heading = child.text().trim()
                if (hasContent) {
                    flush()
                    title = heading.ifBlank { "第 ${groups.size + 1} 章" }
                    buffer.append(child.outerHtml())
                } else {
                    title = heading.ifBlank { title }
                    buffer.append(child.outerHtml())
                }
                hasContent = true
            } else {
                buffer.append(child.outerHtml())
                if (child.text().isNotBlank() || child.selectFirst("img") != null) hasContent = true
            }
        }
        flush()
        if (groups.isEmpty()) {
            groups.add((doc.title().ifBlank { "正文" }) to body.html())
        }
        return groups
    }

    fun plainText(html: String): String =
        Jsoup.parse(html).body().text().replace(Regex("\\s+"), " ").trim()

    fun escapeHtml(text: String): String = buildString(text.length + 16) {
        text.forEach { ch ->
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&#39;")
                else -> append(ch)
            }
        }
    }

    fun textToHtml(text: String): String {
        val normalized = text.replace("\r\n", "\n").replace('\r', '\n').trim()
        if (normalized.isBlank()) return ""
        val paragraphs = normalized.split(Regex("\\n\\s*\\n"))
        val builder = StringBuilder()
        paragraphs.forEach { paragraph ->
            val clean = paragraph.trim()
            if (clean.isBlank()) return@forEach
            val withBreaks = escapeHtml(clean).replace("\n", "<br/>")
            builder.append("<p>").append(withBreaks).append("</p>")
        }
        return builder.toString()
    }
}
