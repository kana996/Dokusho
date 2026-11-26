package com.moyue.reader.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.moyue.reader.data.Book
import com.moyue.reader.data.BookFormat

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BookCard(
    book: Book,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(2.dp)
    ) {
        BookCover(book = book, modifier = Modifier.fillMaxWidth().aspectRatio(0.68f))
        Spacer(Modifier.height(9.dp))
        Text(
            text = book.title,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onBackground,
            lineHeight = 21.sp,
        )
        Spacer(Modifier.height(3.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = book.displayAuthor,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (book.progress > 0.005f) {
                Text(
                    text = "${book.progressPercent}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
        }
    }
}

@Composable
fun BookCover(book: Book, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(13.dp)
    val coverFile = book.coverFile
    Box(
        modifier = modifier
            .clip(shape)
            .background(coverGradient(book))
    ) {
        if (coverFile != null) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(coverFile)
                    .crossfade(true)
                    .build(),
                contentDescription = "《${book.title}》封面",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.55f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.28f),
                        )
                    )
            )
        } else {
            PlaceholderCover(book)
        }

        Surface(
            color = Color.Black.copy(alpha = 0.34f),
            contentColor = Color.White,
            shape = RoundedCornerShape(7.dp),
            modifier = Modifier.padding(8.dp).align(Alignment.TopStart),
        ) {
            Text(
                text = book.format.display,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
            )
        }

        if (book.favorite) {
            Icon(
                imageVector = Icons.Filled.Star,
                contentDescription = "已收藏",
                tint = Color(0xFFFFD37A),
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).width(17.dp).height(17.dp),
            )
        }

        if (book.progress > 0.005f) {
            LinearProgressIndicator(
                progress = { book.progress },
                color = Color(0xFFF3D6A4),
                trackColor = Color.Black.copy(alpha = 0.24f),
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp),
                drawStopIndicator = {},
            )
        }
    }
}

@Composable
private fun PlaceholderCover(book: Book) {
    Column(
        modifier = Modifier.fillMaxSize().padding(15.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = book.format.display,
            color = Color.White.copy(alpha = 0.68f),
            fontSize = 10.sp,
            letterSpacing = 1.4.sp,
            fontWeight = FontWeight.Medium,
        )
        Column {
            Box(
                Modifier
                    .width(24.dp)
                    .height(2.dp)
                    .background(Color.White.copy(alpha = 0.5f))
            )
            Spacer(Modifier.height(9.dp))
            Text(
                text = book.title,
                color = Color.White,
                fontFamily = FontFamily.Serif,
                fontSize = 19.sp,
                lineHeight = 25.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = "Dokusho · 离线书房",
            color = Color.White.copy(alpha = 0.5f),
            fontSize = 9.sp,
            letterSpacing = 0.6.sp,
        )
    }
}

fun coverGradient(book: Book): Brush {
    val (a, b, c) = when (book.format) {
        BookFormat.EPUB -> Triple(Color(0xFF315E52), Color(0xFF1E3D35), Color(0xFF0F2620))
        BookFormat.PDF -> Triple(Color(0xFF8D4D3A), Color(0xFF603025), Color(0xFF351812))
        BookFormat.TXT -> Triple(Color(0xFF4E6177), Color(0xFF344355), Color(0xFF1C2733))
        BookFormat.MOBI, BookFormat.AZW3 -> Triple(Color(0xFF8A6331), Color(0xFF5C3F1D), Color(0xFF33220F))
        BookFormat.FB2 -> Triple(Color(0xFF655078), Color(0xFF433251), Color(0xFF251A2E))
        BookFormat.CBZ, BookFormat.CBR -> Triple(Color(0xFF7A4550), Color(0xFF4F2932), Color(0xFF2A1319))
        BookFormat.DOCX -> Triple(Color(0xFF3D5F82), Color(0xFF29425C), Color(0xFF162636))
        BookFormat.HTML -> Triple(Color(0xFF5A6B4B), Color(0xFF3B4A31), Color(0xFF1F2A19))
        BookFormat.MARKDOWN -> Triple(Color(0xFF4E6A60), Color(0xFF334840), Color(0xFF1B2823))
        BookFormat.UNKNOWN -> Triple(Color(0xFF5A5A55), Color(0xFF3A3A36), Color(0xFF1F1F1D))
    }
    return Brush.linearGradient(listOf(a, b, c))
}
