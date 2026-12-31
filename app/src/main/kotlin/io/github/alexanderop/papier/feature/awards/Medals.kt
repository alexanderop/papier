package io.github.alexanderop.papier.feature.awards

import io.github.alexanderop.papier.core.Book
import io.github.alexanderop.papier.core.Format
import io.github.alexanderop.papier.core.NoteKind
import io.github.alexanderop.papier.feature.reading.longestStreak
import io.github.alexanderop.papier.feature.reading.readingDays
import io.github.alexanderop.papier.feature.stats.finished
import io.github.alexanderop.papier.feature.stats.lengthOf
import io.github.alexanderop.papier.feature.stats.undatedPages

/** A medal is read off the library each time, never saved: deleting a wrong entry takes back what it earned. */
data class Medal(val id: String, val title: String, val how: String, val have: Int, val need: Int) {
    val earned: Boolean get() = have >= need
    val fraction: Float get() = (have.toFloat() / need).coerceIn(0f, 1f)
}

fun medals(books: List<Book>): List<Medal> {
    val done = finished(books)
    val days = readingDays(books)
    val streak = longestStreak(days.keys)
    val pages = days.values.sumOf { it.pages } + done.sumOf(::undatedPages)
    val hours = (days.values.sumOf { it.seconds } / 3600).toInt()
    return listOf(
        Medal("first", "First chapter", "Finish your first book", done.size, 1),
        Medal("ten", "Full shelf", "Finish 10 books", done.size, 10),
        Medal("fifty", "Bookcase", "Finish 50 books", done.size, 50),
        Medal("hundred", "Library", "Finish 100 books", done.size, 100),
        Medal("week", "Seven evenings", "Read 7 days in a row", streak, 7),
        Medal("month", "Habit", "Read 30 days in a row", streak, 30),
        Medal("thousand", "Thousand pages", "Read 1,000 pages", pages, 1_000),
        Medal("tenthousand", "Paper mill", "Read 10,000 pages", pages, 10_000),
        Medal("brick", "Doorstop", "Finish a book of 800 pages", done.filter { it.book.edition.format != Format.AUDIO }.maxOfOrNull { lengthOf(it) ?: 0 } ?: 0, 800),
        Medal("sprint", "Page turner", "Read 150 pages in a day", days.values.maxOfOrNull { it.pages } ?: 0, 150),
        Medal("hours", "Quiet hours", "Read for 50 hours", hours, 50),
        Medal("again", "Old friend", "Finish a book a second time", done.groupingBy { it.book.id }.eachCount().values.maxOrNull() ?: 0, 2),
        Medal("authors", "Well travelled", "Finish books by 25 authors", done.flatMap { it.book.authors.take(1) }.distinct().size, 25),
        Medal("quotes", "Collector", "Keep 25 quotes", books.sumOf { book -> book.notes.count { it.kind == NoteKind.QUOTE } }, 25),
    )
}
