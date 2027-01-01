package io.github.alexanderop.papier.feature.stats

import io.github.alexanderop.papier.core.Book
import io.github.alexanderop.papier.core.BookKind
import io.github.alexanderop.papier.core.countsForYearGoal
import io.github.alexanderop.papier.core.readingKind
import io.github.alexanderop.papier.core.Format
import io.github.alexanderop.papier.core.Outcome
import io.github.alexanderop.papier.core.Reading
import io.github.alexanderop.papier.core.author
import io.github.alexanderop.papier.core.counted
import io.github.alexanderop.papier.core.durationText
import io.github.alexanderop.papier.core.parseDay
import io.github.alexanderop.papier.core.plusDays
import io.github.alexanderop.papier.core.mondayOf
import io.github.alexanderop.papier.core.starsText
import io.github.alexanderop.papier.feature.reading.DayRead
import io.github.alexanderop.papier.feature.reading.longestStreak
import io.github.alexanderop.papier.feature.reading.readingDays
import java.time.temporal.ChronoUnit

/** One finished reading with its book. A book read twice in a year counts twice: it was read twice. */
data class Finished(val book: Book, val reading: Reading)

fun finished(books: List<Book>): List<Finished> =
    books.flatMap { book -> book.readings.filter { it.outcome == Outcome.FINISHED }.map { Finished(book, it) } }
        .sortedByDescending { it.reading.ended.orEmpty() }

/** One bar of the year: a month, or a whole year when every year is shown. */
data class Bar(val label: String, val name: String, val books: Int, val pages: Int, val manga: Int = 0, val comics: Int = 0)

data class Named(val name: String, val count: Int)

data class Stats(
    /** Null: all years together. */
    val year: Int?,
    val finished: List<Finished>,
    val pages: Int,
    val seconds: Long,
    val activeDays: Int,
    val longestStreak: Int,
    val bars: List<Bar>,
    /** In half stars; null without a rating. */
    val averageRating: Double?,
    /** How many finished readings have 1 to 5 stars, a half star rounded up. */
    val ratings: List<Int>,
    val longest: Finished?,
    val fastest: Pair<Finished, Int>?,
    val authors: List<Named>,
    val subjects: List<Named>,
    val formats: List<Named>,
) {
    val empty: Boolean get() = finished.isEmpty() && activeDays == 0
    val booksFinished: Int get() = finished.count { it.book.countsForYearGoal }
    val mangaFinished: Int get() = finished.count { it.book.readingKind == BookKind.MANGA }
    val comicsFinished: Int get() = finished.count { it.book.readingKind == BookKind.COMIC }
}

private val MONTHS = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")

private fun yearOf(day: String?): Int? = day?.take(4)?.toIntOrNull()

/** Every year something was read in, newest first, and always the one it is now. */
fun years(books: List<Book>, today: String): List<Int> =
    (listOfNotNull(yearOf(today)) + readingDays(books).keys.mapNotNull(::yearOf) + finished(books).mapNotNull { yearOf(it.reading.ended) })
        .distinct().sortedDescending()

fun statsOf(books: List<Book>, year: Int?): Stats {
    val done = finished(books).filter { year == null || yearOf(it.reading.ended) == year }
    val days = readingDays(books).filterKeys { year == null || yearOf(it) == year }
    val rated = done.mapNotNull { it.reading.rating }
    fun bar(label: String, name: String, matches: (String) -> Boolean): Bar {
        val completed = done.filter { it.reading.ended?.let(matches) == true }
        return Bar(label, name, completed.count { it.book.countsForYearGoal },
            days.filterKeys(matches).values.sumOf { it.pages },
            completed.count { it.book.readingKind == BookKind.MANGA },
            completed.count { it.book.readingKind == BookKind.COMIC })
    }
    val bars = if (year != null) MONTHS.mapIndexed { index, name ->
        val prefix = "$year-${(index + 1).toString().padStart(2, '0')}"
        bar(name.take(1), name) { it.startsWith(prefix) }
    } else (days.keys.mapNotNull(::yearOf) + done.mapNotNull { yearOf(it.reading.ended) }).distinct().sorted().takeLast(MAX_YEAR_BARS).map { one ->
        bar("'${(one % 100).toString().padStart(2, '0')}", "$one") { yearOf(it) == one }
    }
    fun ranked(names: List<String>, most: Int) =
        names.groupingBy { it }.eachCount().map { Named(it.key, it.value) }.sortedWith(compareByDescending<Named> { it.count }.thenBy { it.name }).take(most)
    return Stats(
        year = year,
        finished = done,
        pages = days.values.sumOf { it.pages } + done.sumOf(::undatedPages),
        seconds = days.values.sumOf { it.seconds },
        activeDays = days.size,
        longestStreak = longestStreak(days.keys),
        bars = bars,
        averageRating = rated.takeIf { it.isNotEmpty() }?.average(),
        ratings = (1..5).map { stars -> rated.count { (it + 1) / 2 == stars } },
        longest = done.filter { it.book.edition.format != Format.AUDIO && lengthOf(it) != null }.maxByOrNull { lengthOf(it) ?: 0 },
        fastest = done.mapNotNull { one -> daysTaken(one.reading)?.let { one to it } }.minByOrNull { it.second },
        authors = ranked(done.flatMap { it.book.authors.distinct() }, TOP),
        subjects = ranked(done.flatMap { it.book.subjects.distinct() }, TOP),
        formats = ranked(done.map { it.book.edition.format.label }, Format.entries.size),
    )
}

