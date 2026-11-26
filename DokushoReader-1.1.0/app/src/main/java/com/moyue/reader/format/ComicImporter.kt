package com.moyue.reader.format

import com.github.junrar.Archive
import com.moyue.reader.data.BookFormat
import com.moyue.reader.util.FileUtils
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipFile

class ComicImporter {

    fun import(
        tempFile: File,
        workDir: File,
        displayName: String,
        format: BookFormat,
        onProgress: (String) -> Unit,
    ): ImportedBook {
        val imagesDir = File(workDir, "content/images").apply { mkdirs() }
        val writer = BookWriter(workDir)
        val extracted = when (format) {
            BookFormat.CBR -> extractCbr(tempFile, imagesDir, onProgress)
            else -> extractCbz(tempFile, imagesDir, onProgress)
        }
        if (extracted.isEmpty()) throw IllegalStateException("漫画压缩包里没有找到图片")

        val sorted = extracted.sortedWith { a, b -> naturalCompare(a.name, b.name) }
        if (sorted.size > MAX_PAGES) throw IllegalStateException("漫画页数过多，最多支持 $MAX_PAGES 页")
        val cover = File(workDir, "cover.${sorted.first().extension}")
        sorted.first().copyTo(cover, overwrite = true)

        sorted.forEachIndexed { index, image ->
            if (index % 20 == 0) onProgress("正在排版漫画 ${index + 1}/${sorted.size} 页…")
            val relative = "images/${image.name}"
            writer.addChapter(
                title = "第 ${index + 1} 页",
                bodyHtml = "<img src=\"$relative\" alt=\"第 ${index + 1} 页\"/>",
            )
            writer.writeText(index, "")
        }

        val title = displayName.substringBeforeLast('.').ifBlank { "未命名漫画" }
        return ImportedBook(
            title = title.take(200),
            author = "未知作者",
            format = format,
            dir = workDir,
            cover = cover,
            chapters = writer.chapters,
            toc = writer.toc,
            pageCount = sorted.size,
            fileSize = tempFile.length(),
            description = "漫画 · ${sorted.size} 页",
        )
    }

    private fun extractCbz(file: File, imagesDir: File, onProgress: (String) -> Unit): List<File> {
        val result = mutableListOf<File>()
        ZipFile(file).use { zip ->
            val entries = zip.entries().asSequence().filter { !it.isDirectory }.toList()
                .filter { isImage(it.name) && !isJunk(it.name) }
                .sortedWith { a, b -> naturalCompare(a.name, b.name) }
            entries.forEachIndexed { index, entry ->
                if (index % 20 == 0) onProgress("正在解压漫画 ${index + 1}/${entries.size} 页…")
                val extension = extensionOf(entry.name)
                val output = File(imagesDir, String.format("%04d.%s", index, extension))
                zip.getInputStream(entry).use { input ->
                    FileOutputStream(output).use { out -> input.copyTo(out, 128 * 1024) }
                }
                result.add(output)
            }
        }
        return result
    }

    private fun extractCbr(file: File, imagesDir: File, onProgress: (String) -> Unit): List<File> {
        val result = mutableListOf<File>()
        Archive(file).use { archive ->
            if (archive.isEncrypted) throw IllegalStateException("这个 CBR 漫画有密码，暂不支持")
            val headers = archive.fileHeaders
                .filter { !it.isDirectory && isImage(it.fileName) && !isJunk(it.fileName) }
                .sortedWith { a, b -> naturalCompare(a.fileName, b.fileName) }
            headers.forEachIndexed { index, header ->
                if (index % 20 == 0) onProgress("正在解压漫画 ${index + 1}/${headers.size} 页…")
                val extension = extensionOf(header.fileName)
                val output = File(imagesDir, String.format("%04d.%s", index, extension))
                FileOutputStream(output).use { out -> archive.extractFile(header, out) }
                result.add(output)
            }
        }
        return result
    }

    private fun isImage(name: String): Boolean =
        name.substringAfterLast('.', "").lowercase() in IMAGE_EXTENSIONS

    private fun isJunk(name: String): Boolean {
        val lower = name.lowercase()
        return lower.startsWith("__macosx/") || lower.endsWith(".ds_store") || name.startsWith("._")
    }

    private fun extensionOf(name: String): String {
        val ext = name.substringAfterLast('.', "jpg").lowercase()
        return if (ext in IMAGE_EXTENSIONS) ext else "jpg"
    }

    private fun naturalCompare(a: String, b: String): Int {
        val left = TOKEN.findAll(a.lowercase()).map { it.value }.toList()
        val right = TOKEN.findAll(b.lowercase()).map { it.value }.toList()
        val count = minOf(left.size, right.size)
        for (i in 0 until count) {
            val x = left[i]
            val y = right[i]
            val result = if (x[0].isDigit() && y[0].isDigit()) {
                x.toLongOrNull()?.compareTo(y.toLongOrNull() ?: 0L) ?: x.compareTo(y)
            } else {
                x.compareTo(y)
            }
            if (result != 0) return result
        }
        return left.size.compareTo(right.size)
    }

    companion object {
        private const val MAX_PAGES = 3000
        private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")
        private val TOKEN = Regex("\\d+|\\D+")
    }
}
