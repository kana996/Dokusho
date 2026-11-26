package com.moyue.reader.format

import com.moyue.reader.data.BookFormat
import com.moyue.reader.data.Chapter
import com.moyue.reader.data.TocItem
import com.moyue.reader.util.FileUtils
import java.io.File
import java.io.FileOutputStream
import java.net.URLDecoder
import java.util.zip.ZipFile
import org.jsoup.nodes.Document

class EpubImporter {

    private data class ManifestItem(
        val id: String,
        val href: String,
        val mediaType: String,
        val properties: String,
    )

    fun import(
        tempFile: File,
        workDir: File,
        displayName: String,
        onProgress: (String) -> Unit,
    ): ImportedBook {
        val contentDir = File(workDir, "content").apply { mkdirs() }
        val textDir = File(workDir, "text").apply { mkdirs() }

        onProgress("正在解包 EPUB…")
        unzipSafely(tempFile, contentDir)

        val encryption = File(contentDir, "META-INF/encryption.xml")
        if (encryption.isFile && hasDrmEncryptedContent(encryption.readText(Charsets.UTF_8))) {
            throw IllegalStateException("这本书包含 DRM 加密，无法导入")
        }

        val containerFile = File(contentDir, "META-INF/container.xml")
        val opfPathRelative: String = if (containerFile.isFile) {
            val container = HtmlTools.parseXml(containerFile.readText(Charsets.UTF_8))
            container.getElementsByTag("rootfile").firstOrNull()?.attr("full-path")
                ?: findOpf(contentDir)
        } else {
            findOpf(contentDir)
        }
        if (opfPathRelative.isBlank()) throw IllegalStateException("EPUB 中找不到 OPF 文件")

        val opfFile = File(contentDir, FileUtils.normalizeRelativePath(opfPathRelative))
        if (!opfFile.isFile) throw IllegalStateException("EPUB 的 OPF 文件缺失")
        val opf = HtmlTools.parseXml(TextDecoding.decode(opfFile.readBytes()))
        val opfDir = opfPathRelative.substringBeforeLast('/', "")

        val metadata = opf.getElementsByTag("metadata").firstOrNull() ?: opf
        val title = firstText(metadata, "dc:title", "title")
            .ifBlank { displayName.substringBeforeLast('.') }
        val authors = texts(metadata, "dc:creator", "creator")
        val description = firstText(metadata, "dc:description", "description")
        val author = authors.joinToString("、").ifBlank { "未知作者" }

        val manifest = linkedMapOf<String, ManifestItem>()
        opf.getElementsByTag("item").forEach { item ->
            val id = item.attr("id")
            val href = item.attr("href")
            if (id.isNotBlank() && href.isNotBlank()) {
                manifest[id] = ManifestItem(
                    id = id,
                    href = href,
                    mediaType = item.attr("media-type"),
                    properties = item.attr("properties"),
                )
            }
        }
        if (manifest.isEmpty()) throw IllegalStateException("EPUB 的清单为空")

        val spineElement = opf.getElementsByTag("spine").firstOrNull()
        val spineRefs = opf.getElementsByTag("itemref").mapNotNull { it.attr("idref").takeIf(String::isNotBlank) }
        val spine = spineRefs.mapNotNull { manifest[it] }
            .filter {
                it.mediaType.isBlank() ||
                    it.mediaType.contains("html", ignoreCase = true) ||
                    it.mediaType.contains("xml", ignoreCase = true)
            }
        if (spine.isEmpty()) throw IllegalStateException("EPUB 没有可阅读的章节")

        val chapterRelativePaths = mutableListOf<String>()
        val chapterPathMap = linkedMapOf<String, Int>()
        spine.forEach { item ->
            val resolved = resolveHref(opfDir, item.href)
            if (resolved.isNotBlank() && resolved !in chapterPathMap && File(contentDir, resolved).isFile) {
                chapterPathMap[resolved] = chapterRelativePaths.size
                chapterRelativePaths.add(resolved)
            }
        }
        if (chapterRelativePaths.isEmpty()) throw IllegalStateException("EPUB 章节路径无效")

        onProgress("正在解析目录…")
        val tocItems = parseToc(contentDir, opf, spineElement?.attr("toc").orEmpty(), manifest, opfDir, chapterPathMap)
        val titleByIndex = mutableMapOf<Int, String>()
        tocItems.forEach { item ->
            if (!titleByIndex.containsKey(item.chapterIndex)) titleByIndex[item.chapterIndex] = item.title
        }

        val chapters = mutableListOf<Chapter>()
        chapterRelativePaths.forEachIndexed { index, relative ->
            onProgress("正在排版第 ${index + 1}/${chapterRelativePaths.size} 章…")
            val file = File(contentDir, relative)
            if (!file.isFile) return@forEachIndexed
            val rawBytes = file.readBytes()
            val raw = if (rawBytes.size > MAX_CHAPTER_BYTES) "" else TextDecoding.decode(rawBytes)
            val chapterDir = relative.substringBeforeLast('/', "")
            val cleaned = HtmlTools.sanitizeBody(raw, chapterDir, chapterPathMap)
            val chapterTitle = titleByIndex[index]?.takeIf { it.isNotBlank() }
                ?: cleaned.title.takeIf { it.isNotBlank() }
                ?: "第 ${index + 1} 章"
            val chapterFile = File(contentDir, relative)
            chapterFile.writeText(wrapHtml(cleaned.html), Charsets.UTF_8)
            File(textDir, String.format("%04d.txt", index)).writeText(cleaned.text, Charsets.UTF_8)
            chapters.add(Chapter(chapterTitle.take(100), "content/$relative"))
        }
        if (chapters.isEmpty()) throw IllegalStateException("EPUB 没有可阅读的正文")

        val finalToc = if (tocItems.isEmpty()) {
            chapters.mapIndexed { index, chapter -> TocItem(chapter.title, index) }
        } else {
            tocItems.filter { it.chapterIndex in chapters.indices }
        }

        val cover = extractCover(workDir, contentDir, manifest, metadata, opfDir)

        return ImportedBook(
            title = title.take(200),
            author = author.take(120),
            format = BookFormat.EPUB,
            dir = workDir,
            cover = cover,
            chapters = chapters,
            toc = finalToc,
            fileSize = tempFile.length(),
            description = description.take(2000),
        )
    }

