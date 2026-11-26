package com.moyue.reader.util

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.Locale
import java.util.UUID

object FileUtils {
    fun displayName(context: Context, uri: Uri): String {
        var name: String? = null
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) name = cursor.getString(index)
                }
            }
        }
        return name?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "未命名"
    }

    fun copyUriToFile(context: Context, uri: Uri, dest: File): Long {
        dest.parentFile?.mkdirs()
        val input: InputStream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("无法读取所选文件")
        input.use { source ->
            FileOutputStream(dest).use { output ->
                val bytes = source.copyTo(output, 128 * 1024)
                output.fd.sync()
                return bytes
            }
        }
    }

    fun deleteRecursively(file: File?): Boolean {
        if (file == null || !file.exists()) return true
        if (file.isDirectory) file.listFiles()?.forEach { deleteRecursively(it) }
        return file.delete()
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024) return String.format(Locale.US, "%.1f MB", mb)
        return String.format(Locale.US, "%.2f GB", mb / 1024.0)
    }

    fun safeFileName(raw: String): String {
        val cleaned = raw.replace(Regex("[\\\\/:*?\"<>|\\x00-\\x1f]"), "_").trim().trim('.')
        return cleaned.ifBlank { "font" }.take(80)
    }

    fun uniqueFile(dir: File, baseName: String, extension: String): File {
        var candidate = File(dir, if (extension.isBlank()) baseName else "$baseName.$extension")
        var index = 2
        while (candidate.exists()) {
            candidate = File(dir, if (extension.isBlank()) "$baseName ($index)" else "$baseName ($index).$extension")
            index++
        }
        return candidate
    }

    fun newWorkDir(root: File): File {
        val dir = File(root, UUID.randomUUID().toString())
        dir.mkdirs()
        return dir
    }

    fun normalizeRelativePath(path: String): String {
        val segments = ArrayDeque<String>()
        path.replace('\\', '/').split('/').forEach { segment ->
            when (segment) {
                "", "." -> Unit
                ".." -> if (segments.isNotEmpty()) segments.removeLast()
                else -> segments.addLast(segment)
            }
        }
        return segments.joinToString("/")
    }

    fun relativeTo(base: File, child: File): String {
        val basePath = base.canonicalFile.toURI().path
        val childPath = child.canonicalFile.toURI().path
        return if (childPath.startsWith(basePath)) childPath.removePrefix(basePath) else child.name
    }

    fun mimeType(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "html", "htm", "xhtml" -> "text/html"
        "css" -> "text/css"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        "bmp" -> "image/bmp"
        "svg" -> "image/svg+xml"
        "ttf" -> "font/ttf"
        "otf" -> "font/otf"
        "woff" -> "font/woff"
        "woff2" -> "font/woff2"
        "ttc" -> "font/collection"
        "mp3" -> "audio/mpeg"
        "mp4" -> "video/mp4"
        else -> "application/octet-stream"
    }
}
