package io.github.alexanderop.papier.feature.stats.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import io.github.alexanderop.papier.core.Accent
import io.github.alexanderop.papier.core.author
import io.github.alexanderop.papier.core.coverKey
import io.github.alexanderop.papier.core.durationText
import io.github.alexanderop.papier.core.grouped
import io.github.alexanderop.papier.core.counted
import io.github.alexanderop.papier.feature.stats.Stats
import io.github.alexanderop.papier.feature.stats.favourites
import java.io.File

private const val WIDTH = 1080
private const val HEIGHT = 1350
private const val PAD = 72f
private const val COLUMNS = 6
private const val COVERS = 18

/** The year as a picture for a chat or a story: the figures, the favourites and the covers. Nothing noted or quoted. */
fun recapPicture(context: Context, stats: Stats, accent: Accent): Bitmap {
    val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val ink = 0xFFF4F5F7.toInt()
    val dim = 0xFFA4ABB7.toInt()
    val loud = accent.color.toInt()
    fun text(text: String, x: Float, y: Float, size: Float, color: Int, bold: Boolean = false, serif: Boolean = false, room: Float = WIDTH - PAD - x) {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            typeface = Typeface.create(if (serif) Typeface.SERIF else Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL)
        }
        canvas.drawText(TextUtils.ellipsize(text, paint, room, TextUtils.TruncateAt.END).toString(), x, y, paint)
    }
    canvas.drawColor(0xFF0B0C0E.toInt())
    text("PAPIER", PAD, 106f, 30f, loud, bold = true)
    text(stats.year?.let { "My $it in books" } ?: "My reading so far", PAD, 212f, 78f, ink, bold = true, serif = true)
    val figures = listOf(
        "${stats.booksFinished}" to if (stats.booksFinished == 1) "book" else "books",
        grouped(stats.pages) to if (stats.pages == 1) "page" else "pages",
        if (stats.seconds >= 3600) durationText(stats.seconds / 3600 * 3600) to "with a book" else "${stats.longestStreak}" to if (stats.longestStreak == 1) "day streak" else "days streak",
    )
    figures.forEachIndexed { index, (value, label) ->
        val x = PAD + index * 320f
        text(value, x, 340f, 68f, loud, bold = true, room = 300f)
        text(label, x, 386f, 32f, dim)
    }
    var y = 480f
    if (stats.mangaFinished > 0 || stats.comicsFinished > 0) {
        text("${counted(stats.mangaFinished, "manga volume")} · ${counted(stats.comicsFinished, "comic")}", PAD, 448f, 30f, dim)
        y += 42f
    }
    val best = favourites(stats).take(3)
    if (best.isNotEmpty()) {
        text("FAVOURITES", PAD, y, 26f, dim, bold = true)
        for (one in best) {
            y += 58f
            val stars = one.reading.rating ?: 0
            text("★".repeat(stars / 2) + if (stars % 2 == 1) "½" else "", PAD, y, 32f, loud)
            text(one.book.title + if (one.book.author.isEmpty()) "" else ", ${one.book.author}", PAD + 200f, y, 36f, ink)
        }
        y += 84f
    }
    val gap = 18f
    val width = (WIDTH - 2 * PAD - gap * (COLUMNS - 1)) / COLUMNS
    val height = width * 1.5f
    val fit = (((HEIGHT - 110 - y + gap) / (height + gap)).toInt() * COLUMNS).coerceIn(0, COVERS)
    stats.finished.distinctBy { it.book.id }.take(fit).forEachIndexed { index, one ->
        val left = PAD + index % COLUMNS * (width + gap)
        val top = y + index / COLUMNS * (height + gap)
        val frame = RectF(left, top, left + width, top + height)
        val cover = one.book.edition.cover?.let { File(File(context.filesDir, "covers"), coverKey(it)) }?.takeIf { it.isFile }?.let { BitmapFactory.decodeFile(it.path) }
        canvas.save()
        // Its own shape, standing on the shelf like the others.
        val scale = cover?.let { minOf(width / it.width, height / it.height) } ?: 1f
        val book = if (cover == null) frame else RectF(frame.centerX() - cover.width * scale / 2, frame.bottom - cover.height * scale, frame.centerX() + cover.width * scale / 2, frame.bottom)
        canvas.clipPath(Path().apply { addRoundRect(book, 8f, 8f, Path.Direction.CW) })
        if (cover != null) {
            canvas.drawBitmap(cover, null, book, Paint(Paint.FILTER_BITMAP_FLAG))
            cover.recycle()
        } else {
            canvas.drawColor(0xFF2F4858.toInt())
            text(one.book.title, left + 14f, top + 44f, 22f, 0xFFF2E8CF.toInt(), bold = true, serif = true, room = width - 28f)
        }
        canvas.restore()
    }
    text("Kept with Papier", PAD, HEIGHT - 52f, 26f, dim)
    return bitmap
}
