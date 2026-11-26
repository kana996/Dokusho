package com.moyue.reader.ui

import android.annotation.SuppressLint
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewAssetLoader
import com.moyue.reader.BuildConfig
import com.moyue.reader.data.Chapter
import com.moyue.reader.data.Book
import com.moyue.reader.util.FileUtils
import java.io.File
import java.io.FileInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebReader(
    book: Book,
    chapter: Chapter,
    navigationId: Int,
    initialRatio: Float,
    anchor: String?,
    css: String,
    paletteBackground: Int,
    onChapterLink: (Int, String?) -> Unit,
    onScrollRatio: (Float) -> Unit,
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val booksDir = remember { File(appContext.filesDir, "books") }
    val fontsDir = remember { File(appContext.filesDir, "fonts") }
    val assetLoader = remember {
        WebViewAssetLoader.Builder()
            .addPathHandler("/book/", BooksPathHandler(booksDir))
            .addPathHandler("/fonts/", FontsPathHandler(fontsDir))
            .build()
    }
    val webView = remember {
        WebView(context).apply {
            setBackgroundColor(paletteBackground)
            isVerticalScrollBarEnabled = false
            overScrollMode = android.view.View.OVER_SCROLL_NEVER
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = false
                databaseEnabled = false
                allowFileAccess = false
                allowContentAccess = false
                javaScriptCanOpenWindowsAutomatically = false
                setSupportZoom(false)
                builtInZoomControls = false
                displayZoomControls = false
                mediaPlaybackRequiresUserGesture = true
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                defaultTextEncodingName = "UTF-8"
                textZoom = 100
            }
            if (BuildConfig.DEBUG) WebView.setWebContentsDebuggingEnabled(true)
        }
    }

    val latestOnChapterLink by rememberUpdatedState(onChapterLink)
    val latestOnScroll by rememberUpdatedState(onScrollRatio)
    var pageReady by remember { mutableIntStateOf(0) }
    var pendingRatio by remember { mutableFloatStateOf(initialRatio) }
    var pendingAnchor by remember { mutableStateOf(anchor) }
    var loadedNavigation by remember { mutableStateOf(-1) }
    var lastCss by remember { mutableStateOf(css) }
    val currentRatio = remember { floatArrayOf(initialRatio) }

    fun handleReaderUrl(url: String): Boolean {
        if (url.startsWith("reader://chapter/")) {
            val raw = url.removePrefix("reader://chapter/")
            val index = raw.substringBefore('#').toIntOrNull() ?: return true
            val fragment = raw.substringAfter('#', "").takeIf { it.isNotBlank() }
            latestOnChapterLink(index, fragment)
            return true
        }
        if (url.startsWith(ASSET_BASE) || url.startsWith("about:")) return false
        return true
    }

    DisposableEffect(webView) {
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                return handleReaderUrl(request.url.toString())
            }

            @Deprecated("Deprecated in Java")
            override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean {
                return handleReaderUrl(url)
            }

            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                return runCatching { assetLoader.shouldInterceptRequest(request.url) }.getOrNull()
            }

            override fun onPageFinished(view: WebView, url: String?) {
                if (url?.startsWith(ASSET_BASE) == true) {
                    pageReady++
                    val ratio = pendingRatio
                    val anchorValue = pendingAnchor
                    view.postDelayed({
                        val script = if (anchorValue.isNullOrBlank()) {
                            "window.scrollTo(0, Math.max(0, (document.documentElement.scrollHeight - window.innerHeight) * $ratio));"
                        } else {
                            """
                            (function() {
                              var el = document.getElementById(${JSONObject.quote(anchorValue)});
                              if (el) { el.scrollIntoView(true); }
                              else { window.scrollTo(0, Math.max(0, (document.documentElement.scrollHeight - window.innerHeight) * $ratio)); }
                            })();
                            """.trimIndent()
                        }
                        view.evaluateJavascript(script, null)
                    }, 120L)
                }
            }
        }
        webView.setOnScrollChangeListener { _, _, _, _, _ ->
            val height = webView.height
            val content = (webView.contentHeight * webView.scale).toInt()
            if (content <= height || height <= 0) return@setOnScrollChangeListener
            val ratio = (webView.scrollY.toFloat() / (content - height).toFloat()).coerceIn(0f, 1f)
            currentRatio[0] = ratio
            latestOnScroll(ratio)
        }
        onDispose {
            webView.stopLoading()
            webView.webViewClient = WebViewClient()
            (webView.parent as? android.view.ViewGroup)?.removeView(webView)
            webView.destroy()
        }
    }

    LaunchedEffect(chapter.path, navigationId) {
        if (loadedNavigation != navigationId) {
            pendingRatio = initialRatio
            pendingAnchor = anchor
            loadedNavigation = navigationId
        }
        val raw = withContext(Dispatchers.IO) {
            val file = File(book.dir, chapter.path)
            runCatching { file.readText(Charsets.UTF_8) }.getOrDefault("<p>章节内容读取失败</p>")
        }
        val styled = injectStyle(raw, css)
        val encodedPath = chapter.path.split('/').joinToString("/") { Uri.encode(it) }
        val base = "$ASSET_BASE/book/${Uri.encode(book.dir.name)}/$encodedPath"
        webView.loadDataWithBaseURL(base, styled, "text/html", "UTF-8", null)
    }

    LaunchedEffect(css, pageReady) {
        if (pageReady > 0 && css != lastCss) {
            lastCss = css
            applyCss(webView, css, currentRatio[0])
        }
    }

    AndroidView(
        factory = { webView },
        modifier = Modifier.fillMaxSize(),
        update = { view ->
            view.setBackgroundColor(paletteBackground)
        },
    )
}

