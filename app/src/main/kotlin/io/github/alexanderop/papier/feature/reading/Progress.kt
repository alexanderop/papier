package io.github.alexanderop.papier.feature.reading

import io.github.alexanderop.papier.core.MAX_SECONDS
import io.github.alexanderop.papier.core.Book
import io.github.alexanderop.papier.core.Entry
import io.github.alexanderop.papier.core.Format
import io.github.alexanderop.papier.core.Reading
import io.github.alexanderop.papier.core.counted
import io.github.alexanderop.papier.core.current
import io.github.alexanderop.papier.core.plusDays
import kotlin.math.ceil
import kotlin.math.roundToInt

/** An entry with where it started: the position of the entry before it. Never saved, so a correction moves both ends. */
data class ReadStep(val entry: Entry, val from: Int) {
    /** Going back to reread a chapter is not negative reading. */
    val read: Int get() = maxOf(0, entry.position - from)
}

/** The order entries count in: by day, then by when they were logged. Yesterday logged today still comes before today. */
val entryOrder: Comparator<Entry> = compareBy({ it.day }, { it.at }, { it.id })

/** The entries of [reading], oldest first, each with where it started. */
fun steps(reading: Reading): List<ReadStep> {
    var from = 0
    return reading.entries.sortedWith(entryOrder).map { entry -> ReadStep(entry, from).also { from = entry.position } }
}

/** Where the reader is, 0 before the first entry. */
fun position(reading: Reading): Int = reading.entries.maxWithOrNull(entryOrder)?.position ?: 0

/** How far, 0 to 1; null when the length is not known. */
fun fraction(position: Int, length: Int?): Float? =
    if (length == null || length <= 0) null else (position.toFloat() / length).coerceIn(0f, 1f)

/** "38%". The last percent waits for the last page: 99.7 % is not done. */
fun percentText(fraction: Float): String = "${percentOf(fraction)}%"

fun percentOf(fraction: Float): Int = if (fraction >= 1f) 100 else (fraction * 100).toInt().coerceIn(0, 99)

/** The position [percent] of the way through. */
fun positionAt(percent: Int, length: Int): Int = (length * percent.coerceIn(0, 100) / 100.0).roundToInt()

/** "Page 120 of 320 · 37%", "Page 120", "1 h 5 min of 9 h · 12%". */
fun progressText(book: Book): String? {
    val reading = book.current ?: return null
    val at = position(reading)
    val length = book.edition.length
    val share = fraction(at, length)?.let { " · ${percentText(it)}" }.orEmpty()
    val of = length?.let { " of ${if (book.edition.format == Format.AUDIO) minutesText(it) else it.toString()}" }.orEmpty()
    return (if (book.edition.format == Format.AUDIO) minutesText(at) else "Page $at") + of + share
}

/** "1 h 5 min" for 65 minutes of an audiobook. */
fun minutesText(minutes: Int): String = when {
    minutes < 60 -> "$minutes min"
    minutes % 60 == 0 -> "${minutes / 60} h"
    else -> "${minutes / 60} h ${minutes % 60} min"
}

/** "320 pages" or "9 h 10 min", "about" while it is the usual length of the work and not of this edition. */
fun lengthText(length: Int, format: Format): String =
    if (format == Format.AUDIO) minutesText(length) else counted(length, format.unit)

/** The days of a pace: long enough for a weekend reader, short enough to follow a holiday. */
private const val PACE_DAYS = 14L

/**
 * Days left at the pace of the last two weeks, counting the days without reading too. Null without a length, without
 * reading in that time, or when the book is through.
 */
fun daysLeft(book: Book, today: String): Int? {
    val reading = book.current ?: return null
    val left = (book.edition.length ?: return null) - position(reading)
    if (left <= 0) return null
    val since = plusDays(today, -PACE_DAYS + 1)
    val read = steps(reading).filter { it.entry.day in since..today }.sumOf { it.read }
    if (read == 0) return null
    val first = maxOf(since, reading.started ?: since)
    val days = generateSequence(first) { plusDays(it, 1) }.takeWhile { it <= today }.take(PACE_DAYS.toInt()).count().coerceAtLeast(1)
    return ceil(left / (read.toDouble() / days)).toInt()
}

/** The one session that can run. It is saved, so it goes on when the phone ends the app. */
@kotlinx.serialization.Serializable
data class Session(
    val bookId: String,
    /** When it last started to run; null while it is paused. */
    val since: Long?,
    /** Milliseconds from before that. */
    val before: Long = 0,
)

/** How long [session] has run, in seconds. A clock set back does not make it negative. */
fun elapsed(session: Session, now: Long): Long =
    ((session.before + (session.since?.let { maxOf(0, now - it) } ?: 0)) / 1000).coerceIn(0, MAX_SECONDS.toLong())
