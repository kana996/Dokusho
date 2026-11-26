package com.moyue.reader.format

import com.moyue.reader.data.BookFormat
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.charset.Charset

class MobiImporter {

    private data class MobiMeta(
        val title: String,
        val author: String,
        val description: String,
        val encoding: Charset,
        val compression: Int,
        val textRecordCount: Int,
        val encryption: Int,
        val text: String,
    )

    fun import(
        tempFile: File,
        workDir: File,
        displayName: String,
        format: BookFormat,
        onProgress: (String) -> Unit,
    ): ImportedBook {
        onProgress("正在解析 Kindle 文件…")
        val meta = parseMobi(tempFile)
        if (meta.encryption != 0) throw IllegalStateException("这本书受 DRM 保护，无法导入")
        if (meta.compression == COMPRESSION_HUFF) {
            throw IllegalStateException("暂不支持 Huff/CDIC 压缩的 Kindle 文件，请先转换为 EPUB")
        }
        val rawText = meta.text
        if (rawText.isBlank()) throw IllegalStateException("Kindle 文件中没有可阅读的正文")

        onProgress("正在排版章节…")
        val writer = BookWriter(workDir)
        val pageBreaks = rawText.split(Regex("(?i)<mbp:pagebreak[^>]*>"))
        if (pageBreaks.size > 1) {
            pageBreaks.forEachIndexed { index, chunk ->
                if (chunk.isBlank()) return@forEachIndexed
                val cleaned = HtmlTools.sanitizeBody(chunk, "", emptyMap())
                if (cleaned.text.isBlank() && !cleaned.html.contains("<img", true)) return@forEachIndexed
                writer.addChapter(cleaned.title.ifBlank { "第 ${index + 1} 节" }, cleaned.html)
            }
        } else {
            val doc = HtmlTools.parseHtml(rawText)
            doc.select("img").forEach { image ->
                if (image.attr("recindex").isNotBlank() || image.attr("src").isBlank()) image.remove()
            }
            val parts = HtmlTools.splitIntoChapters(doc)
            parts.forEachIndexed { index, (title, html) ->
                writer.addChapter(title.ifBlank { "第 ${index + 1} 节" }, html)
            }
        }

        if (writer.chapters.isEmpty()) {
            val plain = HtmlTools.plainText(rawText)
            val parts = TextBookImporter().splitTextChapters(plain)
            parts.forEach { writer.addChapter(it.title, HtmlTools.textToHtml(it.text)) }
        }
        if (writer.chapters.isEmpty()) throw IllegalStateException("Kindle 文件中没有可阅读的正文")

        return ImportedBook(
            title = meta.title.ifBlank { displayName.substringBeforeLast('.') }.take(200),
            author = meta.author.ifBlank { "未知作者" }.take(120),
            format = format,
            dir = workDir,
            cover = null,
            chapters = writer.chapters,
            toc = writer.toc,
            fileSize = tempFile.length(),
            description = meta.description.take(2000),
        )
    }

