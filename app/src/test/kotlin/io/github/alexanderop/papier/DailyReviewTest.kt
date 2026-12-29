package io.github.alexanderop.papier

import io.github.alexanderop.papier.app.elm.*
import io.github.alexanderop.papier.app.state.*
import io.github.alexanderop.papier.core.*
import io.github.alexanderop.papier.feature.journal.*
import org.junit.Assert.*
import org.junit.Test

class DailyReviewTest {
    private val book = aBook().copy(notes =
        (1..7).map { Note("quote-$it", NoteKind.QUOTE, "Line $it", it, NOW + it) } +
            Note("note", NoteKind.NOTE, "Personal thought", 1, NOW))
    private val state = AppState(books = listOf(book))

    @Test fun `daily review is capped at five and persists each rating with no duplicate taps`() {
        val step = stepOf(state).send(Msg.Nav.Open(Page.DailyReview))
        assertEquals(5, dailyReview(step.state.books, TODAY).remaining.size)
        val choice = Msg.Notes.Review("b", "quote-1", TODAY, ReviewChoice.AGAIN)
        val rated = step.send(choice)
        assertEquals(QuoteRepetition(TODAY, 1), rated.book("b").notes.first().repetition)
        assertEquals(1, dailyReview(rated.state.books, TODAY).done)
        assertIgnored(rated, choice)
        val completed = (2..5).fold(rated) { at, i ->
            at.send(Msg.Notes.Review("b", "quote-$i", TODAY, ReviewChoice.REMEMBERED))
        }
        val today = dailyReview(completed.state.books, TODAY)
        assertEquals(5, today.done)
        assertTrue(today.remaining.isEmpty())
        assertEquals(Loaded.Ok(completed.state), loadState(encodeState(completed.state)))
        val tomorrow = dailyReview(completed.state.books, plusDays(TODAY, 1))
        assertEquals(listOf("quote-1", "quote-6", "quote-7"), tomorrow.remaining.map { it.note.id })
    }

    @Test fun `rating schedules increasing bounded intervals and stale changes are refused`() {
        val step = stepOf(state)
        val msg = Msg.Notes.Review("b", "quote-1", TODAY, ReviewChoice.LATER)
        assertIgnored(step, msg)
        val review = step.send(Msg.Nav.Open(Page.DailyReview))
        assertIgnored(review, msg.copy(day = YESTERDAY))
        assertIgnored(review, msg.copy(note = "note"))
        val rated = review.send(msg)
        assertEquals(3, rated.book("b").notes.first().repetition?.intervalDays)
        val first = rateQuote(null, TODAY, ReviewChoice.REMEMBERED)
        assertEquals(7, first.intervalDays)
        assertEquals(14, rateQuote(first, TODAY, ReviewChoice.REMEMBERED).intervalDays)
        assertEquals(90, rateQuote(QuoteRepetition(TODAY, 90), TODAY, ReviewChoice.REMEMBERED).intervalDays)
        assertEquals(book, rated.act().book("b"))
        val edited = rated.send(Msg.Notes.Save("b", "quote-1", NoteKind.QUOTE, "Changed", 1))
        assertNull(edited.book("b").notes.first().repetition)
    }

    @Test fun `version two remains readable and malformed review progress is repaired`() {
        val old = """{"app":"papier","version":2,"books":[{"id":"b","title":"A book","notes":[{"id":"q","kind":"quote","text":"A retained line","at":1}]}]}"""
        val loaded = (loadState(old) as Loaded.Ok).state
        assertEquals(STATE_VERSION, loaded.version)
        assertNull(loaded.books.single().notes.single().repetition)
        assertEquals(1, dailyReview(loaded.books, TODAY).remaining.size)
        val bad = state.copy(books = listOf(book.copy(notes = listOf(
            book.notes.first().copy(repetition = QuoteRepetition("invalid", 0)),
            book.notes.last().copy(repetition = QuoteRepetition(TODAY, 7)),
        ))))
        assertTrue(repaired(bad).books.single().notes.all { it.repetition == null })
    }
}
