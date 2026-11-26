package com.moyue.reader.format

import com.moyue.reader.data.BookFormat
import com.moyue.reader.data.Chapter
import com.moyue.reader.data.TocItem
import java.io.File

data class ImportedBook(
    val title: String,
    val author: String,
    val format: BookFormat,
    val dir: File,
    val cover: File?,
    val chapters: List<Chapter>,
    val toc: List<TocItem>,
    val pageCount: Int = 0,
    val fileSize: Long = 0L,
    val description: String = "",
)