    private fun parseMobi(file: File): MobiMeta {
        RandomAccessFile(file, "r").use { raf ->
            if (raf.length() < 86) throw IllegalStateException("不是有效的 MOBI 文件")
            raf.seek(60)
            val type = ByteArray(4).also { raf.readFully(it) }.toString(Charsets.ISO_8859_1)
            val creator = ByteArray(4).also { raf.readFully(it) }.toString(Charsets.ISO_8859_1)
            if (type != "BOOK" && creator != "MOBI" && !type.startsWith("TEX")) {
                // 仍然尝试解析，有些文件头不规范
            }
            raf.seek(76)
            val numRecords = readU16(raf)
            if (numRecords <= 0 || numRecords > 65535) throw IllegalStateException("MOBI 记录数异常")
            val offsets = LongArray(numRecords)
            raf.seek(78)
            repeat(numRecords) { index ->
                offsets[index] = readU32(raf).toLong() and 0xFFFFFFFFL
                raf.skipBytes(4)
            }
            if (offsets[0] <= 0 || offsets[0] >= raf.length()) throw IllegalStateException("MOBI 记录偏移异常")
            val record0End = if (numRecords > 1) offsets[1] else raf.length()
            if (record0End <= offsets[0] || record0End - offsets[0] > 8 * 1024 * 1024) {
                throw IllegalStateException("MOBI 文件头异常")
            }
            val record0 = ByteArray((record0End - offsets[0]).toInt())
            raf.seek(offsets[0])
            raf.readFully(record0)

            val compression = u16(record0, 0)
            val textLength = i32(record0, 4).coerceAtLeast(0)
            val textRecordCount = u16(record0, 8)
            val encryption = u16(record0, 12)
            if (compression != COMPRESSION_NONE && compression != COMPRESSION_PALMDOC && compression != COMPRESSION_HUFF) {
                throw IllegalStateException("未知的 MOBI 压缩方式：$compression")
            }
            val isMobi = record0.size >= 24 && String(record0, 16, 4, Charsets.ISO_8859_1) == "MOBI"
            if (!isMobi) throw IllegalStateException("缺少 MOBI 头，可能是旧式 Palm 文档")

            val headerLength = i32(record0, 20)
            if (headerLength <= 0 || 16 + headerLength > record0.size) throw IllegalStateException("MOBI 头长度异常")
            val codepage = i32(record0, 28)
            val charset = if (codepage == 65001) Charsets.UTF_8 else Charset.forName("windows-1252")
            val fullNameOffset = i32(record0, 0x54)
            val fullNameLength = i32(record0, 0x58)
            val exthFlags = i32(record0, 0x80)

            var title = ""
            if (fullNameOffset in 0 until record0.size && fullNameLength in 1..4096) {
                val end = minOf(record0.size, fullNameOffset + fullNameLength)
                title = String(record0, fullNameOffset, end - fullNameOffset, charset).trim('\u0000', ' ', '\n', '\r')
            }
            var author = ""
            var description = ""
            var updatedTitle = ""
            if (exthFlags and 0x40 != 0) {
                val exthStart = 16 + headerLength
                if (exthStart + 12 <= record0.size && String(record0, exthStart, 4, Charsets.ISO_8859_1) == "EXTH") {
                    val exthLength = i32(record0, exthStart + 4).coerceAtMost(record0.size - exthStart)
                    val exthCount = i32(record0, exthStart + 8).coerceIn(0, 4096)
                    var position = exthStart + 12
                    var parsed = 0
                    while (parsed < exthCount && position + 8 <= exthStart + exthLength && position + 8 <= record0.size) {
                        val tag = i32(record0, position)
                        val length = i32(record0, position + 4)
                        if (length < 8 || position + length > record0.size) break
                        val data = String(record0, position + 8, length - 8, charset)
                            .trim('\u0000', ' ', '\n', '\r')
                        when (tag) {
                            100 -> if (author.isBlank()) author = data
                            103 -> if (description.isBlank()) description = data
                            503 -> if (updatedTitle.isBlank()) updatedTitle = data
                        }
                        position += length
                        parsed++
                    }
                }
            }
            if (title.isBlank()) title = updatedTitle

            if (compression == COMPRESSION_HUFF) {
                return MobiMeta(title, author, description, charset, compression, textRecordCount, encryption, "")
            }

            val actualTextRecords = if (textRecordCount in 1..numRecords - 1) textRecordCount else numRecords - 1
            val textOut = ByteArrayOutputStream(minOf(maxOf(textLength, 1024), 16 * 1024 * 1024))
            for (recordIndex in 1..actualTextRecords) {
                val start = offsets[recordIndex]
                val end = if (recordIndex + 1 < numRecords) offsets[recordIndex + 1] else raf.length()
                if (end <= start || end - start > 16 * 1024 * 1024) continue
                val compressed = ByteArray((end - start).toInt())
                raf.seek(start)
                raf.readFully(compressed)
                val decompressed = when (compression) {
                    COMPRESSION_NONE -> compressed
                    COMPRESSION_PALMDOC -> palmDocDecompress(compressed)
                    else -> ByteArray(0)
                }
                textOut.write(decompressed)
                if (textOut.size() > textLength + 1024 * 1024 && textLength > 0) break
                if (textOut.size() > 80 * 1024 * 1024) break
            }
            var bytes = textOut.toByteArray()
            if (textLength in 1..bytes.size) bytes = bytes.copyOf(textLength)
            var text = String(bytes, charset)
            if (text.startsWith("\uFEFF")) text = text.substring(1)
            text = text.replace("\u0000", "")
            return MobiMeta(title, author, description, charset, compression, textRecordCount, encryption, text)
        }
    }

