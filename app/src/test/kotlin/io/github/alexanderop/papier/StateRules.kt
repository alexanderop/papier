package io.github.alexanderop.papier

import io.github.alexanderop.papier.app.state.AppState
import io.github.alexanderop.papier.core.*
import io.github.alexanderop.papier.feature.reading.MAX_DAILY_GOAL
import io.github.alexanderop.papier.feature.reading.MAX_YEARLY_GOAL
import org.junit.Assert.assertTrue

/** What always holds for a saved library. The random walk checks it after every Msg, and `repaired` has to establish it. */
fun assertRules(state: AppState) {
    fun rule(name: String, holds: Boolean) = assertTrue("broken rule: $name", holds)
    fun <T> unique(all: List<T>) = all.toSet().size == all.size
    val collections = state.collections.map { it.id }.toSet()
    val volumes = state.books.mapNotNull { it.volume }
    rule("volume numbers identify one book per series", unique(volumes.map { it.group to it.number }))
    rule("volumes have a series and number", volumes.all { it.group.isNotBlank() && it.name.isNotBlank() && it.number in 1..MAX_VOLUMES })
    rule("book ids are unique", unique(state.books.map { it.id }))
    rule("collection ids and names are unique", unique(state.collections.map { it.id }) && unique(state.collections.map { it.name.lowercase() }))
    rule("a session belongs to a book that is being read", state.session == null || state.books.any { it.id == state.session?.bookId && it.shelf == Shelf.READING })
    rule("each card is on Today once", unique(state.today.map { it.kind }))
    rule("a pile has each ISBN once", unique(state.pile.map { it.isbn }) && state.pile.all { isbn13(it.isbn) == it.isbn })
    rule("goals are in range", state.goals.daily?.let { it in 1..MAX_DAILY_GOAL } != false && state.goals.yearly?.let { it in 1..MAX_YEARLY_GOAL } != false)
    for (book in state.books) {
        rule("${book.id} has a title", book.title.isNotBlank())
        rule("${book.id}'s collections exist, once each", collections.containsAll(book.collections) && unique(book.collections))
        rule("${book.id}'s ISBN is valid", book.edition.isbn == null || isbn13(book.edition.isbn!!) == book.edition.isbn)
        rule("${book.id}'s length is sensible", book.edition.length?.let { it in 1..MAX_LENGTH } != false)
        rule("only the last reading of ${book.id} is open", book.readings.dropLast(1).all { it.outcome != null })
        rule("notes of ${book.id} have text", book.notes.all { it.text.isNotBlank() } && unique(book.notes.map { it.id }))
        rule("only quotes have valid repetition intervals", book.notes.all { note ->
            note.repetition == null || note.kind == NoteKind.QUOTE && note.repetition.valid()
        })
        for (reading in book.readings) {
            rule("an open reading has no end", reading.outcome != null || reading.ended == null)
            rule("an ended reading is not paused", reading.outcome == null || !reading.paused)
            rule("a reading starts before it ends", reading.started == null || reading.ended == null || reading.started!! <= reading.ended!!)
            rule("a rating has 1 to 10 half stars", reading.rating?.let { it in 1..10 } != false)
            rule("entries have real days and positions", unique(reading.entries.map { it.id }) && reading.entries.all { parseDay(it.day) != null && it.position in 0..MAX_LENGTH && it.seconds in 0..MAX_SECONDS })
        }
    }
}
