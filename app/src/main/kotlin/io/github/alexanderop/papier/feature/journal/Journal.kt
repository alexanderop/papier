package io.github.alexanderop.papier.feature.journal

import io.github.alexanderop.papier.core.Book
import io.github.alexanderop.papier.core.Entry
import io.github.alexanderop.papier.core.Note
import io.github.alexanderop.papier.core.NoteKind
import io.github.alexanderop.papier.core.Outcome
import io.github.alexanderop.papier.core.Reading
import io.github.alexanderop.papier.feature.reading.entryOrder
import io.github.alexanderop.papier.feature.reading.steps

data class BookNote(val book: Book, val note: Note)

/** Every quote and note, newest first, that has all words of [query] in it, its book's title or its author. */
fun notes(books: List<Book>, query: String, kind: NoteKind?): List<BookNote> {
    val words = query.lowercase().split(' ').filter { it.isNotBlank() }
    return books.flatMap { book -> book.notes.map { BookNote(book, it) } }
        .filter { kind == null || it.note.kind == kind }
        .filter { one -> (listOf(one.note.text, one.book.title) + one.book.authors).joinToString(" ").lowercase().let { text -> words.all { it in text } } }
        .sortedWith(compareByDescending<BookNote> { it.note.at }.thenBy { it.note.id })
}

/** The quote of the day: the same all day, another one tomorrow. */
fun quoteOfTheDay(books: List<Book>, today: String): BookNote? {
    val quotes = notes(books, "", NoteKind.QUOTE).sortedBy { it.note.id }
    return if (quotes.isEmpty()) null else quotes[Math.floorMod(today.filter(Char::isDigit).toInt() * 31, quotes.size)]
}

sealed interface Event {
    val book: Book
    val day: String

    data class Read(override val book: Book, val reading: Reading, val entry: Entry, val from: Int) : Event {
        override val day get() = entry.day
    }

    data class Ended(override val book: Book, val reading: Reading, override val day: String) : Event {
        val finished: Boolean get() = reading.outcome == Outcome.FINISHED
    }
}

/** What happened, newest day first. Within a day the end of a book comes after the pages that led to it. */
fun timeline(books: List<Book>): List<Pair<String, List<Event>>> {
    val events = books.flatMap { book ->
        book.readings.flatMap { reading ->
            steps(reading).sortedWith(compareBy(entryOrder) { it.entry }).map { Event.Read(book, reading, it.entry, it.from) } +
                listOfNotNull(reading.ended?.let { Event.Ended(book, reading, it) })
        }
    }
    return events.groupBy { it.day }.toSortedMap(reverseOrder())
        .map { (day, all) -> day to all.sortedByDescending { if (it is Event.Read) it.entry.at else Long.MAX_VALUE } }
}