    private fun palmDocDecompress(input: ByteArray): ByteArray {
        var buffer = ByteArray(maxOf(1024, input.size * 4))
        var size = 0
        fun ensure(extra: Int) {
            if (size + extra <= buffer.size) return
            var next = buffer.size * 2
            while (next < size + extra) next *= 2
            buffer = buffer.copyOf(next)
        }
        var index = 0
        while (index < input.size) {
            val c = input[index].toInt() and 0xFF
            when {
                c == 0 -> {
                    ensure(1); buffer[size++] = 0; index++
                }
                c <= 8 -> {
                    val count = c
                    if (index + count >= input.size) break
                    ensure(count)
                    System.arraycopy(input, index + 1, buffer, size, count)
                    size += count
                    index += count + 1
                }
                c <= 0x7F -> {
                    ensure(1); buffer[size++] = c.toByte(); index++
                }
                c <= 0xBF -> {
                    if (index + 1 >= input.size) break
                    val pair = (c shl 8) or (input[index + 1].toInt() and 0xFF)
                    val distance = (pair shr 3) and 0x7FF
                    val length = (pair and 0x07) + 3
                    if (distance <= 0 || distance > size) {
                        index += 2
                        continue
                    }
                    ensure(length)
                    repeat(length) {
                        buffer[size] = buffer[size - distance]
                        size++
                    }
                    index += 2
                }
                else -> {
                    ensure(2)
                    buffer[size++] = 0x20
                    buffer[size++] = (c xor 0x80).toByte()
                    index++
                }
            }
        }
        return buffer.copyOf(size)
    }

    private fun readU16(raf: RandomAccessFile): Int {
        val b1 = raf.read(); val b2 = raf.read()
        if (b1 < 0 || b2 < 0) return 0
        return (b1 shl 8) or b2
    }

    private fun readU32(raf: RandomAccessFile): Int {
        val b1 = raf.read(); val b2 = raf.read(); val b3 = raf.read(); val b4 = raf.read()
        if (b1 < 0 || b2 < 0 || b3 < 0 || b4 < 0) return 0
        return (b1 shl 24) or (b2 shl 16) or (b3 shl 8) or b4
    }

    private fun u16(data: ByteArray, offset: Int): Int {
        if (offset + 2 > data.size) return 0
        return ((data[offset].toInt() and 0xFF) shl 8) or (data[offset + 1].toInt() and 0xFF)
    }

    private fun i32(data: ByteArray, offset: Int): Int {
        if (offset + 4 > data.size) return 0
        return ((data[offset].toInt() and 0xFF) shl 24) or
            ((data[offset + 1].toInt() and 0xFF) shl 16) or
            ((data[offset + 2].toInt() and 0xFF) shl 8) or
            (data[offset + 3].toInt() and 0xFF)
    }

    companion object {
        private const val COMPRESSION_NONE = 1
        private const val COMPRESSION_PALMDOC = 2
        private const val COMPRESSION_HUFF = 17480
    }
}