    private fun unzipSafely(zipFile: File, outputDir: File) {
        var totalBytes = 0L
        ZipFile(zipFile).use { zip ->
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                if (entry.isDirectory) continue
                val normalized = FileUtils.normalizeRelativePath(entry.name)
                if (normalized.isBlank()) continue
                val output = File(outputDir, normalized)
                val canonicalRoot = outputDir.canonicalPath + File.separator
                if (!output.canonicalPath.startsWith(canonicalRoot)) continue
                totalBytes += entry.size.coerceAtLeast(0)
                if (totalBytes > MAX_UNZIPPED_BYTES) throw IllegalStateException("EPUB 内容过大")
                output.parentFile?.mkdirs()
                zip.getInputStream(entry).use { input ->
                    FileOutputStream(output).use { out -> input.copyTo(out, 128 * 1024) }
                }
            }
        }
    }

    private fun hasDrmEncryptedContent(xml: String): Boolean {
        val doc = HtmlTools.parseXml(xml)
        return doc.getElementsByTag("EncryptedData").any { data ->
            val uri = data.getElementsByTag("CipherReference").firstOrNull()?.attr("URI").orEmpty()
            val lower = uri.lowercase()
            !(lower.endsWith(".ttf") || lower.endsWith(".otf") || lower.endsWith(".woff") ||
                lower.endsWith(".woff2") || lower.endsWith(".ttc"))
        }
    }

    private fun extractCover(
        workDir: File,
        contentDir: File,
        manifest: Map<String, ManifestItem>,
        metadata: org.jsoup.nodes.Element,
        opfDir: String,
    ): File? {
        val coverId = metadata.getElementsByTag("meta")
            .firstOrNull { it.attr("name").equals("cover", ignoreCase = true) }
            ?.attr("content")
        var item = manifest.values.firstOrNull { "cover-image" in it.properties.split(' ') }
        if (item == null && !coverId.isNullOrBlank()) item = manifest[coverId]
        if (item == null) item = manifest.values.firstOrNull {
            it.mediaType.startsWith("image/") && (it.id.contains("cover", true) || it.href.contains("cover", true))
        }
        val href = item?.href ?: return null
        val relative = resolveHref(opfDir, href)
        val source = File(contentDir, relative)
        if (!source.isFile) return null
        val extension = source.extension.lowercase().takeIf { it in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp") } ?: return null
        val dest = File(workDir, "cover.$extension")
        source.copyTo(dest, overwrite = true)
        return dest
    }

    private fun parseToc(
        contentDir: File,
        opf: Document,
        spineTocId: String,
        manifest: Map<String, ManifestItem>,
        opfDir: String,
        chapterPaths: Map<String, Int>,
    ): List<TocItem> {
        val navItem = manifest.values.firstOrNull { "nav" in it.properties.split(' ') }
        if (navItem != null) {
            val navPath = FileUtils.normalizeRelativePath("$opfDir/${decodeHref(navItem.href)}")
            val navFile = File(contentDir, navPath)
            if (navFile.isFile) {
                val doc = HtmlTools.parseHtml(TextDecoding.decode(navFile.readBytes()))
                val navScope = doc.select("nav").firstOrNull {
                    it.attr("epub:type").contains("toc", true) || it.attr("type").contains("toc", true)
                } ?: doc.body()
                val navDir = navPath.substringBeforeLast('/', "")
                val entries = navScope.select("a[href]").mapNotNull { anchor ->
                    val href = anchor.attr("href")
                    val resolved = resolveHref(navDir, href)
                    val index = chapterPaths[resolved] ?: return@mapNotNull null
                    anchor.text().trim().takeIf { it.isNotBlank() }?.let { TocItem(it.take(100), index) }
                }
                if (entries.isNotEmpty()) return entries
            }
        }

        val ncxItem = manifest[spineTocId]
            ?: manifest.values.firstOrNull { it.mediaType.contains("dtbncx", true) }
            ?: return emptyList()
        val ncxPath = FileUtils.normalizeRelativePath("$opfDir/${decodeHref(ncxItem.href)}")
        val ncxFile = File(contentDir, ncxPath)
        if (!ncxFile.isFile) return emptyList()
        val doc = HtmlTools.parseXml(TextDecoding.decode(ncxFile.readBytes()))
        val ncxDir = ncxPath.substringBeforeLast('/', "")
        return doc.getElementsByTag("navPoint").mapNotNull { point ->
            val label = point.getElementsByTag("text").firstOrNull()?.text()?.trim().orEmpty()
            val src = point.getElementsByTag("content").firstOrNull()?.attr("src").orEmpty()
            val index = chapterPaths[resolveHref(ncxDir, src)] ?: return@mapNotNull null
            if (label.isBlank()) null else TocItem(label.take(100), index)
        }
    }

    private fun findOpf(contentDir: File): String {
        return contentDir.walkTopDown().firstOrNull { it.isFile && it.extension.equals("opf", true) }
            ?.let { FileUtils.relativeTo(contentDir, it) }
            .orEmpty()
    }

    private fun resolveHref(baseDir: String, href: String): String {
        if (href.isBlank()) return ""
        val decoded = decodeHref(href)
        return FileUtils.normalizeRelativePath(if (decoded.startsWith("/")) decoded.trimStart('/') else "$baseDir/$decoded")
    }

    private fun decodeHref(href: String): String {
        val clean = href.substringBefore('#').substringBefore('?')
        return runCatching { URLDecoder.decode(clean.replace("+", "%2B"), "UTF-8") }.getOrDefault(clean)
    }

    private fun wrapHtml(body: String): String = """
        <!DOCTYPE html>
        <html><head><meta charset="utf-8"/></head><body>$body</body></html>
    """.trimIndent()

    private fun firstText(element: org.jsoup.nodes.Element, vararg tags: String): String {
        tags.forEach { tag ->
            element.getElementsByTag(tag).firstOrNull()?.text()?.trim()?.takeIf { it.isNotBlank() }?.let { return it }
        }
        return ""
    }

    private fun texts(element: org.jsoup.nodes.Element, vararg tags: String): List<String> {
        val result = mutableListOf<String>()
        tags.forEach { tag ->
            element.getElementsByTag(tag).forEach { value ->
                value.text().trim().takeIf { it.isNotBlank() }?.let(result::add)
            }
        }
        return result.distinct()
    }

    companion object {
        private const val MAX_UNZIPPED_BYTES = 600L * 1024 * 1024
        private const val MAX_CHAPTER_BYTES = 20 * 1024 * 1024
    }
}