private const val TOP = 5
private const val MAX_YEAR_BARS = 12

/** The length it had when it was read. */
fun lengthOf(finished: Finished): Int? = finished.reading.length ?: finished.book.edition.length

/** Pages without either an entry or a finish date count only in the all-time total. Dated completions are in readingDays. */
fun undatedPages(finished: Finished): Int =
    if (finished.reading.entries.isNotEmpty() || finished.reading.ended?.let(::parseDay) != null || finished.book.edition.format == Format.AUDIO) 0 else lengthOf(finished) ?: 0

/** First to last day, both counted; null when one of them is not known. */
fun daysTaken(reading: Reading): Int? {
    val from = reading.started?.let(::parseDay) ?: return null
    val to = reading.ended?.let(::parseDay) ?: return null
    return (ChronoUnit.DAYS.between(from, to) + 1).toInt().takeIf { it > 0 }
}

/** The books finished in the year of [today] against the goal, and where an even pace would be. */
data class YearProgress(val done: Int, val goal: Int, val expected: Int) {
    val fraction: Float get() = (done.toFloat() / goal.coerceAtLeast(1)).coerceIn(0f, 1f)
    val text: String
        get() = when {
            done >= goal -> "Goal reached"
            done > expected -> "${counted(done - expected, "book")} ahead"
            done == expected -> "Right on pace"
            else -> "${counted(expected - done, "book")} behind"
        }
}

fun yearProgress(books: List<Book>, goal: Int?, today: String): YearProgress? {
    if (goal == null) return null
    val date = parseDay(today) ?: return null
    val done = finished(books).count { it.book.countsForYearGoal && yearOf(it.reading.ended) == date.year }
    return YearProgress(done, goal, goal * date.dayOfYear / date.lengthOfYear())
}

data class WeekDay(val day: String, val letter: String, val read: DayRead)

/** Monday to Sunday of the week [today] is in. */
fun week(books: List<Book>, today: String): List<WeekDay> {
    val days = readingDays(books)
    val monday = mondayOf(today)
    return "MTWTFSS".mapIndexed { index, letter -> plusDays(monday, index.toLong()).let { WeekDay(it, letter.toString(), days[it] ?: DayRead()) } }
}

/** One square of the calendar. [level]: 0 nothing, 1 to 4 against the busiest days of the year. */
data class Square(val day: String, val level: Int, val read: DayRead)

/** The year in columns of Monday to Sunday; null where a week reaches into another year or into the future. */
fun calendar(books: List<Book>, year: Int, today: String): List<List<Square?>> {
    val days = readingDays(books).filterKeys { yearOf(it) == year }
    // Minutes and pages on one scale: about a page a minute and a half, only to shade a square.
    fun weight(read: DayRead) = maxOf(read.pages.toDouble(), read.seconds / 90.0)
    val top = days.values.map(::weight).sorted().let { if (it.isEmpty()) 1.0 else it[(it.size * 9) / 10].coerceAtLeast(1.0) }
    var monday = mondayOf("$year-01-01")
    val last = minOf("$year-12-31", today)
    return buildList {
        while (monday <= last) {
            add((0L..6L).map { offset ->
                val day = plusDays(monday, offset)
                if (yearOf(day) != year || day > last) null
                else days[day].let { read -> Square(day, if (read == null) 0 else (weight(read) / top * 4).toInt().coerceIn(1, 4), read ?: DayRead()) }
            })
            monday = plusDays(monday, 7)
        }
    }
}

/** A year in words, to send to a friend. Only what was read, never what was quoted or noted. */
fun recapText(stats: Stats): String = buildList {
    add(if (stats.year == null) "My reading so far" else "My ${stats.year} in books")
    add("")
    add("${counted(stats.booksFinished, "book")} finished")
    if (stats.mangaFinished > 0) add("${counted(stats.mangaFinished, "manga volume")} finished")
    if (stats.comicsFinished > 0) add("${counted(stats.comicsFinished, "comic")} finished")
    if (stats.pages > 0) add("${counted(stats.pages, "page")} read")
    if (stats.seconds >= 60) add("${durationText(stats.seconds)} with a book")
    if (stats.longestStreak > 1) add("Longest streak: ${counted(stats.longestStreak, "day")}")
    stats.authors.firstOrNull()?.takeIf { it.count > 1 }?.let { add("Most read: ${it.name}") }
    val best = favourites(stats)
    if (best.isNotEmpty()) {
        add("")
        add("Favourites")
        for (one in best) add("${one.book.title}${one.book.author.let { if (it.isEmpty()) "" else " by $it" }}, ${starsText(one.reading.rating ?: 0)} of 5 stars")
    }
}.joinToString("\n")

/** The best rated, four stars and up; of two alike the later one. */
fun favourites(stats: Stats): List<Finished> =
    stats.finished.filter { (it.reading.rating ?: 0) >= 8 }.sortedByDescending { it.reading.rating }.distinctBy { it.book.id }.take(5)
