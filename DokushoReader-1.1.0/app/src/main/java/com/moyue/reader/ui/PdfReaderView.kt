package com.moyue.reader.ui

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moyue.reader.data.Book
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@Composable
fun PdfReaderView(
    book: Book,
    initialPage: Int,
    palette: ReaderPalette,
    jumpToPage: Int?,
    onJumpHandled: () -> Unit,
    onPageChanged: (Int) -> Unit,
) {
    var handle by remember(book.id) { mutableStateOf<PdfHandle?>(null) }
    var error by remember(book.id) { mutableStateOf<String?>(null) }
    val cache = remember(book.id) { PdfBitmapCache(40 * 1024 * 1024) }

    LaunchedEffect(book.id) {
        try {
            handle = withContext(Dispatchers.IO) { PdfHandle.open(File(book.dir, "source.pdf")) }
        } catch (t: Throwable) {
            error = t.message ?: "PDF 打开失败"
        }
    }
    DisposableEffect(handle) {
        val current = handle
        onDispose { current?.close() }
    }

    val pageCount = handle?.pageCount ?: book.pageCount
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = initialPage.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
    )

    LaunchedEffect(jumpToPage) {
        val target = jumpToPage ?: return@LaunchedEffect
        if (pageCount > 0) {
            listState.scrollToItem(target.coerceIn(0, pageCount - 1))
        }
        onJumpHandled()
    }

    LaunchedEffect(listState, pageCount) {
        snapshotFlow { listState.firstVisibleItemIndex }
            .distinctUntilChanged()
            .collect { onPageChanged(it.coerceIn(0, (pageCount - 1).coerceAtLeast(0))) }
    }

    if (error != null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                "无法打开 PDF\n${error.orEmpty()}",
                color = palette.text,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        return
    }

    if (handle == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = palette.accent, strokeWidth = 2.dp)
        }
        return
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val widthPx = with(LocalDensity.current) { (maxWidth - 10.dp).roundToPx().coerceAtLeast(320) }
        val darkFilter = remember(palette.isDark) {
            if (!palette.isDark) null else ColorFilter.colorMatrix(
                ColorMatrix(
                    floatArrayOf(
                        -1f, 0f, 0f, 0f, 255f,
                        0f, -1f, 0f, 0f, 255f,
                        0f, 0f, -1f, 0f, 255f,
                        0f, 0f, 0f, 1f, 0f,
                    )
                )
            )
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 5.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(pageCount, key = { it }) { index ->
                PdfPageItem(
                    index = index,
                    handle = handle,
                    cache = cache,
                    widthPx = widthPx,
                    pageRatio = handle?.pageRatio(index) ?: (1f / 1.414f),
                    dark = palette.isDark,
                    darkFilter = darkFilter,
                    accent = palette.accent,
                )
            }
        }
    }
}

@Composable
private fun PdfPageItem(
    index: Int,
    handle: PdfHandle?,
    cache: PdfBitmapCache,
    widthPx: Int,
    pageRatio: Float,
    dark: Boolean,
    darkFilter: ColorFilter?,
    accent: Color,
) {
    val bitmap by produceState<Bitmap?>(initialValue = cache.get(index), index, widthPx, handle) {
        if (value == null && handle != null) {
            val rendered = withContext(Dispatchers.IO) { handle.render(index, widthPx) }
            if (rendered != null) {
                cache.put(index, rendered)
                value = rendered
            }
        }
    }
    val pageHeight = with(LocalDensity.current) { (widthPx / pageRatio).toDp() }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(pageHeight)
            .background(if (dark) Color(0xFF26282A) else Color.White, RoundedCornerShape(2.dp)),
        contentAlignment = Alignment.Center,
    ) {
        val image = bitmap
        if (image != null) {
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = "第 ${index + 1} 页",
                contentScale = ContentScale.Fit,
                colorFilter = darkFilter,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            CircularProgressIndicator(
                color = accent,
                strokeWidth = 2.dp,
                modifier = Modifier.size(22.dp),
            )
        }
        Surface(
            color = Color.Black.copy(alpha = 0.48f),
            contentColor = Color.White,
            shape = RoundedCornerShape(5.dp),
            modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp),
        ) {
            Text(
                text = "${index + 1}",
                fontSize = 9.sp,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
            )
        }
    }
}

private class PdfHandle private constructor(
    private val descriptor: ParcelFileDescriptor,
    private val renderer: PdfRenderer,
    val pageCount: Int,
    private val sizes: List<Pair<Int, Int>>,
) {
    private val mutex = Mutex()

    fun pageRatio(index: Int): Float {
        val size = sizes.getOrNull(index) ?: return 1f / 1.414f
        if (size.first <= 0 || size.second <= 0) return 1f / 1.414f
        return size.first.toFloat() / size.second.toFloat()
    }

    suspend fun render(index: Int, widthPx: Int): Bitmap? = mutex.withLock {
        withContext(Dispatchers.IO) {
            runCatching {
                renderer.openPage(index).use { page ->
                    var targetWidth = widthPx.coerceAtLeast(320)
                    var scale = targetWidth.toFloat() / page.width.toFloat()
                    val maxPixels = 5_500_000f
                    val pixels = page.width * scale * page.height * scale
                    if (pixels > maxPixels) {
                        scale *= kotlin.math.sqrt(maxPixels / pixels)
                        targetWidth = (page.width * scale).toInt().coerceAtLeast(240)
                    }
                    val height = (page.height * scale).toInt().coerceAtLeast(1)
                    val bitmap = Bitmap.createBitmap(targetWidth, height, Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(AndroidColor.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bitmap
                }
            }.getOrNull()
        }
    }

    fun close() {
        runCatching { renderer.close() }
        runCatching { descriptor.close() }
    }

    companion object {
        fun open(file: File): PdfHandle {
            if (!file.isFile) throw IOException("PDF 源文件不存在")
            val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            try {
                val renderer = PdfRenderer(descriptor)
                val sizes = buildList {
                    for (index in 0 until renderer.pageCount) {
                        val size = runCatching {
                            renderer.openPage(index).use { page -> page.width to page.height }
                        }.getOrDefault(612 to 792)
                        add(size)
                    }
                }
                return PdfHandle(descriptor, renderer, renderer.pageCount, sizes)
            } catch (t: Throwable) {
                descriptor.close()
                throw t
            }
        }
    }
}

private class PdfBitmapCache(maxBytes: Int) : LruCache<Int, Bitmap>(maxBytes) {
    override fun sizeOf(key: Int, value: Bitmap): Int = value.byteCount
}
