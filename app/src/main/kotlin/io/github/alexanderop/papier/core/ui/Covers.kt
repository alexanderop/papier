package io.github.alexanderop.papier.core.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import io.github.alexanderop.papier.core.coverKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** The pictures on the phone (`Model.covers`). The root provides it, the way a theme is provided. */
val LocalCovers = compositionLocalOf { emptySet<String>() }

/** A few screens of covers, counted in kilobytes. */
private val memory = object : LruCache<String, ImageBitmap>(48 * 1024) {
    override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4 / 1024
}

private fun load(context: Context, key: String, width: Int): ImageBitmap? {
    val file = listOf(File(context.filesDir, "covers"), File(context.cacheDir, "covers")).map { File(it, key) }.firstOrNull { it.isFile } ?: return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    // Half as long as it is still at least as wide as it is drawn.
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= width) sample *= 2
    return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
}

/** The picture [cover] names, or its small form while the large one is on its way. Null: draw the title instead. */
@Composable
fun coverBitmap(cover: String?, width: Int): ImageBitmap? {
    val here = LocalCovers.current
    val key = cover?.let { listOf(coverKey(it), coverKey(it.replace("-L.jpg", "-M.jpg"))).firstOrNull { one -> one in here } }
    val context = LocalContext.current
    // Remembered sizes in steps, so a cover that grows a little is not read again.
    val step = when { width <= 200 -> 200; width <= 500 -> 500; else -> 1000 }
    val bitmap by produceState(key?.let { memory["$it@$step"] }, key, step) {
        value = key?.let { memory["$it@$step"] ?: withContext(Dispatchers.IO) { load(context, it, step) }?.also { bitmap -> memory.put("$key@$step", bitmap) } }
    }
    return bitmap
}

/** Cloth bindings: a ground, and an ink that reads on it. */
private val Cloths = listOf(
    Color(0xFF2F4858) to Color(0xFFF2E8CF), Color(0xFF7A2E2E) to Color(0xFFF7E3C8), Color(0xFF2D5A45) to Color(0xFFEAF2D7), Color(0xFF5B3F76) to Color(0xFFF1E4FF),
    Color(0xFFC08A2B) to Color(0xFF241703), Color(0xFF1F5F73) to Color(0xFFE0F5F7), Color(0xFF8C4A5E) to Color(0xFFFFE9E4), Color(0xFF4A4E57) to Color(0xFFF1F1EC),
)

/**
 * A book: its cover, or a cloth binding with the title set on it, the same colour every time. Decorative: the title
 * stands beside it as text wherever it is used.
 */
@Composable
fun BookCover(title: String, author: String, cover: String?, modifier: Modifier = Modifier) {
    var width by remember { mutableIntStateOf(0) }
    Box(modifier.aspectRatio(BOOK_RATIO).onSizeChanged { width = it.width }) {
        val bitmap = if (width > 0) coverBitmap(cover, width) else null
        // A square or a narrow cover keeps its shape and stands on the shelf like the others, with nothing cut off.
        val shape = bitmap?.let { (it.width.toFloat() / it.height).coerceIn(0.5f, 1.1f) } ?: BOOK_RATIO
        Box(Modifier.align(Alignment.BottomCenter).aspectRatio(shape, matchHeightConstraintsFirst = shape < BOOK_RATIO).clip(BookShape)) {
            if (bitmap != null) Image(bitmap, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else Cloth(title, author, Modifier.fillMaxSize())
            // An edge and the fold of the spine, so a white cover does not run into a light one beside it.
            Box(Modifier.fillMaxSize().border(1.dp, Color.White.copy(alpha = 0.10f), BookShape))
            Box(Modifier.align(Alignment.CenterStart).padding(start = 3.dp).fillMaxHeight().width(1.dp).background(Color.Black.copy(alpha = 0.22f)))
        }
    }
}

private const val TITLE_SIZE = 13f
private const val SMALLEST_TITLE = 6f
private const val BOOK_RATIO = 2f / 3f
private val BookShape = RoundedCornerShape(topStart = 3.dp, bottomStart = 3.dp, topEnd = 7.dp, bottomEnd = 7.dp)

/** The title set on cloth. Drawn, not laid out: it is a picture, sized by the book and not by the phone's font size. */
@Composable
private fun Cloth(title: String, author: String, modifier: Modifier) {
    val (ground, ink) = Cloths[Math.floorMod((title + author).hashCode(), Cloths.size)]
    val measurer = rememberTextMeasurer()
    Spacer(modifier.drawWithCache {
        val unit = size.width / 100f
        fun text(value: Float) = (value * unit).toSp()
        val room = (77 * unit).toInt().coerceAtLeast(1)
        fun style(value: Float) = TextStyle(ink, text(value), FontWeight.Bold, fontFamily = FontFamily.Serif, lineHeight = text(value * 1.2f))
        // A long word makes the letters smaller. It is never broken in two.
        val widest = title.split(' ').maxOf { measurer.measure(it, style(TITLE_SIZE), softWrap = false).size.width }.coerceAtLeast(1)
        val name = measurer.measure(title, style((TITLE_SIZE * room / widest * 0.98f).coerceIn(SMALLEST_TITLE, TITLE_SIZE)), TextOverflow.Ellipsis, maxLines = 5, constraints = Constraints(maxWidth = room))
        val by = measurer.measure(author, TextStyle(ink.copy(alpha = 0.85f), text(8f), lineHeight = text(10f)), TextOverflow.Ellipsis, maxLines = 2, constraints = Constraints(maxWidth = room))
        onDrawBehind {
            drawRect(ground)
            drawRect(Color.Black.copy(alpha = 0.18f), size = Size(7 * unit, size.height))
            drawText(name, topLeft = Offset(15 * unit, 13 * unit))
            drawRect(ink.copy(alpha = 0.7f), Offset(15 * unit, 20 * unit + name.size.height), Size(22 * unit, 1.6f * unit))
            drawText(by, topLeft = Offset(15 * unit, size.height - 10 * unit - by.size.height))
        }
    })
}
