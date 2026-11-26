package com.moyue.reader.data

import android.content.Context
import androidx.core.content.edit
import java.io.File

class SettingsStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("reader_settings", Context.MODE_PRIVATE)
    val fontsDir: File = File(context.filesDir, "fonts").apply { mkdirs() }

    fun load(): ReaderSettings = ReaderSettings(
        themeMode = ThemeMode.fromId(prefs.getString("theme_mode", null)),
        background = ReadingBackground.fromId(prefs.getString("background", null)),
        fontSize = prefs.getInt("font_size", 19).coerceIn(14, 34),
        lineHeight = prefs.getFloat("line_height", 1.75f).coerceIn(1.2f, 2.4f),
        margin = prefs.getInt("margin", 20).coerceIn(8, 48),
        fontId = prefs.getString("font_id", "serif") ?: "serif",
        eyeCare = prefs.getBoolean("eye_care", false),
        paragraphIndent = prefs.getBoolean("paragraph_indent", true),
    )

    fun save(settings: ReaderSettings) {
        prefs.edit {
            putString("theme_mode", settings.themeMode.id)
            putString("background", settings.background.id)
            putInt("font_size", settings.fontSize)
            putFloat("line_height", settings.lineHeight)
            putInt("margin", settings.margin)
            putString("font_id", settings.fontId)
            putBoolean("eye_care", settings.eyeCare)
            putBoolean("paragraph_indent", settings.paragraphIndent)
        }
    }

    fun fonts(): List<ImportedFont> {
        val files = fontsDir.listFiles { file ->
            file.isFile && file.extension.lowercase() in setOf("ttf", "otf", "ttc", "woff", "woff2")
        } ?: emptyArray()
        return files.sortedBy { it.name.lowercase() }.map { file ->
            ImportedFont(
                fileName = file.name,
                displayName = file.nameWithoutExtension.replace('_', ' '),
                path = file.absolutePath,
            )
        }
    }

    fun fontFile(fileName: String): File? {
        val file = File(fontsDir, fileName)
        return file.takeIf { it.isFile }
    }

    fun deleteFont(fileName: String): Boolean {
        val file = File(fontsDir, fileName)
        val ok = file.delete()
        if (prefs.getString("font_id", "") == "custom:$fileName") {
            prefs.edit { putString("font_id", "serif") }
        }
        return ok
    }

    fun storageBytes(): Long {
        var total = 0L
        context.filesDir.walkTopDown().forEach { if (it.isFile) total += it.length() }
        return total
    }
}
