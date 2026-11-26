package com.moyue.reader.ui

import android.net.Uri
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import com.moyue.reader.data.ReadingBackground
import com.moyue.reader.data.ReaderSettings
import com.moyue.reader.data.ThemeMode

data class ReaderPalette(
    val background: Color,
    val surface: Color,
    val text: Color,
    val secondary: Color,
    val accent: Color,
    val isDark: Boolean,
    val eyeCare: Boolean,
)

fun isReaderDark(settings: ReaderSettings, systemDark: Boolean): Boolean {
    return when (settings.background) {
        ReadingBackground.SYSTEM -> when (settings.themeMode) {
            ThemeMode.SYSTEM -> systemDark
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
        }
        ReadingBackground.NIGHT, ReadingBackground.BLACK -> true
        else -> false
    }
}

fun readerPalette(settings: ReaderSettings, systemDark: Boolean): ReaderPalette {
    val dark = isReaderDark(settings, systemDark)
    val raw = Color(if (dark) settings.background.darkColor else settings.background.lightColor)
    val background = if (settings.eyeCare) {
        if (dark) lerp(raw, Color(0xFF2B2418), 0.18f) else lerp(raw, Color(0xFFE7EEDC), 0.34f)
    } else {
        raw
    }
    val text = if (dark) Color(0xFFE9E4D8) else Color(0xFF2E2922)
    val surface = if (dark) lerp(background, Color.White, 0.07f) else lerp(background, Color.White, 0.42f)
    val accent = if (dark) Color(0xFF9BC7B3) else Color(0xFF2F5D50)
    return ReaderPalette(
        background = background,
        surface = surface,
        text = text,
        secondary = text.copy(alpha = 0.62f),
        accent = accent,
        isDark = dark,
        eyeCare = settings.eyeCare,
    )
}

@Composable
fun rememberReaderPalette(settings: ReaderSettings): ReaderPalette {
    return readerPalette(settings, isSystemInDarkTheme())
}

fun ReaderPalette.toCss(settings: ReaderSettings, customFontFileName: String?, comic: Boolean = false): String {
    val backgroundHex = background.toHex()
    val textHex = text.toHex()
    val accentHex = accent.toHex()
    val surfaceHex = surface.toHex()
    val fontFamily = when {
        settings.fontId == "serif" -> "\"Noto Serif CJK SC\", \"Songti SC\", \"SimSun\", serif"
        settings.fontId == "sans" -> "\"Noto Sans CJK SC\", \"PingFang SC\", \"Microsoft YaHei\", sans-serif"
        settings.fontId == "mono" -> "\"Noto Sans Mono CJK SC\", monospace"
        settings.isCustomFont && customFontFileName != null -> "\"MoyueCustom\", \"serif\""
        else -> "serif"
    }
    val fontFace = if (settings.isCustomFont && customFontFileName != null) {
        val encoded = Uri.encode(customFontFileName)
        """
        @font-face {
          font-family: 'MoyueCustom';
          src: url('https://appassets.androidplatform.net/fonts/$encoded');
          font-display: swap;
        }
        """.trimIndent()
    } else {
        ""
    }
    val indent = if (settings.paragraphIndent) "text-indent: 2em;" else "text-indent: 0;"
    val overlay = if (settings.eyeCare) {
        if (isDark) "rgba(255, 177, 92, 0.035)" else "rgba(255, 185, 92, 0.07)"
    } else {
        "transparent"
    }
    return """
        $fontFace
        html, body {
            background: $backgroundHex !important;
            color: $textHex !important;
            margin: 0 !important;
        }
        body {
            padding: ${settings.margin}px ${settings.margin}px ${settings.margin + 18}px !important;
            font-family: $fontFamily !important;
            font-size: ${settings.fontSize}px !important;
            line-height: ${settings.lineHeight} !important;
            text-align: justify;
            text-justify: inter-ideograph;
            overflow-wrap: break-word;
            word-break: break-word;
            -webkit-text-size-adjust: 100%;
            -webkit-user-select: text;
        }
        body::after {
            content: "";
            position: fixed;
            inset: 0;
            background: $overlay;
            pointer-events: none;
            z-index: 99999;
        }
        p { margin: 0 0 0.82em !important; $indent }
        div, section, article { max-width: 100%; }
        h1, h2, h3, h4, h5, h6 {
            color: $textHex;
            line-height: 1.42;
            margin: 1.25em 0 0.65em;
            text-indent: 0;
            page-break-after: avoid;
        }
        h1 { font-size: 1.55em; }
        h2 { font-size: 1.32em; }
        h3 { font-size: 1.16em; }
        a { color: $accentHex; text-decoration: none; }
        strong, b { font-weight: 700; }
        em, i { font-style: italic; }
        img {
            max-width: 100% !important;
            height: auto !important;
            display: block;
            margin: 0.8em auto;
            border-radius: 3px;
        }
        figure { margin: 1em 0; }
        figcaption { color: ${text.copy(alpha = 0.58f).toHex()}; font-size: 0.82em; text-align: center; }
        blockquote {
            margin: 1em 0;
            padding: 0.15em 0 0.15em 0.9em;
            border-left: 3px solid $accentHex;
            color: ${text.copy(alpha = 0.8f).toHex()};
        }
        hr { border: none; border-top: 1px solid ${text.copy(alpha = 0.18f).toHex()}; margin: 1.4em 0; }
        ul, ol { padding-left: 1.35em; margin: 0.5em 0 1em; }
        li { margin: 0.25em 0; }
        pre, code { font-family: monospace; font-size: 0.88em; white-space: pre-wrap; }
        pre { background: ${surfaceHex}; padding: 0.8em; border-radius: 6px; overflow-x: auto; }
        table { border-collapse: collapse; max-width: 100%; font-size: 0.9em; }
        td, th { border: 1px solid ${text.copy(alpha = 0.2f).toHex()}; padding: 0.35em 0.5em; }
        sup, sub { line-height: 0; }
        ::selection { background: ${accentHex}55; }
        ${if (comic) """
        body {
            padding: 0 !important;
            text-align: center !important;
        }
        img {
            margin: 0 auto !important;
            border-radius: 0 !important;
            max-height: none !important;
        }
        """ else ""}
    """.trimIndent()
}

private fun Color.toHex(): String = String.format("#%06X", toArgb() and 0xFFFFFF)
