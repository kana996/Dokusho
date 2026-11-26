package com.moyue.reader

import com.moyue.reader.data.BookFormat
import com.moyue.reader.format.ComicImporter
import com.moyue.reader.format.DocxImporter
import com.moyue.reader.format.EpubImporter
import com.moyue.reader.format.Fb2Importer
import com.moyue.reader.format.MobiImporter
import com.moyue.reader.format.TextBookImporter
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportersTest {

    private fun resource(name: String): File {
        val bytes = javaClass.getResourceAsStream("/samples/$name")!!.readBytes()
        val file = File.createTempFile("sample", "-$name")
        file.writeBytes(bytes)
        file.deleteOnExit()
        return file
    }

    private fun workDir(): File = Files.createTempDirectory("moyue-test").toFile().also { it.deleteOnExit() }

    @Test
    fun importsEpubMetadataTocCoverAndLinks() {
        val temp = resource("demo.epub")
        val dir = workDir()
        val imported = EpubImporter().import(temp, dir, "demo.epub") {}
        assertEquals("山间书房", imported.title)
        assertEquals("墨阅示例", imported.author)
        assertEquals(3, imported.chapters.size)
        assertEquals(3, imported.toc.size)
        assertTrue(imported.cover?.isFile == true)
        val first = File(dir, imported.chapters[0].path)
        assertTrue(first.isFile)
        val html = first.readText()
        assertTrue(html.contains("Images/scene.png"))
        val third = File(dir, imported.chapters[2].path).readText()
        assertTrue(third.contains("reader://chapter/0"))
        val text = File(dir, "text/0000.txt").readText()
        assertTrue(text.contains("阅读的清晨"))
    }

    @Test
    fun importsGbkText() {
        val temp = resource("demo-gbk.txt")
        val dir = workDir()
        val imported = TextBookImporter().import(temp, dir, "山间书房.txt", BookFormat.TXT) {}
        assertEquals("山间书房", imported.title)
        assertEquals(4, imported.chapters.size)
        val text = File(dir, "text/0001.txt").readText()
        assertTrue(text.contains("天刚亮"))
        assertTrue(imported.toc.any { it.title.contains("第一章") })
    }

    @Test
    fun importsMobiAndSplitsPageBreaks() {
        val temp = resource("demo.mobi")
        val dir = workDir()
        val imported = MobiImporter().import(temp, dir, "demo.mobi", BookFormat.MOBI) {}
        assertEquals("山间书房 MOBI", imported.title)
        assertEquals("墨阅示例", imported.author)
        assertEquals(3, imported.chapters.size)
        val allText = (0 until 3).joinToString(" ") { File(dir, "text/%04d.txt".format(it)).readText() }
        assertTrue(allText.contains("松风入怀"))
    }

    @Test
    fun importsFb2WithCover() {
        val temp = resource("demo.fb2")
        val dir = workDir()
        val imported = Fb2Importer().import(temp, dir, "demo.fb2") {}
        assertEquals("山间书房 FB2", imported.title)
        assertEquals("墨阅 示例", imported.author.trim())
        assertEquals(3, imported.chapters.size)
        assertTrue(imported.cover?.isFile == true)
        val text = File(dir, "text/0000.txt").readText()
        assertTrue(text.contains("天刚亮"))
    }

    @Test
    fun importsCbzComicPages() {
        val temp = resource("demo.cbz")
        val dir = workDir()
        val imported = ComicImporter().import(temp, dir, "漫画示例.cbz", BookFormat.CBZ) {}
        assertEquals("漫画示例", imported.title)
        assertEquals(3, imported.chapters.size)
        assertTrue(imported.cover?.isFile == true)
        val first = File(dir, imported.chapters[0].path)
        assertTrue(first.isFile)
        assertTrue(first.readText().contains("images/0000.png"))
        assertTrue(File(dir, "content/images/0000.png").isFile)
    }

    @Test
    fun importsDocxHeadings() {
        val temp = resource("demo.docx")
        val dir = workDir()
        val imported = DocxImporter().import(temp, dir, "demo.docx") {}
        assertEquals("山间书房 DOCX", imported.title)
        assertEquals("墨阅示例", imported.author)
        assertTrue(imported.chapters.size >= 3)
        val allText = imported.chapters.indices.joinToString(" ") {
            File(dir, "text/%04d.txt".format(it)).readText()
        }
        assertTrue(allText.contains("山间书房"))
        assertTrue(allText.contains("第三章"))
    }
}