private fun injectStyle(html: String, css: String): String {
    val styleTag = "<style id=\"moyue-style\">$css</style>" +
        "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no\"/>"
    val headEnd = html.indexOf("</head>", ignoreCase = true)
    if (headEnd >= 0) return html.substring(0, headEnd) + styleTag + html.substring(headEnd)
    val bodyStart = html.indexOf("<body", ignoreCase = true)
    if (bodyStart >= 0) {
        val bodyTagEnd = html.indexOf('>', bodyStart)
        if (bodyTagEnd >= 0) return html.substring(0, bodyTagEnd + 1) + styleTag + html.substring(bodyTagEnd + 1)
    }
    return "<!DOCTYPE html><html><head><meta charset=\"utf-8\"/>$styleTag</head><body>$html</body></html>"
}

private fun applyCss(webView: WebView, css: String, ratio: Float) {
    val script = """
        (function() {
          var css = ${JSONObject.quote(css)};
          var style = document.getElementById('moyue-style');
          if (!style) {
            style = document.createElement('style');
            style.id = 'moyue-style';
            (document.head || document.documentElement).appendChild(style);
          }
          style.textContent = css;
          var ratio = ${ratio.coerceIn(0f, 1f)};
          setTimeout(function() {
            var max = document.documentElement.scrollHeight - window.innerHeight;
            window.scrollTo(0, Math.max(0, max * ratio));
          }, 40);
        })();
    """.trimIndent()
    webView.evaluateJavascript(script, null)
}

private class BooksPathHandler(private val booksDir: File) : WebViewAssetLoader.PathHandler {
    override fun handle(path: String): WebResourceResponse? {
        val decoded = Uri.decode(path)
        val file = File(booksDir, decoded)
        val root = booksDir.canonicalPath + File.separator
        if (!file.canonicalPath.startsWith(root) || !file.isFile) return notFound()
        return WebResourceResponse(FileUtils.mimeType(file.name), null, FileInputStream(file))
    }
}

private class FontsPathHandler(private val fontsDir: File) : WebViewAssetLoader.PathHandler {
    override fun handle(path: String): WebResourceResponse? {
        val decoded = Uri.decode(path).trimStart('/')
        val file = File(fontsDir, decoded)
        val root = fontsDir.canonicalPath + File.separator
        if (!file.canonicalPath.startsWith(root) || !file.isFile) return notFound()
        return WebResourceResponse(FileUtils.mimeType(file.name), null, FileInputStream(file))
    }
}

private fun notFound(): WebResourceResponse =
    WebResourceResponse("text/plain", "UTF-8", java.io.ByteArrayInputStream(ByteArray(0)))

private const val ASSET_BASE = "https://appassets.androidplatform.net"
