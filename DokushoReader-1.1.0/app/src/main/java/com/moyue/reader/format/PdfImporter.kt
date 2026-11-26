package com.moyue.reader.format

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.moyue.reader.data.BookFormat
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.CancellationException

class PdfImporter(private val context: Context) {

    fun import(
        tempFile: File,
        workDir: File,
        displayName: String,
        onProgress: (String) -> Unit,
    ): ImportedBook {
        val source = File(workDir, "source.pdf")
        tempFile.copyTo(source, overwrite = true)
        val textDir = File(workDir, "text").apply { mkdirs() }

        onProgress("正在渲染 PDF 封面…")
        val pageCountFromRenderer = runCatching { rendererPageCount(source) }.getOrDefault(0)
        val cover = runCatching { renderCover(source) }.getOrNull()
        var pageCount = pageCountFromRenderer
        var title = displayName.substringBeforeLast('.').ifBlank { "未命名 PDF" }
        var author = "未知作者"
        var description = ""
        var extractedPages = 0

        onProgress("正在读取 PDF 信息…")
        try {
            val memorySetting = MemoryUsageSetting.setupTempFileOnly().setTempDir(context.cacheDir)
            PDDocument.load(source, memorySetting).use { document ->
                if (pageCount <= 0) pageCount = document.numberOfPages
                runCatching {
                    document.documentInformation?.title?.trim()?.takeIf { it.isNotBlank() }?.let { title = it }
                    document.documentInformation?.author?.trim()?.takeIf { it.isNotBlank() }?.let { author = it }
                    document.documentInformation?.subject?.trim()?.takeIf { it.isNotBlank() }?.let { description = it }
                }
                if (!document.isEncrypted && pageCount > 0) {
                    val limit = minOf(pageCount, MAX_TEXT_PAGES)
                    onProgress("正在为检索建立文字索引（最多 $limit 页）…")
                    val stripper = PDFTextStripper().apply {
                        sortByPosition = true
                        lineSeparator = "\n"
                    }
                    for (index in 0 until limit) {
                        if (index % 10 == 0) onProgress("正在提取 PDF 文字 ${index + 1}/$limit…")
                        runCatching {
                            stripper.startPage = index + 1
                            stripper.endPage = index + 1
                            val text = stripper.getText(document).trim()
                            File(textDir, String.format("%05d.txt", index)).writeText(text, Charsets.UTF_8)
                            if (text.isNotBlank()) extractedPages++
                        }
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            // 扫描版或损坏的 PDF 仍然可以用 PdfRenderer 阅读
        }

        if (pageCount <= 0) throw IllegalStateException("无法打开这个 PDF")
        val note = if (extractedPages < pageCount) {
            "PDF 可正常阅读。文字检索覆盖 ${minOf(extractedPages, pageCount)}/$pageCount 页（扫描版页码可能没有文字层）。"
        } else {
            "PDF 文字检索已建立。"
        }

        return ImportedBook(
            title = title.take(200),
            author = author.take(120),
            format = BookFormat.PDF,
            dir = workDir,
            cover = cover,
            chapters = emptyList(),
            toc = emptyList(),
            pageCount = pageCount,
            fileSize = tempFile.length(),
            description = listOf(description, note).filter { it.isNotBlank() }.joinToString("\n").take(2000),
        )
    }

    private fun rendererPageCount(file: File): Int {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer -> return renderer.pageCount }
        }
    }

    private fun renderCover(file: File): File? {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                if (renderer.pageCount <= 0) return null
                renderer.openPage(0).use { page ->
                    if (page.width <= 0 || page.height <= 0) return null
                    val width = 520
                    val height = (width.toFloat() * page.height / page.width).toInt().coerceIn(1, 1600)
                    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    val output = File(file.parentFile, "cover.jpg")
                    FileOutputStream(output).use { stream ->
                        bitmap.compress(Bitmap.CompressFormat.JPEG, 88, stream)
                    }
                    bitmap.recycle()
                    return output
                }
            }
        }
    }

    companion object {
        private const val MAX_TEXT_PAGES = 250
    }
}
